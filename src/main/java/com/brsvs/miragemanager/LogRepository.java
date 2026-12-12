package com.brsvs.miragemanager;

import org.springframework.jdbc.core.JdbcTemplate;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only access to MOCK_INVOCATION_LOG and its block-split contents. */
public final class LogRepository {
    public record Entry(long id, Instant createdAt, String traceId, String instanceId, String targetType, String targetName,
                        String operation, Long ruleId, Long ruleRevision, String outcome, long durationMs, Integer httpStatus,
                        String errorMessage) { }
    /** Distinct called operation with its call count. */
    public record OperationStat(String targetType, String targetName, String operation, long count, Instant lastSeen) { }
    public record Filter(Long ruleId, String outcome, String text, int limit) {
        public Filter { limit = Math.max(1, Math.min(limit, 5000)); }
    }

    private final JdbcTemplate jdbc;
    public LogRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Entry> recent(Filter filter) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<>();
        if (filter.ruleId() != null) { where.append(" AND RULE_ID = ?"); args.add(filter.ruleId()); }
        if (filter.outcome() != null && !filter.outcome().isBlank()) { where.append(" AND OUTCOME = ?"); args.add(filter.outcome()); }
        if (filter.text() != null && !filter.text().isBlank()) {
            where.append(" AND (UPPER(TARGET_NAME) LIKE ? OR UPPER(OPERATION) LIKE ? OR UPPER(TRACE_ID) LIKE ?)");
            String like = "%" + filter.text().trim().toUpperCase(java.util.Locale.ROOT) + "%";
            args.add(like); args.add(like); args.add(like);
        }
        // Oracle 12c+ row limiting; H2 in Oracle mode supports the same clause.
        String sql = "SELECT * FROM MOCK_INVOCATION_LOG" + where + " ORDER BY CREATED_AT DESC, ID DESC FETCH FIRST " + filter.limit() + " ROWS ONLY";
        return jdbc.query(sql, (rs, i) -> {
            Timestamp created = rs.getTimestamp("CREATED_AT");
            long ruleId = rs.getLong("RULE_ID"); boolean noRule = rs.wasNull();
            long revision = rs.getLong("RULE_REVISION"); boolean noRevision = rs.wasNull();
            int status = rs.getInt("HTTP_STATUS"); boolean noStatus = rs.wasNull();
            return new Entry(rs.getLong("ID"), created == null ? null : created.toInstant(), rs.getString("TRACE_ID"),
                rs.getString("INSTANCE_ID"), rs.getString("TARGET_TYPE"), rs.getString("TARGET_NAME"), rs.getString("OPERATION"),
                noRule ? null : ruleId, noRevision ? null : revision, rs.getString("OUTCOME"), rs.getLong("DURATION_MS"),
                noStatus ? null : status, rs.getString("ERROR_MESSAGE"));
        }, args.toArray());
    }

    /** Most recently used operations; bounded so large logs stay cheap (uses IX_MOCK_LOG_CREATED via the time window). */
    public List<OperationStat> operationStats(int days, int limit) {
        String sql = "SELECT TARGET_TYPE, TARGET_NAME, OPERATION, COUNT(*) AS CALLS, MAX(CREATED_AT) AS LAST_SEEN FROM MOCK_INVOCATION_LOG"
            + " WHERE CREATED_AT >= ?"
            + " GROUP BY TARGET_TYPE, TARGET_NAME, OPERATION ORDER BY MAX(CREATED_AT) DESC FETCH FIRST " + Math.max(1, Math.min(limit, 5000)) + " ROWS ONLY";
        return jdbc.query(sql, (rs, i) -> {
            Timestamp last = rs.getTimestamp("LAST_SEEN");
            return new OperationStat(rs.getString("TARGET_TYPE"), rs.getString("TARGET_NAME"), rs.getString("OPERATION"),
                rs.getLong("CALLS"), last == null ? null : last.toInstant());
        }, Timestamp.from(Instant.now().minus(java.time.Duration.ofDays(days))));
    }

    /** REQUEST / RESPONSE / ERROR_DETAIL texts of one log row, blocks joined in order. */
    public Map<String, String> contents(long logId) {
        Map<String, StringBuilder> parts = new LinkedHashMap<>();
        jdbc.query("""
            SELECT c.CONTENT_TYPE, b.BLOCK_DATA FROM MOCK_LOG_CONTENT c
            JOIN MOCK_LOG_DATA_BLOCK b ON b.CONTENT_ID = c.ID
            WHERE c.LOG_ID = ? ORDER BY c.CONTENT_TYPE, b.BLOCK_NO
            """, rs -> { parts.computeIfAbsent(rs.getString(1), k -> new StringBuilder()).append(rs.getString(2)); }, logId);
        Map<String, String> result = new LinkedHashMap<>();
        parts.forEach((k, v) -> result.put(k, v.toString()));
        return result;
    }
}
