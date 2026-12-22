package com.brsvs.mirage.core;

import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.util.AntPathMatcher;
import java.util.*;

public final class MockEngine {
    private final RuleCache cache;
    private final Conditions conditions;
    private final JsonResponseGenerator generator;
    private final InvocationJournal journal;
    private final AntPathMatcher paths = new AntPathMatcher();
    public MockEngine(RuleCache cache, Conditions conditions, JsonResponseGenerator generator, InvocationJournal journal) {
        this.cache = cache; this.conditions = conditions; this.generator = generator; this.journal = journal;
    }
    public MockResult execute(Invocation call) {
        long start = System.nanoTime();
        Rule selected = null;
        JsonNode input = call.input();
        try {
            for (Rule rule : cache.snapshot()) {
                if (!targets(rule, call)) continue;
                JsonNode candidate = inputFor(rule, call);
                if (conditions.matches(rule.content("MATCH"), candidate)) { selected = rule; input = candidate; break; }
            }
            if (selected == null || selected.action() == Rule.Action.PROCEED) {
                log(call, selected, selected == null ? "NO_MATCH" : "REAL_CALL", start, null, null, null);
                return MockResult.proceed();
            }
            if (selected.delayMs() > 0) Thread.sleep(selected.delayMs());
            if (selected.action() == Rule.Action.THROW) {
                JsonNode ex = selected.content("EXCEPTION");
                throw new MockException(ex.path("code").asText("MOCK_ERROR"), ex.path("message").asText("Mocked exception"));
            }
            String scope = selected.id() + ":" + selected.revision();
            JsonNode body = generator.generate(selected.content("RESPONSE"), input, selected.content("DATASET"), scope);
            JsonNode headerNode = generator.generate(selected.content("HEADERS"), input, selected.content("DATASET"), scope);
            Map<String, String> headers = new LinkedHashMap<>();
            if (headerNode.isObject()) headerNode.fields().forEachRemaining(e -> headers.put(e.getKey(), e.getValue().asText()));
            log(call, selected, "MOCK_RETURN", start, selected.httpStatus(), body, null);
            return new MockResult(true, selected.id(), selected.revision(), selected.httpStatus(), Map.copyOf(headers), body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log(call, selected, "ENGINE_ERROR", start, null, null, "Interrupted");
            throw new IllegalStateException("Mock interrupted", e);
        } catch (RuntimeException e) {
            log(call, selected, e instanceof MockException ? "MOCK_THROW" : "ENGINE_ERROR", start, null, null, e.toString());
            throw e;
        }
    }
    public boolean hasHttpCandidate(Invocation.TargetType type, String target, String method, String path) {
        return cache.snapshot().stream().anyMatch(r -> r.targetType() == type && r.targetName().equals(target)
            && (r.httpMethod() == null || r.httpMethod().equalsIgnoreCase(method))
            && (r.pathPattern() == null || paths.match(r.pathPattern(), path)));
    }
    /**
     * HTTP input as seen by MATCH and response templates: the adapter's body/headers/query plus the request path and
     * the URI template variables of the rule's pattern, so /orders/{id} exposes $.pathParams.id.
     */
    private JsonNode inputFor(Rule r, Invocation c) {
        if (c.type() == Invocation.TargetType.BEAN || !(c.input() instanceof ObjectNode original) || c.path() == null) return c.input();
        ObjectNode input = original.deepCopy();
        input.put("path", c.path());
        ObjectNode params = input.putObject("pathParams");
        if (r.pathPattern() != null) paths.extractUriTemplateVariables(r.pathPattern(), c.path()).forEach(params::put);
        return input;
    }
    private boolean targets(Rule r, Invocation c) {
        if (r.targetType() != c.type() || !r.targetName().equals(c.target())) return false;
        if (c.type() == Invocation.TargetType.BEAN) return Objects.equals(r.methodName(), c.operation())
            && r.content("TARGET_SIGNATURE").equals(c.input().path("parameterTypes"));
        return (r.httpMethod() == null || r.httpMethod().equalsIgnoreCase(c.operation()))
            && (r.pathPattern() == null || paths.match(r.pathPattern(), c.path()));
    }
    private void log(Invocation c, Rule r, String outcome, long start, Integer status, JsonNode response, String error) {
        try { journal.record(c, r, outcome, (System.nanoTime() - start) / 1_000_000, status, response, error); }
        catch (RuntimeException e) { org.slf4j.LoggerFactory.getLogger(MockEngine.class).error("Mirage journal rejected record", e); }
    }
}
