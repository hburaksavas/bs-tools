package com.brsvs.mirage.response;

import com.brsvs.mirage.matching.Conditions;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import com.jayway.jsonpath.JsonPath;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Typed templates with per-evaluation randomness and bounded expansion. */
public final class JsonResponseGenerator {
    private static final Set<String> DIRECTIVES = Set.of("$request", "$generate", "$if", "$choose", "$map", "$repeat", "$dataset", "$seed");
    private final Conditions conditions;
    private final Clock clock;
    private final Map<String, ValueGenerator> extensions;
    private final Map<String, AtomicLong> counters = new ConcurrentHashMap<>();
    public JsonResponseGenerator(Conditions conditions, Clock clock) { this(conditions, clock, Map.of()); }
    public JsonResponseGenerator(Conditions conditions, Clock clock, Map<String, ValueGenerator> extensions) {
        this.conditions = conditions; this.clock = clock; this.extensions = Map.copyOf(extensions);
        for (String name : extensions.keySet()) if (name.isBlank() || Set.of("uuid", "timestamp", "integer", "counter").contains(name))
            throw new IllegalArgumentException("Invalid/custom generator shadows builtin: " + name);
    }

    public void validateDatasets(JsonNode datasets) {
        if (datasets == null) return;
        if (!datasets.isObject()) throw new IllegalArgumentException("DATASET must contain named arrays");
        datasets.fields().forEachRemaining(e -> {
            if (e.getKey().isBlank() || !e.getValue().isArray() || e.getValue().isEmpty() || e.getValue().size() > 10_000)
                throw new IllegalArgumentException("Dataset must be a nonempty array, max 10000: " + e.getKey());
        });
    }
    public void validate(JsonNode node) { validate(node, null); }
    public void validate(JsonNode node, JsonNode datasets) { validate(node, datasets, 0); }
    private void validate(JsonNode node, JsonNode datasets, int depth) {
        if (depth > 100) throw new IllegalArgumentException("Template nesting exceeds 100");
        if (node == null) return;
        if (!node.isObject()) { if (node.isArray()) node.forEach(n -> validate(n, datasets, depth + 1)); return; }
        List<String> directives = new ArrayList<>();
        node.fieldNames().forEachRemaining(k -> {
            if (k.startsWith("$") && !DIRECTIVES.contains(k) && !k.equals("$template")) throw new IllegalArgumentException("Unknown directive: " + k);
            if (DIRECTIVES.contains(k)) directives.add(k);
        });
        if (directives.size() > 1) throw new IllegalArgumentException("Only one directive per object");
        if (directives.isEmpty()) {
            if (node.has("$template")) throw new IllegalArgumentException("$template requires $seed");
            node.forEach(n -> validate(n, datasets, depth + 1)); return;
        }
        String directive = directives.get(0);
        if (directive.equals("$generate") && extensions.containsKey(node.get("$generate").asText())) {
            extensions.get(node.get("$generate").asText()).validate(node); return;
        }
        Set<String> allowed = switch (directive) {
            case "$request" -> Set.of("$request", "default");
            case "$generate" -> Set.of("$generate", "min", "max", "name", "start", "step");
            case "$if" -> Set.of("$if", "then", "else");
            case "$choose" -> Set.of("$choose");
            case "$map" -> Set.of("$map", "template");
            case "$repeat" -> Set.of("$repeat", "template");
            case "$dataset" -> Set.of("$dataset", "key", "value", "index");
            default -> Set.of("$seed", "$template");
        };
        node.fieldNames().forEachRemaining(k -> { if (!allowed.contains(k)) throw new IllegalArgumentException("Unexpected field for " + directive + ": " + k); });
        switch (directive) {
            case "$request", "$map" -> {
                text(node.get(directive), directive); JsonPath.compile(node.get(directive).asText());
                if (directive.equals("$map")) require(node, "template");
                if (node.has("default")) validate(node.get("default"), datasets, depth + 1);
                if (node.has("template")) validate(node.get("template"), datasets, depth + 1);
            }
            case "$generate" -> {
                text(node.get(directive), directive);
                String kind = node.get(directive).asText();
                if (!Set.of("uuid", "timestamp", "integer", "counter").contains(kind)) throw new IllegalArgumentException("Unknown generator: " + kind);
                Set<String> options = switch (kind) {
                    case "integer" -> Set.of("$generate", "min", "max");
                    case "counter" -> Set.of("$generate", "name", "start", "step");
                    default -> Set.of("$generate");
                };
                node.fieldNames().forEachRemaining(k -> { if (!options.contains(k)) throw new IllegalArgumentException("Unexpected option for " + kind + ": " + k); });
                for (String option : List.of("min", "max", "start", "step")) if (node.has(option)) integer(node.get(option), option);
                if (kind.equals("integer")) {
                    long min = node.path("min").asLong(0), max = node.path("max").asLong(999_999);
                    if (min < Integer.MIN_VALUE || max > Integer.MAX_VALUE || min > max) throw new IllegalArgumentException("Invalid integer range");
                }
                if (kind.equals("counter")) {
                    text(node.get("name"), "counter name");
                    if (node.get("name").asText().length() > 100) throw new IllegalArgumentException("Counter name too long");
                    if (node.path("step").asLong(1) == 0) throw new IllegalArgumentException("Counter step cannot be zero");
                }
            }
            case "$if" -> {
                require(node, "then"); require(node, "else"); conditions.validate(node.get("$if"));
                validate(node.get("then"), datasets, depth + 1); validate(node.get("else"), datasets, depth + 1);
            }
            case "$choose" -> {
                JsonNode choices = node.get(directive);
                if (!choices.isArray() || choices.isEmpty()) throw new IllegalArgumentException("$choose needs nonempty array");
                choices.forEach(n -> validate(n, datasets, depth + 1));
            }
            case "$repeat" -> {
                require(node, "template");
                if (node.get(directive).isNumber()) count(node.get(directive));
                else if (node.get(directive).isObject()) validate(node.get(directive), datasets, depth + 1);
                else throw new IllegalArgumentException("$repeat needs integer or expression");
                validate(node.get("template"), datasets, depth + 1);
            }
            case "$dataset" -> {
                text(node.get(directive), directive);
                if (datasets == null || !datasets.has(node.get(directive).asText())) throw new IllegalArgumentException("Unknown dataset");
                if (node.has("key") != node.has("value")) throw new IllegalArgumentException("Dataset key/value must be paired");
                if (node.has("key")) { text(node.get("key"), "key"); validate(node.get("value"), datasets, depth + 1); }
                if (node.has("index")) {
                    if (node.has("key")) throw new IllegalArgumentException("Use index OR key/value");
                    validate(node.get("index"), datasets, depth + 1);
                }
            }
            case "$seed" -> { integer(node.get("$seed"), "$seed"); require(node, "$template"); validate(node.get("$template"), datasets, depth + 1); }
            default -> throw new IllegalArgumentException("Unknown directive");
        }
    }
    public JsonNode generate(JsonNode template, JsonNode input) { return generate(template, input, null, "default"); }
    public JsonNode generate(JsonNode template, JsonNode input, JsonNode datasets, String scope) {
        return evaluate(template, input, datasets, new State(new Random(), scope), 0);
    }
    public void resetCounters() { counters.clear(); }
    /** A fresh counter registry prevents preview from changing live response sequences. */
    public JsonNode preview(JsonNode template, JsonNode input, JsonNode datasets) {
        return new JsonResponseGenerator(conditions, clock, extensions).generate(template, input, datasets, "preview");
    }
    private JsonNode evaluate(JsonNode template, JsonNode input, JsonNode datasets, State state, int depth) {
        if (depth > 100 || --state.budget < 0) throw new IllegalArgumentException("Response expansion limit exceeded");
        if (template == null || template.isMissingNode()) return NullNode.instance;
        if (template.isObject()) {
            if (template.has("$seed")) {
                Random previous = state.random; state.random = new Random(template.get("$seed").longValue());
                try { return evaluate(template.get("$template"), input, datasets, state, depth + 1); }
                finally { state.random = previous; }
            }
            if (template.has("$request")) {
                JsonNode value = conditions.read(input, template.get("$request").asText());
                if (value.isMissingNode()) {
                    if (template.has("default")) return evaluate(template.get("default"), input, datasets, state, depth + 1);
                    throw new IllegalArgumentException("Missing response source: " + template.get("$request"));
                }
                return value.deepCopy();
            }
            if (template.has("$generate")) return switch (template.get("$generate").asText()) {
                case "uuid" -> { // Keep RFC 4122 version/variant bits even with a seeded random stream.
                    long most = (state.random.nextLong() & 0xffffffffffff0fffL) | 0x4000L;
                    long least = (state.random.nextLong() & 0x3fffffffffffffffL) | 0x8000000000000000L;
                    yield TextNode.valueOf(new UUID(most, least).toString());
                }
                case "timestamp" -> TextNode.valueOf(Instant.now(clock).toString());
                case "integer" -> LongNode.valueOf(state.random.nextLong(template.path("min").asLong(0), template.path("max").asLong(999_999) + 1));
                case "counter" -> {
                    String key = state.scope + ":" + template.path("name").asText();
                    AtomicLong counter;
                    synchronized (counters) {
                        if (!counters.containsKey(key) && counters.size() >= 10_000) throw new IllegalStateException("Counter capacity reached; reset counters");
                        counter = counters.computeIfAbsent(key, ignored -> new AtomicLong(template.path("start").asLong(1)));
                    }
                    long step = template.path("step").asLong(1);
                    yield LongNode.valueOf(counter.getAndUpdate(value -> Math.addExact(value, step)));
                }
                default -> {
                    ValueGenerator extension = extensions.get(template.get("$generate").asText());
                    if (extension == null) throw new IllegalArgumentException("Unknown generator");
                    yield Objects.requireNonNull(extension.generate(template, input, state.random, clock), "Custom generator returned null");
                }
            };
            if (template.has("$if")) return evaluate(template.get(conditions.matches(template.get("$if"), input) ? "then" : "else"), input, datasets, state, depth + 1);
            if (template.has("$choose")) {
                JsonNode choices = template.get("$choose");
                return evaluate(choices.get(state.random.nextInt(choices.size())), input, datasets, state, depth + 1);
            }
            if (template.has("$dataset")) {
                JsonNode rows = datasets.get(template.get("$dataset").asText());
                if (template.has("key")) {
                    JsonNode value = evaluate(template.get("value"), input, datasets, state, depth + 1);
                    for (JsonNode row : rows) {
                        JsonNode key = row.get(template.get("key").asText());
                        if (Objects.equals(key, value) || (key != null && key.isNumber() && value.isNumber() && key.decimalValue().compareTo(value.decimalValue()) == 0)) return row.deepCopy();
                    }
                    throw new IllegalArgumentException("Dataset row not found");
                }
                int index = template.has("index") ? count(evaluate(template.get("index"), input, datasets, state, depth + 1)) : state.random.nextInt(rows.size());
                if (index >= rows.size()) throw new IllegalArgumentException("Dataset index out of range");
                return rows.get(index).deepCopy();
            }
            if (template.has("$map") || template.has("$repeat")) {
                JsonNode source = template.has("$map") ? conditions.read(input, template.get("$map").asText()) : null;
                if (source != null && !source.isArray()) throw new IllegalArgumentException("$map source must be an array");
                int size = source == null ? count(evaluate(template.get("$repeat"), input, datasets, state, depth + 1)) : source.size();
                if (size > 10_000) throw new IllegalArgumentException("Too many array items");
                ArrayNode result = JsonNodeFactory.instance.arrayNode();
                for (int i = 0; i < size; i++) {
                    if (!input.isObject()) throw new IllegalArgumentException("Array template requires object input");
                    ObjectNode local = JsonNodeFactory.instance.objectNode(); local.setAll((ObjectNode) input); local.put("index", i);
                    if (source != null) local.set("item", source.get(i));
                    result.add(evaluate(template.get("template"), local, datasets, state, depth + 1));
                }
                return result;
            }
            ObjectNode result = JsonNodeFactory.instance.objectNode();
            template.fields().forEachRemaining(e -> result.set(e.getKey(), evaluate(e.getValue(), input, datasets, state, depth + 1)));
            return result;
        }
        if (template.isArray()) {
            ArrayNode result = JsonNodeFactory.instance.arrayNode();
            template.forEach(item -> result.add(evaluate(item, input, datasets, state, depth + 1)));
            return result;
        }
        return template.deepCopy();
    }
    private static void require(JsonNode node, String field) { if (!node.has(field)) throw new IllegalArgumentException("Missing " + field); }
    private static void text(JsonNode node, String field) { if (node == null || !node.isTextual() || node.asText().isBlank()) throw new IllegalArgumentException(field + " must be nonempty text"); }
    private static void integer(JsonNode node, String field) { if (!node.isIntegralNumber() || !node.canConvertToLong()) throw new IllegalArgumentException(field + " must be a long integer"); }
    private static int count(JsonNode node) {
        integer(node, "count/index"); long value = node.longValue();
        if (value < 0 || value > 10_000) throw new IllegalArgumentException("Count/index must be 0..10000");
        return (int) value;
    }
    private static final class State {
        Random random; final String scope; int budget = 100_000;
        State(Random random, String scope) { this.random = random; this.scope = scope; }
    }
}
