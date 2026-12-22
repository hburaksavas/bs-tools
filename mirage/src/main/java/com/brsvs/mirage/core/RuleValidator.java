package com.brsvs.mirage.core;

import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.Set;

/** Shared by database loading and all management writes. */
public final class RuleValidator {
    private final Conditions conditions;
    private final JsonResponseGenerator generator;
    public RuleValidator(Conditions conditions, JsonResponseGenerator generator) { this.conditions = conditions; this.generator = generator; }
    public void validate(RuleDefinition definition) {
        if (definition == null || definition.rule() == null) throw new IllegalArgumentException("Rule is required");
        text(definition.name(), "name", 200, true);
        validate(definition.rule());
    }
    public void validate(Rule r) {
        text(r.code(), "code", 100, true); text(r.targetName(), "targetName", 200, true);
        text(r.methodName(), "methodName", 200, false); text(r.httpMethod(), "httpMethod", 10, false);
        text(r.pathPattern(), "pathPattern", 1000, false);
        if (r.targetType() == null || r.action() == null) throw new IllegalArgumentException("Target type and action required");
        if (r.delayMs() < 0 || r.delayMs() > 60_000) throw new IllegalArgumentException("Delay must be 0..60000");
        for (String type : r.contents().keySet()) if (!Set.of("MATCH", "RESPONSE", "HEADERS", "EXCEPTION", "TARGET_SIGNATURE", "DATASET").contains(type))
            throw new IllegalArgumentException("Unknown content type: " + type);
        conditions.validate(r.content("MATCH"));
        generator.validateDatasets(r.content("DATASET"));
        generator.validate(r.content("RESPONSE"), r.content("DATASET"));
        generator.validate(r.content("HEADERS"), r.content("DATASET"));
        if (r.content("HEADERS") != null && !r.content("HEADERS").isObject()) throw new IllegalArgumentException("HEADERS must be an object");
        if (r.targetType() == Invocation.TargetType.BEAN) {
            if (r.methodName() == null || r.methodName().isBlank() || r.content("TARGET_SIGNATURE") == null || !r.content("TARGET_SIGNATURE").isArray())
                throw new IllegalArgumentException("Bean rules require method and TARGET_SIGNATURE array");
            for (JsonNode type : r.content("TARGET_SIGNATURE")) if (!type.isTextual() || type.asText().isBlank())
                throw new IllegalArgumentException("Parameter types must be class names");
        }
        if (r.action() == Rule.Action.THROW && (r.content("EXCEPTION") == null || !r.content("EXCEPTION").isObject()))
            throw new IllegalArgumentException("EXCEPTION object required");
        if (r.httpStatus() < 100 || r.httpStatus() > 599) throw new IllegalArgumentException("Invalid HTTP status");
    }
    private static void text(String value, String field, int max, boolean required) {
        if (value == null || value.isBlank()) {
            if (required) throw new IllegalArgumentException(field + " is required");
        } else if (value.getBytes(StandardCharsets.UTF_8).length > max) throw new IllegalArgumentException(field + " exceeds " + max + " UTF-8 bytes");
    }
}
