package com.brsvs.mirage;

import com.brsvs.mirage.core.*;
import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.oracle.DataBlocks;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;

class EngineTest {
    final ObjectMapper mapper = new ObjectMapper();
    final Conditions conditions = new Conditions(mapper);
    final JsonResponseGenerator generator = new JsonResponseGenerator(conditions, Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC));
    JsonNode json(String text) throws Exception { return mapper.readTree(text); }
    Rule rule(long id, int priority, String match, String response) throws Exception {
        Map<String, JsonNode> content = new HashMap<>();
        if (match != null) content.put("MATCH", json(match));
        content.put("RESPONSE", json(response));
        return new Rule(id, 1, "R" + id, Invocation.TargetType.FEIGN, "payments", null, "POST", "/payments", priority,
            Rule.Action.RETURN, 200, 0, false, content);
    }
    Invocation call(String body) throws Exception { return new Invocation(Invocation.TargetType.FEIGN, "payments", "POST", "/payments", json(body), Map.of()); }
    @Test void numericalComparisonAndNullAreTyped() throws Exception {
        assertTrue(conditions.matches(json("{\"path\":\"$.amount\",\"operator\":\"EQ\",\"value\":10.0}"), json("{\"amount\":10}")));
        assertFalse(conditions.matches(json("{\"path\":\"$.amount\",\"value\":10}"), json("{\"amount\":\"10\"}")));
        assertTrue(conditions.matches(json("{\"path\":\"$.a\",\"value\":null}"), json("{\"a\":null}")));
        assertFalse(conditions.matches(json("{\"path\":\"$.a\",\"value\":null}"), json("{}")));
    }
    @Test void combinedConditions() throws Exception {
        JsonNode match = json("{\"all\":[{\"path\":\"$.amount\",\"operator\":\"GT\",\"value\":5},{\"not\":{\"path\":\"$.blocked\",\"value\":true}}]}");
        conditions.validate(match);
        assertTrue(conditions.matches(match, json("{\"amount\":6,\"blocked\":false}")));
        assertFalse(conditions.matches(match, json("{\"amount\":6,\"blocked\":true}")));
    }
    @Test void invalidOperatorRejectedBeforeActivation() throws Exception {
        JsonNode match = json("{\"path\":\"$.amount\",\"operator\":\"BOGUS\",\"value\":5}");
        assertThrows(IllegalArgumentException.class, () -> conditions.validate(match));
    }
    @Test void generatedResponsePreservesNestedTypesAndDefaults() throws Exception {
        JsonNode template = json("{\"amount\":{\"$request\":\"$.amount\"},\"items\":{\"$request\":\"$.items\"},\"missing\":{\"$request\":\"$.missing\",\"default\":false},\"at\":{\"$generate\":\"timestamp\"}}");
        JsonNode result = generator.generate(template, json("{\"amount\":12.5,\"items\":[{\"id\":1}]}"));
        assertTrue(result.get("amount").isNumber()); assertTrue(result.get("items").isArray());
        assertFalse(result.get("missing").asBoolean()); assertEquals("2026-01-01T00:00:00Z", result.get("at").asText());
    }
    @Test void conditionalResponseAndMissingRequiredSource() throws Exception {
        assertEquals("yes", generator.generate(json("{\"$if\":{\"path\":\"$.ok\",\"value\":true},\"then\":\"yes\",\"else\":\"no\"}"), json("{\"ok\":true}")).asText());
        JsonNode template = json("{\"$request\":\"$.missing\"}");
        assertThrows(IllegalArgumentException.class, () -> generator.generate(template, mapper.createObjectNode()));
    }
    @Test void pathTemplateVariablesReachMatchAndResponse() throws Exception {
        Map<String, JsonNode> content = new HashMap<>();
        content.put("MATCH", json("{\"path\":\"$.pathParams.id\",\"operator\":\"NE\",\"value\":\"0\"}"));
        content.put("RESPONSE", json("{\"id\":{\"$request\":\"$.pathParams.id\"},\"line\":{\"$request\":\"$.pathParams.line\"},\"path\":{\"$request\":\"$.path\"}}"));
        Rule r = new Rule(1, 1, "R1", Invocation.TargetType.HTTP_IN, "orders", null, "GET", "/orders/{id}/lines/{line}", 1,
            Rule.Action.RETURN, 200, 0, false, content);
        try (RuleCache cache = new RuleCache(() -> List.of(r), conditions, generator)) {
            cache.refresh();
            MockEngine engine = new MockEngine(cache, conditions, generator, InvocationJournal.noop());
            JsonNode in = json("{\"body\":null,\"headers\":{},\"query\":{}}");
            MockResult hit = engine.execute(new Invocation(Invocation.TargetType.HTTP_IN, "orders", "GET", "/orders/42/lines/7", in, Map.of()));
            assertEquals(json("{\"id\":\"42\",\"line\":\"7\",\"path\":\"/orders/42/lines/7\"}"), hit.body());
            assertFalse(in.has("pathParams"), "adapter input is not modified");
            assertFalse(engine.execute(new Invocation(Invocation.TargetType.HTTP_IN, "orders", "GET", "/orders/0/lines/7", in, Map.of())).mocked());
        }
    }
    @Test void priorityAndIdProduceStableSelection() throws Exception {
        try (RuleCache cache = new RuleCache(() -> {
            try { return List.of(rule(2, 10, null, "2"), rule(1, 10, null, "1"), rule(3, 20, null, "3")); }
            catch (Exception e) { throw new RuntimeException(e); }
        }, conditions, generator)) {
            cache.refresh();
            assertEquals(1, new MockEngine(cache, conditions, generator, InvocationJournal.noop()).execute(call("{}")).ruleId());
        }
    }
    @Test void malformedRefreshKeepsPreviousSnapshot() throws Exception {
        AtomicReference<List<Rule>> source = new AtomicReference<>(List.of(rule(1, 1, null, "{}")));
        try (RuleCache cache = new RuleCache(source::get, conditions, generator)) {
            cache.refresh();
            source.set(List.of(rule(2, 1, "{\"path\":\"$.a\",\"operator\":\"INVALID\",\"value\":1}", "{}")));
            assertThrows(IllegalArgumentException.class, cache::refresh);
            assertEquals(1, cache.snapshot().get(0).id());
            source.set(List.of()); cache.refresh(); assertTrue(cache.snapshot().isEmpty());
        }
    }
    @Test void noMatchProceedsAndJournalFailureDoesNotBreakMock() throws Exception {
        Rule r = rule(1, 1, "{\"path\":\"$.amount\",\"value\":10}", "{}");
        try (RuleCache cache = new RuleCache(() -> List.of(r), conditions, generator)) {
            cache.refresh();
            MockEngine engine = new MockEngine(cache, conditions, generator, (a,b,c,d,e,f,g) -> { throw new RuntimeException("DB down"); });
            assertFalse(engine.execute(call("{\"amount\":1}")).mocked());
            assertTrue(engine.execute(call("{\"amount\":10}")).mocked());
        }
    }
    @Test void unicodeBlocksRoundTripWithinByteLimit() {
        String original = "ş😀汉".repeat(3000);
        List<String> blocks = DataBlocks.split(original);
        assertEquals(original, String.join("", blocks));
        assertTrue(blocks.size() > 1);
        blocks.forEach(b -> assertTrue(b.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= 4000));
        assertEquals(64, DataBlocks.hash(original).length());
    }
    @Test void unpairedSurrogatesRejected() { assertThrows(IllegalArgumentException.class, () -> DataBlocks.split("\uD800")); }
}
