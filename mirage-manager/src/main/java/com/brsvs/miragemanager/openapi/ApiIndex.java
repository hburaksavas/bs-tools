package com.brsvs.miragemanager.openapi;

import com.brsvs.mirage.core.Rule;
import com.brsvs.mirage.core.RuleDefinition;
import com.brsvs.miragemanager.RuleDraft;
import com.brsvs.miragemanager.RuleTemplates;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import org.springframework.util.AntPathMatcher;

/**
 * All catalog documents parsed together: one row per operation, with the Mirage path pattern it maps to, existing rules
 * that already serve it, and other documents that define the same call for the same target.
 */
public final class ApiIndex {
    /** A catalog entry with its parsed document, or the reason it could not be parsed. */
    public record Loaded(SpecCatalog.Entry entry, ApiSpec spec, String error) {
        public int operationCount() { return spec == null ? 0 : spec.operations().size(); }
    }
    /** One operation of one document, placed in Mirage terms. */
    public record Row(SpecCatalog.Entry entry, ApiSpec spec, ApiSpec.Op op, String pattern, List<RuleDefinition> exactRules,
                      List<RuleDefinition> coveringRules, List<SpecCatalog.Entry> alsoIn) {
        public String state() {
            if (!op.supported()) return "JSON değil";
            if (!exactRules.isEmpty()) return "Kural var";
            if (!alsoIn.isEmpty()) return "Çakışma";
            if (!coveringRules.isEmpty()) return "Kapsanıyor";
            return "";
        }
        public String stateDetail() {
            List<String> parts = new ArrayList<>();
            if (!op.supported()) parts.add(op.unsupportedReason());
            if (!exactRules.isEmpty()) parts.add("Bu çağrı için kural var: " + codes(exactRules) + ".");
            if (!coveringRules.isEmpty()) parts.add("Daha genel bir kural da bu çağrıya uyuyor: " + codes(coveringRules)
                + ". Mirage öncelik sırasına bakar; yeni kurala daha küçük öncelik verin.");
            if (!alsoIn.isEmpty()) parts.add("Aynı hedef için aynı çağrı başka tanımda da var: "
                + String.join(", ", alsoIn.stream().map(SpecCatalog.Entry::name).toList()) + ". Yalnızca birinden kural oluşturun.");
            if (op.deprecated()) parts.add("Tanımda kullanımdan kaldırılmış (deprecated) olarak işaretli.");
            return String.join(" ", parts);
        }
        private static String codes(List<RuleDefinition> rules) {
            return String.join(", ", rules.stream().map(d -> d.rule().code() + " (#" + d.rule().id() + ")").toList());
        }
    }

    private static final AntPathMatcher PATHS = new AntPathMatcher();
    private final List<Loaded> loaded;
    private final List<Row> rows;

    private ApiIndex(List<Loaded> loaded, List<Row> rows) { this.loaded = loaded; this.rows = rows; }
    public static final ApiIndex EMPTY = new ApiIndex(List.of(), List.of());

    /** Parses every entry's stored copy. A broken document becomes a {@link Loaded} with an error, not a failure. */
    public static ApiIndex load(SpecCatalog catalog, List<RuleDefinition> rules) {
        List<Loaded> loaded = new ArrayList<>();
        for (SpecCatalog.Entry e : catalog.entries()) {
            try { loaded.add(new Loaded(e, catalog.spec(e), null)); }
            catch (RuntimeException ex) { loaded.add(new Loaded(e, null, ex.getMessage())); }
        }
        return of(loaded, rules);
    }
    public static ApiIndex of(List<Loaded> loaded, List<RuleDefinition> rules) {
        Map<String, List<SpecCatalog.Entry>> byCall = new HashMap<>();
        for (Loaded l : loaded) if (l.spec() != null)
            for (ApiSpec.Op op : l.spec().operations()) byCall.computeIfAbsent(callKey(l.entry(), op), k -> new ArrayList<>()).add(l.entry());
        List<Row> rows = new ArrayList<>();
        for (Loaded l : loaded) {
            if (l.spec() == null) continue;
            for (ApiSpec.Op op : l.spec().operations()) {
                String pattern = pattern(l.entry(), op);
                List<RuleDefinition> exact = new ArrayList<>(), covering = new ArrayList<>();
                for (RuleDefinition d : rules) {
                    Rule r = d.rule();
                    if (r.targetType() != l.entry().targetType() || !r.targetName().equals(l.entry().targetName())) continue;
                    if (r.httpMethod() != null && !r.httpMethod().equalsIgnoreCase(op.method())) continue;
                    if (r.pathPattern() != null && normalize(r.pathPattern()).equals(normalize(pattern)) && r.httpMethod() != null) exact.add(d);
                    else if (r.pathPattern() == null || PATHS.match(r.pathPattern(), samplePath(pattern))) covering.add(d);
                }
                List<SpecCatalog.Entry> also = byCall.getOrDefault(callKey(l.entry(), op), List.of()).stream()
                    .filter(e -> !e.id().equals(l.entry().id())).distinct().toList();
                rows.add(new Row(l.entry(), l.spec(), op, pattern, List.copyOf(exact), List.copyOf(covering), also));
            }
        }
        return new ApiIndex(List.copyOf(loaded), List.copyOf(rows));
    }

    public List<Loaded> loaded() { return loaded; }
    public List<Row> rows() { return rows; }
    public List<Row> rows(String entryId) { return entryId == null ? rows : rows.stream().filter(r -> r.entry().id().equals(entryId)).toList(); }

    // ---- mapping ------------------------------------------------------------------------------------------------------

    /** Mirage path pattern: the entry's base path + the OpenAPI path; {var} stays (Mirage exposes it as $.pathParams.var). */
    public static String pattern(SpecCatalog.Entry entry, ApiSpec.Op op) {
        String path = op.path().startsWith("/") ? op.path() : "/" + op.path();
        return entry.basePath() + path;
    }
    /**
     * Mirage orders rules only by PRIORITY (then ID), never by how specific a pattern is. Give literal paths a smaller
     * number than templated ones: /orders/summary 40 &lt; /orders/{id} 50 &lt; /orders/{id}/lines/{line} 60.
     */
    public static int priority(String pattern) {
        int vars = 0;
        for (String segment : pattern.split("/")) if (segment.contains("{") || segment.contains("*")) vars++;
        return Math.min(90, 40 + vars * 10);
    }
    static String samplePath(String pattern) { return pattern.replaceAll("\\{[^}]*}", "1"); }
    private static String normalize(String pattern) { return pattern.replaceAll("\\{[^}]*}", "{}").replaceAll("/+$", ""); }
    private static String callKey(SpecCatalog.Entry e, ApiSpec.Op op) {
        return e.targetType() + "|" + e.targetName() + "|" + op.method() + "|" + normalize(pattern(e, op));
    }

    /** An unsaved, disabled rule draft for one response of one operation. */
    public static RuleDraft draft(Row row, ApiSpec.Resp response, ObjectMapper mapper) {
        SpecCatalog.Entry e = row.entry(); ApiSpec.Op op = row.op();
        RuleDraft d = new RuleDraft();
        d.enabled = false;
        d.targetType = e.targetType(); d.targetName = e.targetName();
        d.httpMethod = op.method(); d.pathPattern = row.pattern();
        d.priority = String.valueOf(priority(row.pattern()));
        d.action = Rule.Action.RETURN;
        String suffix = response != null && !response.success() ? " " + response.code() : "";
        d.name = truncate(e.name() + ": " + op.title() + suffix, 200);
        String base = op.operationId() != null && !op.operationId().isBlank() ? op.operationId() : op.method() + " " + op.path();
        d.code = RuleTemplates.code(e.name() + "_" + base + suffix);
        if (response != null) {
            d.httpStatus = String.valueOf(response.status());
            if (response.body() != null && !response.body().isNull()) d.contents.put("RESPONSE", RuleDraft.pretty(mapper, response.body()));
            if (response.headers() != null) d.contents.put("HEADERS", RuleDraft.pretty(mapper, response.headers()));
        }
        return d;
    }

    /** Preview input shaped like Mirage's HTTP input: body/headers/query/path/pathParams. */
    public static String previewInput(Row row, ObjectMapper mapper) {
        ObjectNode in = mapper.createObjectNode();
        JsonNode body = row.op().requestSample();
        in.set("body", body == null ? mapper.nullNode() : body);
        in.putObject("headers"); in.putObject("query");
        in.put("path", samplePath(row.pattern()));
        ObjectNode params = in.putObject("pathParams");
        for (String p : row.op().pathParams()) params.put(p, "1");
        return RuleDraft.pretty(mapper, in);
    }

    private static String truncate(String s, int maxBytes) {
        if (s.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= maxBytes) return s;
        StringBuilder b = new StringBuilder();
        for (int cp : s.codePoints().toArray()) {
            String next = new String(Character.toChars(cp));
            if ((b + next + "…").getBytes(java.nio.charset.StandardCharsets.UTF_8).length > maxBytes) break;
            b.append(next);
        }
        return b + "…";
    }
}
