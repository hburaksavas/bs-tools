package com.brsvs.mirage.matching;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.PathNotFoundException;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.spi.json.JacksonJsonNodeJsonProvider;
import com.jayway.jsonpath.spi.mapper.JacksonMappingProvider;
import java.math.BigDecimal;
import java.util.Set;

public final class Conditions {
    private static final Set<String> OPS = Set.of("EQ", "NE", "EXISTS", "GT", "GTE", "LT", "LTE", "IN");
    private final ObjectMapper mapper;
    private final Configuration jsonPath;
    public Conditions(ObjectMapper mapper) {
        this.mapper = mapper;
        jsonPath = Configuration.builder().jsonProvider(new JacksonJsonNodeJsonProvider(mapper))
            .mappingProvider(new JacksonMappingProvider(mapper)).build();
    }

    public JsonNode read(JsonNode root, String path) {
        try { return mapper.valueToTree(JsonPath.using(jsonPath).parse(root).read(path)); }
        catch (PathNotFoundException e) { return MissingNode.getInstance(); }
    }

    public void validate(JsonNode condition) {
        if (condition == null) return;
        if (!condition.isObject()) throw new IllegalArgumentException("Condition must be an object");
        int forms = (condition.has("all") ? 1 : 0) + (condition.has("any") ? 1 : 0)
                + (condition.has("not") ? 1 : 0) + (condition.has("path") ? 1 : 0);
        if (forms != 1) throw new IllegalArgumentException("Use exactly one of all/any/not/path");
        for (String group : new String[]{"all", "any"}) {
            if (condition.has(group)) {
                if (!condition.get(group).isArray()) throw new IllegalArgumentException(group + " must be an array");
                condition.get(group).forEach(this::validate);
            }
        }
        if (condition.has("not")) validate(condition.get("not"));
        if (condition.has("path")) {
            JsonPath.compile(condition.path("path").asText());
            String op = condition.path("operator").asText("EQ");
            if (!OPS.contains(op)) throw new IllegalArgumentException("Unknown operator: " + op);
            if (!op.equals("EXISTS") && !condition.has("value")) throw new IllegalArgumentException("Missing value");
            if (op.equals("IN") && !condition.get("value").isArray()) throw new IllegalArgumentException("IN needs array");
        }
    }

    public boolean matches(JsonNode condition, JsonNode input) {
        if (condition == null) return true;
        if (condition.has("all")) {
            for (JsonNode child : condition.get("all")) if (!matches(child, input)) return false;
            return true;
        }
        if (condition.has("any")) {
            for (JsonNode child : condition.get("any")) if (matches(child, input)) return true;
            return false;
        }
        if (condition.has("not")) return !matches(condition.get("not"), input);
        JsonNode actual = read(input, condition.path("path").asText());
        JsonNode expected = condition.path("value");
        String op = condition.path("operator").asText("EQ");
        if (op.equals("EXISTS")) return !actual.isMissingNode() == condition.path("value").asBoolean(true);
        if (actual.isMissingNode()) return false;
        return switch (op) {
            case "EQ" -> equal(actual, expected);
            case "NE" -> !equal(actual, expected);
            case "IN" -> { boolean found = false; for (JsonNode item : expected) found |= equal(actual, item); yield found; }
            case "GT", "GTE", "LT", "LTE" -> {
                if (!actual.isNumber() || !expected.isNumber()) yield false;
                int cmp = new BigDecimal(actual.asText()).compareTo(new BigDecimal(expected.asText()));
                yield switch (op) { case "GT" -> cmp > 0; case "GTE" -> cmp >= 0; case "LT" -> cmp < 0; default -> cmp <= 0; };
            }
            default -> throw new IllegalArgumentException("Unknown operator: " + op);
        };
    }
    private boolean equal(JsonNode a, JsonNode b) {
        if (a.isNumber() && b.isNumber()) return a.decimalValue().compareTo(b.decimalValue()) == 0;
        return a.equals(b);
    }
}
