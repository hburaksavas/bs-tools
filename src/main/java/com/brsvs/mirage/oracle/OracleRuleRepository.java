package com.brsvs.mirage.oracle;

import com.brsvs.mirage.core.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import java.util.*;

public final class OracleRuleRepository implements RuleRepository {
    // One statement gives one Oracle read-consistent snapshot, including all child rows.
    private static final String SQL = """
        SELECT r.*, c.ID AS CONTENT_ID, c.CONTENT_TYPE, c.BLOCK_COUNT, c.CONTENT_HASH,
               b.BLOCK_NO, b.BLOCK_DATA
        FROM MOCK_RULE r
        LEFT JOIN MOCK_CONTENT c ON c.RULE_ID = r.ID
        LEFT JOIN MOCK_DATA_BLOCK b ON b.CONTENT_ID = c.ID
        """;
    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    public OracleRuleRepository(JdbcTemplate jdbc, ObjectMapper mapper) { this.jdbc = jdbc; this.mapper = mapper; }

    @Override public List<Rule> load() {
        return read(" WHERE r.ENABLED = 'Y'").stream().map(RuleDefinition::rule).toList();
    }
    public List<RuleDefinition> list() { return read(""); }
    public Optional<RuleDefinition> find(long id) { return read(" WHERE r.ID = ?", id).stream().findFirst(); }
    private List<RuleDefinition> read(String where, Object... args) {
        return jdbc.query(SQL + where + " ORDER BY r.PRIORITY, r.ID, c.ID, b.BLOCK_NO", (ResultSetExtractor<List<RuleDefinition>>) rs -> {
            Map<Long, Rule> rules = new LinkedHashMap<>();
            Map<Long, String> names = new HashMap<>();
            Map<Long, Boolean> enabled = new HashMap<>();
            Map<Long, LinkedHashMap<Long, Content>> contents = new HashMap<>();
            while (rs.next()) {
                long id = rs.getLong("ID");
                if (!rules.containsKey(id)) {
                    names.put(id, rs.getString("NAME")); enabled.put(id, "Y".equals(rs.getString("ENABLED")));
                    rules.put(id, new Rule(id, rs.getLong("REVISION"), rs.getString("RULE_CODE"),
                        Invocation.TargetType.valueOf(rs.getString("TARGET_TYPE")), rs.getString("TARGET_NAME"),
                        rs.getString("METHOD_NAME"), rs.getString("HTTP_METHOD"), rs.getString("PATH_PATTERN"),
                        rs.getInt("PRIORITY"), Rule.Action.valueOf(rs.getString("ACTION_TYPE")),
                        rs.getInt("HTTP_STATUS"), rs.getLong("DELAY_MS"), "Y".equals(rs.getString("LOG_BODY")), Map.of()));
                }
                long contentId = rs.getLong("CONTENT_ID");
                if (rs.wasNull()) continue;
                var ruleContents = contents.computeIfAbsent(id, ignored -> new LinkedHashMap<>());
                Content content = ruleContents.get(contentId);
                if (content == null) {
                    content = new Content(rs.getString("CONTENT_TYPE"), rs.getInt("BLOCK_COUNT"), rs.getString("CONTENT_HASH"));
                    ruleContents.put(contentId, content);
                }
                int block = rs.getInt("BLOCK_NO");
                if (!rs.wasNull()) content.add(block, rs.getString("BLOCK_DATA"));
            }
            List<RuleDefinition> result = new ArrayList<>();
            for (Rule r : rules.values()) {
                Map<String, JsonNode> parsed = new HashMap<>();
                for (Content c : contents.getOrDefault(r.id(), new LinkedHashMap<>()).values()) {
                    String text = c.finish();
                    try {
                        JsonNode json = mapper.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(text);
                        if (json == null) throw new IllegalArgumentException("Empty content");
                        parsed.put(c.type, json);
                    } catch (java.io.IOException e) { throw new IllegalArgumentException("Invalid JSON in rule " + r.code(), e); }
                }
                result.add(new RuleDefinition(names.get(r.id()), enabled.get(r.id()), new Rule(r.id(), r.revision(), r.code(), r.targetType(), r.targetName(), r.methodName(),
                    r.httpMethod(), r.pathPattern(), r.priority(), r.action(), r.httpStatus(), r.delayMs(), r.logBody(), parsed)));
            }
            return List.copyOf(result);
        }, args);
    }
    private static final class Content {
        final String type; final int count; final String hash; final StringBuilder text = new StringBuilder(); int next = 1;
        Content(String type, int count, String hash) { this.type = type; this.count = count; this.hash = hash; }
        void add(int block, String value) {
            if (block != next++) throw new IllegalArgumentException("Missing/out-of-order block");
            text.append(value);
        }
        String finish() {
            if (next - 1 != count) throw new IllegalArgumentException("Block count mismatch");
            String value = text.toString();
            if (hash != null && !hash.equalsIgnoreCase(DataBlocks.hash(value))) throw new IllegalArgumentException("Content hash mismatch");
            return value;
        }
    }
}
