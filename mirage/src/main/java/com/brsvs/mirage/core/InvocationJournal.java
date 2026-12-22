package com.brsvs.mirage.core;

import com.fasterxml.jackson.databind.JsonNode;

@FunctionalInterface
public interface InvocationJournal {
    void record(Invocation invocation, Rule rule, String outcome, long durationMs, Integer status, JsonNode response, String error);
    static InvocationJournal noop() { return (i, r, o, d, s, b, e) -> { }; }
}
