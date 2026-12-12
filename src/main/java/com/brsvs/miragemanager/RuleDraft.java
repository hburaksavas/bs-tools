package com.brsvs.miragemanager;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.Rule;
import com.brsvs.mirage.core.RuleDefinition;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Editable text form of a rule; converts to/from Mirage's {@link RuleDefinition}. */
public final class RuleDraft {
    public static final List<String> CONTENT_TYPES = List.of("MATCH", "RESPONSE", "HEADERS", "EXCEPTION", "TARGET_SIGNATURE", "DATASET");

    public long id;
    public long revision;
    public String name = "";
    public boolean enabled;
    public String code = "";
    public Invocation.TargetType targetType = Invocation.TargetType.FEIGN;
    public String targetName = "";
    public String methodName = "";
    public String httpMethod = "";
    public String pathPattern = "";
    public String priority = "100";
    public Rule.Action action = Rule.Action.RETURN;
    public String httpStatus = "200";
    public String delayMs = "0";
    public boolean logBody;
    /** Blank text means the content row is absent. */
    public final Map<String, String> contents = new LinkedHashMap<>();

    public RuleDraft() { CONTENT_TYPES.forEach(t -> contents.put(t, "")); }

    public static RuleDraft from(RuleDefinition definition, ObjectMapper mapper) {
        RuleDraft d = new RuleDraft(); Rule r = definition.rule();
        d.id = r.id(); d.revision = r.revision(); d.name = nz(definition.name()); d.enabled = definition.enabled();
        d.code = nz(r.code()); d.targetType = r.targetType(); d.targetName = nz(r.targetName()); d.methodName = nz(r.methodName());
        d.httpMethod = nz(r.httpMethod()); d.pathPattern = nz(r.pathPattern()); d.priority = String.valueOf(r.priority());
        d.action = r.action(); d.httpStatus = String.valueOf(r.httpStatus()); d.delayMs = String.valueOf(r.delayMs()); d.logBody = r.logBody();
        r.contents().forEach((type, json) -> d.contents.put(type, pretty(mapper, json)));
        return d;
    }

    /** @throws DraftException naming the field or content tab that is wrong */
    public RuleDefinition toDefinition(ObjectMapper mapper) {
        Map<String, JsonNode> parsed = new LinkedHashMap<>();
        for (var e : contents.entrySet()) {
            if (e.getValue() == null || e.getValue().isBlank()) continue;
            try {
                JsonNode json = mapper.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(e.getValue());
                if (json == null || json.isMissingNode()) continue;
                parsed.put(e.getKey(), json);
            } catch (JsonProcessingException ex) {
                throw new DraftException(e.getKey(), e.getKey() + " geçerli JSON değil: " + ex.getOriginalMessage()
                    + (ex.getLocation() == null ? "" : " (satır " + ex.getLocation().getLineNr() + ", sütun " + ex.getLocation().getColumnNr() + ")"));
            }
        }
        Rule rule = new Rule(id, revision, code.trim(), targetType, targetName.trim(), blankToNull(methodName),
            blankToNull(httpMethod == null ? null : httpMethod.toUpperCase(java.util.Locale.ROOT)), blankToNull(pathPattern),
            integer("priority", priority), action, integer("httpStatus", httpStatus), longValue("delayMs", delayMs), logBody, parsed);
        return new RuleDefinition(name.trim(), enabled, rule);
    }

    /** Copy for "duplicate": new rule, disabled, distinct code. */
    public RuleDraft duplicate() {
        RuleDraft d = new RuleDraft();
        d.name = name + " (kopya)"; d.enabled = false; d.code = code + "_COPY"; d.targetType = targetType; d.targetName = targetName;
        d.methodName = methodName; d.httpMethod = httpMethod; d.pathPattern = pathPattern; d.priority = priority; d.action = action;
        d.httpStatus = httpStatus; d.delayMs = delayMs; d.logBody = logBody; d.contents.putAll(contents);
        return d;
    }

    public static String pretty(ObjectMapper mapper, JsonNode json) {
        try { return mapper.writerWithDefaultPrettyPrinter().writeValueAsString(json); }
        catch (JsonProcessingException e) { return json.toString(); }
    }

    private static int integer(String field, String text) {
        try { return Integer.parseInt(text.trim()); }
        catch (RuntimeException e) { throw new DraftException(field, field + " tam sayı olmalı"); }
    }
    private static long longValue(String field, String text) {
        try { return Long.parseLong(text.trim()); }
        catch (RuntimeException e) { throw new DraftException(field, field + " tam sayı olmalı"); }
    }
    private static String nz(String s) { return s == null ? "" : s; }
    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    /** Input error tied to a form field or content type. */
    public static final class DraftException extends IllegalArgumentException {
        private final String field;
        public DraftException(String field, String message) { super(message); this.field = field; }
        public String field() { return field; }
    }
}
