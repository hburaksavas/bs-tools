package com.brsvs.miragemanager.openapi;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.swagger.v3.oas.models.media.Schema;
import java.util.*;

/**
 * Turns OpenAPI schemas into JSON. Two flavours:
 * <ul>
 *   <li>{@link #template}: a Mirage RESPONSE skeleton. Top-level fields named like a path variable copy it
 *       ({@code $.pathParams.id}); fields also present in the request body copy that ({@code $.body.x} with a default);
 *       uuid / date-time strings use Mirage generators. Everything else gets a plain sample value.</li>
 *   <li>{@link #staticSample}: plain JSON (no directives), used as preview input.</li>
 * </ul>
 */
final class Samples {
    static final ObjectMapper MAPPER = new ObjectMapper().findAndRegisterModules().disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    private static final JsonNodeFactory F = JsonNodeFactory.instance;
    private static final int MAX_DEPTH = 6;

    JsonNode template(Schema<?> schema, Set<String> pathParams, Set<String> requestFields) {
        return build(schema, true, pathParams, requestFields, 0, new IdentityHashMap<>());
    }
    JsonNode staticSample(Schema<?> schema) {
        return build(schema, false, Set.of(), Set.of(), 0, new IdentityHashMap<>());
    }
    Set<String> topLevelProperties(Schema<?> schema) {
        Map<String, Schema> props = properties(schema);
        return props.isEmpty() ? Set.of() : Set.copyOf(props.keySet());
    }
    JsonNode toJson(Object value) {
        if (value instanceof JsonNode n) return n;
        if (value instanceof String s) {
            String t = s.trim();
            if (t.startsWith("{") || t.startsWith("[")) {
                try { return MAPPER.readTree(t); } catch (Exception ignored) { /* plain string */ }
            }
            return F.textNode(s);
        }
        if (value instanceof Date d) return F.textNode(d.toInstant().toString());
        return MAPPER.valueToTree(value);
    }

    private JsonNode build(Schema<?> s, boolean dynamic, Set<String> pathParams, Set<String> requestFields, int depth,
                           IdentityHashMap<Schema<?>, Boolean> path) {
        if (s == null || depth > MAX_DEPTH || path.containsKey(s)) return NullNode.instance;
        path.put(s, true);
        try {
            if (s.getExample() != null && !isObject(s)) return toJson(s.getExample());
            if (s.getDefault() != null) return toJson(s.getDefault());
            if (s.getEnum() != null && !s.getEnum().isEmpty()) return toJson(s.getEnum().get(0));
            if (s.getOneOf() != null && !s.getOneOf().isEmpty()) return build(s.getOneOf().get(0), dynamic, pathParams, requestFields, depth, path);
            if (s.getAnyOf() != null && !s.getAnyOf().isEmpty()) return build(s.getAnyOf().get(0), dynamic, pathParams, requestFields, depth, path);
            if (isObject(s)) {
                if (s.getExample() != null) return toJson(s.getExample());
                ObjectNode out = F.objectNode();
                for (Map.Entry<String, Schema> e : properties(s).entrySet()) {
                    String name = e.getKey();
                    JsonNode value = build(e.getValue(), dynamic, Set.of(), Set.of(), depth + 1, path);
                    if (dynamic && depth == 0 && pathParams.contains(name)) out.set(name, F.objectNode().put("$request", "$.pathParams." + name));
                    else if (dynamic && depth == 0 && requestFields.contains(name) && !isGenerated(value))
                        out.set(name, F.objectNode().put("$request", "$.body." + jsonPathKey(name)).set("default", value));
                    else out.set(name, value);
                }
                return out;
            }
            String type = type(s);
            if ("array".equals(type)) {
                ArrayNode arr = F.arrayNode();
                JsonNode item = build(s.getItems(), dynamic, Set.of(), Set.of(), depth + 1, path);
                if (!item.isNull()) arr.add(item);
                return arr;
            }
            String format = s.getFormat() == null ? "" : s.getFormat().toLowerCase(Locale.ROOT);
            return switch (type == null ? "" : type) {
                case "string" -> switch (format) {
                    case "uuid" -> dynamic ? F.objectNode().put("$generate", "uuid") : F.textNode("3fa85f64-5717-4562-b3fc-2c963f66afa6");
                    case "date-time" -> dynamic ? F.objectNode().put("$generate", "timestamp") : F.textNode("2026-01-01T09:00:00Z");
                    case "date" -> F.textNode("2026-01-01");
                    case "email" -> F.textNode("user@example.com");
                    case "uri", "url" -> F.textNode("https://example.com");
                    case "byte" -> F.textNode("AA==");
                    default -> F.textNode("string");
                };
                case "integer" -> F.numberNode(s.getMinimum() != null ? s.getMinimum().longValue() : 1L);
                case "number" -> F.numberNode(s.getMinimum() != null ? s.getMinimum().doubleValue() : 1.5);
                case "boolean" -> F.booleanNode(true);
                default -> NullNode.instance;
            };
        } finally { path.remove(s); }
    }

    private static boolean isGenerated(JsonNode value) { return value.isObject() && value.has("$generate"); }
    private static String jsonPathKey(String name) { return name.matches("[A-Za-z_][A-Za-z0-9_]*") ? name : "['" + name.replace("'", "\\'") + "']"; }

    static boolean isObject(Schema<?> s) {
        return "object".equals(type(s)) || !properties(s).isEmpty();
    }
    /** Own properties plus allOf parts' properties. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static Map<String, Schema> properties(Schema<?> s) {
        if (s == null) return Map.of();
        Map<String, Schema> out = new LinkedHashMap<>();
        if (s.getAllOf() != null) for (Schema part : s.getAllOf()) out.putAll(properties(part));
        if (s.getProperties() != null) out.putAll(s.getProperties());
        return out;
    }
    /** 3.0 "type", or the first non-null of 3.1 "types". */
    static String type(Schema<?> s) {
        if (s == null) return null;
        if (s.getType() != null) return s.getType();
        if (s.getTypes() != null) for (String t : s.getTypes()) if (!"null".equals(t)) return t;
        return null;
    }
}
