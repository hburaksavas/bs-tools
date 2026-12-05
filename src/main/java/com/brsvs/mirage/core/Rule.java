package com.brsvs.mirage.core;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.Map;

public record Rule(long id, long revision, String code, Invocation.TargetType targetType,
                   String targetName, String methodName, String httpMethod, String pathPattern,
                   int priority, Action action, int httpStatus, long delayMs, boolean logBody,
                   Map<String, JsonNode> contents) {
    public enum Action { RETURN, THROW, PROCEED }
    public Rule { contents = Map.copyOf(contents); }
    public JsonNode content(String type) { return contents.get(type); }
}
