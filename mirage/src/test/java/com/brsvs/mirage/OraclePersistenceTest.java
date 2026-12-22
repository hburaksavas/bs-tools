package com.brsvs.mirage;

import com.brsvs.mirage.core.*;
import com.brsvs.mirage.oracle.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;
import java.sql.ResultSet;
import java.util.*;
import java.util.concurrent.atomic.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OraclePersistenceTest {
    final ObjectMapper mapper = new ObjectMapper();

    Map<String, Object> row(int number, int count, String body, String hash) {
        Map<String, Object> r = new HashMap<>();
        r.put("ID", 1L); r.put("REVISION", 2L); r.put("RULE_CODE", "TEST"); r.put("TARGET_TYPE", "FEIGN");
        r.put("TARGET_NAME", "payments"); r.put("HTTP_METHOD", "POST"); r.put("PATH_PATTERN", "/payments");
        r.put("PRIORITY", 10); r.put("ACTION_TYPE", "RETURN"); r.put("HTTP_STATUS", 200); r.put("DELAY_MS", 0);
        r.put("LOG_BODY", "Y"); r.put("CONTENT_ID", 10L); r.put("CONTENT_TYPE", "RESPONSE");
        r.put("BLOCK_COUNT", count); r.put("CONTENT_HASH", hash); r.put("BLOCK_NO", number); r.put("BLOCK_DATA", body);
        return r;
    }
    @SuppressWarnings("unchecked")
    OracleRuleRepository repository(List<Map<String, Object>> rows) throws Exception {
        ResultSet rs = mock(ResultSet.class);
        AtomicInteger cursor = new AtomicInteger(-1); AtomicBoolean wasNull = new AtomicBoolean();
        when(rs.next()).thenAnswer(i -> cursor.incrementAndGet() < rows.size());
        when(rs.wasNull()).thenAnswer(i -> wasNull.get());
        when(rs.getString(anyString())).thenAnswer(i -> {
            Object v = rows.get(cursor.get()).get(i.getArgument(0)); wasNull.set(v == null); return v == null ? null : v.toString();
        });
        when(rs.getLong(anyString())).thenAnswer(i -> {
            Number v = (Number) rows.get(cursor.get()).get(i.getArgument(0)); wasNull.set(v == null); return v == null ? 0L : v.longValue();
        });
        when(rs.getInt(anyString())).thenAnswer(i -> {
            Number v = (Number) rows.get(cursor.get()).get(i.getArgument(0)); wasNull.set(v == null); return v == null ? 0 : v.intValue();
        });
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.query(anyString(), any(ResultSetExtractor.class), any(Object[].class))).thenAnswer(i -> ((ResultSetExtractor<?>) i.getArgument(1)).extractData(rs));
        return new OracleRuleRepository(jdbc, mapper);
    }
    @Test void orderedBlocksBecomeOneValidatedJson() throws Exception {
        String text = "{\"amount\":1000}";
        var repo = repository(List.of(row(1, 2, "{\"amount\":", DataBlocks.hash(text)), row(2, 2, "1000}", DataBlocks.hash(text))));
        Rule rule = repo.load().get(0);
        assertEquals(1000, rule.content("RESPONSE").get("amount").asInt()); assertEquals(2, rule.revision());
    }
    @Test void missingAndCorruptBlocksAreRejected() throws Exception {
        var missing = repository(List.of(row(2, 2, "{}", null)));
        assertThrows(IllegalArgumentException.class, missing::load);
        var corrupt = repository(List.of(row(1, 1, "{}", DataBlocks.hash("other"))));
        assertThrows(IllegalArgumentException.class, corrupt::load);
    }
    @Test void trailingJsonIsRejected() throws Exception {
        var repo = repository(List.of(row(1, 1, "{} {}", null)));
        assertThrows(IllegalArgumentException.class, repo::load);
    }
    @Test void journalCommitsSummaryAndChunksTogether() throws Exception {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenReturn(1L, 2L, 3L);
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        Rule rule = new Rule(1, 1, "R", Invocation.TargetType.BEAN, "service", "find", null, null, 1, Rule.Action.RETURN, 200, 0, true, Map.of());
        OracleInvocationJournal journal = new OracleInvocationJournal(jdbc, manager, "instance", 10);
        journal.record(new Invocation(Invocation.TargetType.BEAN, "service", "find", null, mapper.readTree("{\"arguments\":[1]}"), Map.of()),
            rule, "MOCK_RETURN", 1, null, mapper.readTree("{\"id\":1}"), null);
        journal.close();
        assertEquals(0, journal.failedCount()); assertEquals(0, journal.droppedCount());
        verify(manager).commit(any()); verify(manager, never()).rollback(any());
        verify(jdbc, times(3)).queryForObject(anyString(), eq(Long.class));
    }
    @Test void journalFailureRollsBackWithoutEscapingCaller() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class))).thenThrow(new IllegalStateException("DB unavailable"));
        PlatformTransactionManager manager = mock(PlatformTransactionManager.class);
        when(manager.getTransaction(any())).thenAnswer(i -> new SimpleTransactionStatus());
        OracleInvocationJournal journal = new OracleInvocationJournal(jdbc, manager, "instance", 10);
        assertDoesNotThrow(() -> journal.record(new Invocation(Invocation.TargetType.BEAN, "service", "find", null, mapper.createObjectNode(), Map.of()),
            null, "NO_MATCH", 1, null, null, null));
        journal.close();
        assertEquals(1, journal.failedCount()); verify(manager).rollback(any());
    }
}
