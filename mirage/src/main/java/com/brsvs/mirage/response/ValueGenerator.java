package com.brsvs.mirage.response;

import com.fasterxml.jackson.databind.JsonNode;
import java.time.Clock;
import java.util.Random;

/** Host-code extension point. Implementations must be thread-safe and return a nonnull JSON node. */
public interface ValueGenerator {
    void validate(JsonNode definition);
    JsonNode generate(JsonNode definition, JsonNode input, Random random, Clock clock);
}
