package com.brsvs.mirage.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

public record Invocation(TargetType type, String target, String operation, String path,
                         JsonNode input, Map<String, String> metadata) {
    public enum TargetType { BEAN, FEIGN, HTTP_IN }
    public Invocation {
        metadata = metadata == null ? Map.of() : Map.copyOf(metadata);
    }
}
