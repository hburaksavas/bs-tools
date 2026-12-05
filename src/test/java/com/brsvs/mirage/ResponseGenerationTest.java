package com.brsvs.mirage;

import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.brsvs.mirage.response.ValueGenerator;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;

class ResponseGenerationTest {
    final ObjectMapper mapper = new ObjectMapper();
    final JsonResponseGenerator generator = new JsonResponseGenerator(new Conditions(mapper), Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
    JsonNode json(String value) throws Exception { return mapper.readTree(value); }
    @Test void seedRepeatsWholeRandomStreamAndGeneratesValidUuid() throws Exception {
        JsonNode template = json("""
            {"$seed":42,"$template":{"id":{"$generate":"uuid"},"n":{"$generate":"integer","min":5,"max":10},"status":{"$choose":["A","B","C"]}}}
            """);
        generator.validate(template);
        JsonNode a = generator.generate(template, json("{}")), b = generator.generate(template, json("{}"));
        assertEquals(a, b);
        UUID id = UUID.fromString(a.get("id").asText()); assertEquals(4, id.version()); assertEquals(2, id.variant());
        assertTrue(a.get("n").asInt() >= 5 && a.get("n").asInt() <= 10);
    }
    @Test void mapPreservesRootInputAndExposesItemAndIndex() throws Exception {
        JsonNode template = json("""
            {"$map":"$.body.items","template":{"code":{"$request":"$.item.code"},"index":{"$request":"$.index"},"owner":{"$request":"$.body.owner"}}}
            """);
        generator.validate(template);
        JsonNode input = json("{\"body\":{\"owner\":\"A\",\"items\":[{\"code\":1},{\"code\":2}]}}");
        JsonNode result = generator.generate(template, input);
        assertEquals(2, result.size()); assertEquals(2, result.get(1).get("code").asInt());
        assertEquals(1, result.get(1).get("index").asInt()); assertEquals("A", result.get(0).get("owner").asText());
        assertFalse(input.has("item")); assertFalse(input.has("index"));
    }
    @Test void repeatCanReadCountFromRequest() throws Exception {
        JsonNode template = json("{\"$repeat\":{\"$request\":\"$.count\"},\"template\":{\"id\":{\"$request\":\"$.index\"}}}");
        generator.validate(template);
        assertEquals(json("[{\"id\":0},{\"id\":1},{\"id\":2}]"), generator.generate(template, json("{\"count\":3}")));
    }
    @Test void datasetsSupportKeyIndexAndSeededRandomSelection() throws Exception {
        JsonNode data = json("{\"customers\":[{\"id\":1,\"name\":\"A\"},{\"id\":2,\"name\":\"B\"}]}");
        generator.validateDatasets(data);
        JsonNode lookup = json("{\"$dataset\":\"customers\",\"key\":\"id\",\"value\":{\"$request\":\"$.id\"}}");
        generator.validate(lookup, data);
        assertEquals("B", generator.generate(lookup, json("{\"id\":2.0}"), data, "test").get("name").asText());
        JsonNode indexed = json("{\"$dataset\":\"customers\",\"index\":0}");
        assertEquals("A", generator.generate(indexed, json("{}"), data, "test").get("name").asText());
        JsonNode random = json("{\"$seed\":19,\"$template\":{\"$dataset\":\"customers\"}}");
        generator.validate(random, data);
        assertEquals(generator.generate(random, json("{}"), data, "test"), generator.generate(random, json("{}"), data, "test"));
        assertThrows(IllegalArgumentException.class, () -> generator.generate(lookup, mapper.createObjectNode().put("id", 3), data, "test"));
    }
    @Test void countersAreAtomicScopedAndPreviewDoesNotAdvanceThem() throws Exception {
        JsonNode template = json("{\"$generate\":\"counter\",\"name\":\"orders\",\"start\":10,\"step\":2}");
        generator.validate(template);
        assertEquals(10, generator.generate(template, json("{}"), null, "rule:1").asInt());
        assertEquals(10, generator.preview(template, json("{}"), null).asInt());
        assertEquals(12, generator.generate(template, json("{}"), null, "rule:1").asInt());
        assertEquals(10, generator.generate(template, json("{}"), null, "rule:2").asInt());
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Callable<Long>> calls = new ArrayList<>();
            for (int i = 0; i < 100; i++) calls.add(() -> generator.generate(template, mapper.createObjectNode(), null, "concurrent").asLong());
            Set<Long> values = new HashSet<>(); for (Future<Long> future : pool.invokeAll(calls)) values.add(future.get());
            assertEquals(100, values.size()); assertTrue(values.contains(10L)); assertTrue(values.contains(208L));
        } finally { pool.shutdownNow(); }
    }
    @Test void malformedTemplatesAndRangesFailValidation() throws Exception {
        for (String template : List.of(
            "{\"$seed\":1}", "{\"$template\":{}}", "{\"$choose\":[]}",
            "{\"$generate\":\"integer\",\"min\":10,\"max\":2}",
            "{\"$generate\":\"counter\",\"name\":\"x\",\"step\":0}",
            "{\"$request\":\"$.x\",\"$generate\":\"uuid\"}",
            "{\"$dataset\":\"missing\"}", "{\"$repeat\":10001,\"template\":0}",
            "{\"$repeat\":\"3\",\"template\":0}")) {
            JsonNode node = json(template);
            assertThrows(IllegalArgumentException.class, () -> generator.validate(node), template);
        }
    }
    @Test void runtimeExpansionLimitsApplyToRequestDrivenCounts() throws Exception {
        JsonNode template = json("{\"$repeat\":{\"$request\":\"$.count\"},\"template\":0}");
        generator.validate(template);
        assertThrows(IllegalArgumentException.class, () -> generator.generate(template, mapper.createObjectNode().put("count", 10001)));
        assertThrows(IllegalArgumentException.class, () -> generator.generate(template, mapper.createObjectNode().put("count", -1)));
        assertThrows(IllegalArgumentException.class, () -> generator.generate(template, mapper.createObjectNode().put("count", 2.5)));
    }
    @Test void hostGeneratorsParticipateInValidationAndSeededRandomness() throws Exception {
        ValueGenerator code = new ValueGenerator() {
            public void validate(JsonNode node) { if (!node.has("prefix")) throw new IllegalArgumentException("prefix required"); }
            public JsonNode generate(JsonNode node, JsonNode input, Random random, Clock clock) {
                return com.fasterxml.jackson.databind.node.TextNode.valueOf(node.path("prefix").asText() + random.nextInt(1000));
            }
        };
        var custom = new JsonResponseGenerator(new Conditions(mapper), Clock.systemUTC(), Map.of("code", code));
        JsonNode template = json("{\"$seed\":42,\"$template\":{\"$generate\":\"code\",\"prefix\":\"C-\"}}");
        custom.validate(template);
        assertEquals(custom.generate(template, json("{}")), custom.generate(template, json("{}")));
        JsonNode invalid = json("{\"$generate\":\"code\"}");
        assertThrows(IllegalArgumentException.class, () -> custom.validate(invalid));
        assertThrows(IllegalArgumentException.class, () -> new JsonResponseGenerator(new Conditions(mapper), Clock.systemUTC(), Map.of("uuid", code)));
    }
}
