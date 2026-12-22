package com.brsvs.miragemanager.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.parser.OpenAPIParser;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.parser.core.models.ParseOptions;
import io.swagger.v3.parser.core.models.SwaggerParseResult;
import java.net.URI;
import java.util.*;

/** One parsed OpenAPI 3.x / Swagger 2.0 document, reduced to what a Mirage HTTP rule can use. */
public record ApiSpec(String title, String version, String serverBasePath, List<Op> operations, List<String> warnings) {

    /** One HTTP operation. {@code requestMedia} is null when the operation takes no body. */
    public record Op(String method, String path, String operationId, String summary, List<String> tags, boolean deprecated,
                     String requestMedia, boolean requestJson, JsonNode requestSample, Set<String> requestFields,
                     List<Resp> responses) {
        /** Why Mirage cannot mock this operation, or null when it can. */
        public String unsupportedReason() {
            if (requestMedia != null && !requestJson)
                return "İstek gövdesi JSON değil (" + requestMedia + "). Mirage JSON olmayan istekleri işleyemez.";
            if (responses.stream().noneMatch(Resp::supported)) return "JSON veya gövdesiz yanıt yok. Mirage yalnızca JSON yanıt üretir.";
            return null;
        }
        public boolean supported() { return unsupportedReason() == null; }
        /** First successful response Mirage can produce, else the first supported one. */
        public Resp defaultResponse() {
            return responses.stream().filter(r -> r.supported() && r.success()).findFirst()
                .or(() -> responses.stream().filter(Resp::supported).findFirst()).orElse(responses.isEmpty() ? null : responses.get(0));
        }
        public Set<String> pathParams() {
            Set<String> names = new LinkedHashSet<>();
            var m = java.util.regex.Pattern.compile("\\{([^}:]+)").matcher(path);
            while (m.find()) names.add(m.group(1));
            return names;
        }
        public String title() { return summary != null && !summary.isBlank() ? summary.trim() : method + " " + path; }
    }

    /**
     * One response. {@code media} null means no body (e.g. 204). {@code body}/{@code headers} are Mirage RESPONSE/HEADERS
     * templates; {@code fromExample} says the body came from the document's own example instead of the schema.
     */
    public record Resp(String code, String description, String media, boolean json, JsonNode body, JsonNode headers, boolean fromExample) {
        public boolean supported() { return media == null || json; }
        public boolean success() { return code.startsWith("2"); }
        /** HTTP status Mirage should return: "2XX" → 200, "default" → 500 unless it is the only response. */
        public int status() {
            if (code.matches("\\d{3}")) return Integer.parseInt(code);
            if (code.matches("[1-5][xX]{2}")) return (code.charAt(0) - '0') * 100;
            return 500;
        }
        public String label() {
            String d = description == null ? "" : description.trim().lines().findFirst().orElse("");
            return code + (d.isEmpty() ? "" : " · " + (d.length() > 60 ? d.substring(0, 57) + "…" : d))
                + (supported() ? "" : " (JSON değil)");
        }
    }

    private static final List<String> METHOD_ORDER = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS", "TRACE");

    /** Parses JSON or YAML text; throws {@link IllegalArgumentException} when nothing usable comes out. */
    public static ApiSpec parse(String text) {
        ParseOptions options = new ParseOptions();
        options.setResolve(true); options.setResolveFully(true);
        SwaggerParseResult result = new OpenAPIParser().readContents(text, null, options);
        OpenAPI api = result == null ? null : result.getOpenAPI();
        List<String> warnings = new ArrayList<>(result == null || result.getMessages() == null ? List.of() : result.getMessages());
        if (api == null)
            throw new IllegalArgumentException("OpenAPI/Swagger tanımı okunamadı" + (warnings.isEmpty() ? "." : ": " + String.join("; ", warnings)));
        if (api.getPaths() == null || api.getPaths().isEmpty()) throw new IllegalArgumentException("Tanımda hiç endpoint (paths) yok.");

        List<Op> ops = new ArrayList<>();
        Samples samples = new Samples();
        api.getPaths().forEach((path, item) -> {
            if (item == null) return;
            item.readOperationsMap().forEach((method, op) -> {
                try { ops.add(operation(method.name(), path, item, op, samples)); }
                catch (RuntimeException e) { warnings.add(method + " " + path + ": " + e.getMessage()); }
            });
        });
        ops.sort(Comparator.comparing(Op::path).thenComparing(o -> METHOD_ORDER.indexOf(o.method())));
        String title = api.getInfo() == null || api.getInfo().getTitle() == null ? "" : api.getInfo().getTitle().trim();
        String version = api.getInfo() == null || api.getInfo().getVersion() == null ? "" : api.getInfo().getVersion().trim();
        return new ApiSpec(title, version, serverBasePath(api), List.copyOf(ops), List.copyOf(warnings));
    }

    /** Path part of the first server URL ("https://h/api/v1" → "/api/v1"); Swagger 2 basePath arrives here too. */
    static String serverBasePath(OpenAPI api) {
        if (api.getServers() == null || api.getServers().isEmpty() || api.getServers().get(0).getUrl() == null) return "";
        String url = api.getServers().get(0).getUrl().trim();
        url = url.replaceAll("\\{[^}]*}", "x"); // server variables
        try {
            String path = url.startsWith("/") ? url : URI.create(url).getPath();
            return SpecCatalog.normalizeBase(path);
        } catch (RuntimeException e) { return ""; }
    }

    private static Op operation(String method, String path, PathItem item, Operation op, Samples samples) {
        // Request body: pick a JSON media type if the operation accepts one.
        RequestBody body = op.getRequestBody();
        String requestMedia = null; boolean requestJson = false; JsonNode requestSample = null; Set<String> fields = Set.of();
        if (body != null && body.getContent() != null && !body.getContent().isEmpty()) {
            Map.Entry<String, MediaType> media = pick(body.getContent());
            requestMedia = media.getKey(); requestJson = isJson(media.getKey());
            if (requestJson) {
                MediaType mt = media.getValue();
                Object example = example(mt);
                requestSample = example != null ? samples.toJson(example) : samples.staticSample(mt.getSchema());
                fields = samples.topLevelProperties(mt.getSchema());
            }
        }
        Set<String> pathParams = new LinkedHashSet<>();
        List<Parameter> params = new ArrayList<>();
        if (item.getParameters() != null) params.addAll(item.getParameters());
        if (op.getParameters() != null) params.addAll(op.getParameters());
        for (Parameter p : params) if (p != null && "path".equals(p.getIn()) && p.getName() != null) pathParams.add(p.getName());
        var m = java.util.regex.Pattern.compile("\\{([^}:]+)").matcher(path);
        while (m.find()) pathParams.add(m.group(1));

        List<Resp> responses = new ArrayList<>();
        if (op.getResponses() != null) {
            for (Map.Entry<String, ApiResponse> e : op.getResponses().entrySet()) {
                ApiResponse r = e.getValue();
                if (r == null) continue;
                String media = null; boolean json = false; JsonNode template = null; boolean fromExample = false;
                if (r.getContent() != null && !r.getContent().isEmpty()) {
                    Map.Entry<String, MediaType> picked = pick(r.getContent());
                    media = picked.getKey(); json = isJson(media);
                    if (json) {
                        Object example = example(picked.getValue());
                        fromExample = example != null;
                        template = fromExample ? samples.toJson(example) : samples.template(picked.getValue().getSchema(), pathParams, fields);
                    }
                }
                responses.add(new Resp(e.getKey(), r.getDescription(), media, json, template, headers(r.getHeaders(), samples), fromExample));
            }
        }
        responses.sort(Comparator.comparing((Resp r) -> !r.success()).thenComparing(Resp::code));
        return new Op(method, path, op.getOperationId(), op.getSummary() != null ? op.getSummary() : op.getDescription(),
            op.getTags() == null ? List.of() : List.copyOf(op.getTags()), Boolean.TRUE.equals(op.getDeprecated()),
            requestMedia, requestJson, requestSample, fields, List.copyOf(responses));
    }

    private static JsonNode headers(Map<String, Header> headers, Samples samples) {
        if (headers == null || headers.isEmpty()) return null;
        ObjectNode out = Samples.MAPPER.createObjectNode();
        headers.forEach((name, h) -> {
            if (h == null || name.equalsIgnoreCase("content-type")) return;
            JsonNode value = h.getExample() != null ? samples.toJson(h.getExample()) : samples.template(h.getSchema(), Set.of(), Set.of());
            out.set(name, value == null || value.isNull() ? com.fasterxml.jackson.databind.node.TextNode.valueOf("") : value);
        });
        return out.isEmpty() ? null : out;
    }

    /** application/json, then any +json / json type, then a wildcard (springdoc writes "*∕*"), then the first. */
    static Map.Entry<String, MediaType> pick(Content content) {
        for (String preferred : List.of("application/json", "application/problem+json"))
            if (content.containsKey(preferred)) return Map.entry(preferred, content.get(preferred));
        for (Map.Entry<String, MediaType> e : content.entrySet()) if (e.getKey().toLowerCase(Locale.ROOT).contains("json")) return e;
        for (Map.Entry<String, MediaType> e : content.entrySet()) if (e.getKey().startsWith("*/*")) return e;
        return content.entrySet().iterator().next();
    }
    static boolean isJson(String media) {
        String m = media.toLowerCase(Locale.ROOT);
        return m.contains("json") || m.startsWith("*/*");
    }
    private static Object example(MediaType mt) {
        if (mt.getExample() != null) return mt.getExample();
        if (mt.getExamples() != null)
            for (var e : mt.getExamples().values()) if (e != null && e.getValue() != null) return e.getValue();
        Schema<?> s = mt.getSchema();
        return s == null ? null : s.getExample(); // a whole-body example on the schema
    }
}
