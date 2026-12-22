package com.brsvs.mirage.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

public record MockResult(boolean mocked, long ruleId, long revision, int status,
                         Map<String, String> headers, JsonNode body) {
    public static MockResult proceed() { return new MockResult(false, 0, 0, 0, Map.of(), null); }
}
