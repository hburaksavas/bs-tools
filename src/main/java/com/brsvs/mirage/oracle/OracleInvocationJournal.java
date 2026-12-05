package com.brsvs.mirage.oracle;

import com.brsvs.mirage.core.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.List;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public final class OracleInvocationJournal implements InvocationJournal, AutoCloseable {
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final String instanceId;
    private final AtomicLong dropped = new AtomicLong();
    private final AtomicLong failed = new AtomicLong();
    private final ThreadPoolExecutor worker;
    public OracleInvocationJournal(JdbcTemplate jdbc, PlatformTransactionManager manager, String instanceId, int capacity) {
        this.jdbc = jdbc; this.instanceId = instanceId;
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(capacity), r -> {
            Thread t = new Thread(r, "mirage-journal"); t.setDaemon(true); return t;
        }, (r, executor) -> { dropped.incrementAndGet(); LoggerFactory.getLogger(getClass()).warn("Mirage journal queue full/closed; record dropped"); });
    }
    @Override public void record(Invocation call, Rule rule, String outcome, long duration, Integer status, JsonNode body, String error) {
        // Detach mutable JSON before handing work to another thread.
        String requestText = rule != null && rule.logBody() ? call.input().toString() : null;
        String responseText = rule != null && rule.logBody() && body != null ? body.toString() : null;
        worker.execute(() -> {
            try { transaction.executeWithoutResult(ignored -> {
                Long id = jdbc.queryForObject("SELECT SEQ_MOCK_INVOCATION_LOG.NEXTVAL FROM DUAL", Long.class);
                jdbc.update("""
                    INSERT INTO MOCK_INVOCATION_LOG
                    (ID, CREATED_AT, TRACE_ID, INSTANCE_ID, TARGET_TYPE, TARGET_NAME, OPERATION,
                     RULE_ID, RULE_REVISION, OUTCOME, DURATION_MS, HTTP_STATUS, ERROR_MESSAGE)
                    VALUES (?, SYSTIMESTAMP, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, truncate(call.metadata().get("traceId"), 100), truncate(instanceId, 100), call.type().name(),
                    truncate(call.target(), 200), truncate(call.operation() + (call.path() == null ? "" : " " + call.path()), 1000),
                    rule == null ? null : rule.id(), rule == null ? null : rule.revision(), outcome, duration, status, truncate(error, 4000));
                if (requestText != null) content(id, "REQUEST", requestText);
                if (responseText != null) content(id, "RESPONSE", responseText);
            }); }
            catch (RuntimeException e) { failed.incrementAndGet(); LoggerFactory.getLogger(getClass()).error("Mirage journal write failed", e); }
        });
    }
    private void content(long logId, String type, String value) {
        Long id = jdbc.queryForObject("SELECT SEQ_MOCK_LOG_CONTENT.NEXTVAL FROM DUAL", Long.class);
        List<String> blocks = DataBlocks.split(value);
        jdbc.update("INSERT INTO MOCK_LOG_CONTENT (ID, LOG_ID, CONTENT_TYPE, BLOCK_COUNT) VALUES (?, ?, ?, ?)", id, logId, type, blocks.size());
        for (int i = 0; i < blocks.size(); i++) jdbc.update("INSERT INTO MOCK_LOG_DATA_BLOCK (CONTENT_ID, BLOCK_NO, BLOCK_DATA) VALUES (?, ?, ?)", id, i + 1, blocks.get(i));
    }
    private static String truncate(String value, int bytes) {
        if (value == null) return null;
        int end = 0, used = 0;
        while (end < value.length()) {
            int cp = value.codePointAt(end);
            int size = new String(Character.toChars(cp)).getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
            if (used + size > bytes) break;
            used += size; end += Character.charCount(cp);
        }
        return value.substring(0, end);
    }
    public long droppedCount() { return dropped.get(); }
    public long failedCount() { return failed.get(); }
    @Override public void close() {
        worker.shutdown();
        try { if (!worker.awaitTermination(5, TimeUnit.SECONDS)) worker.shutdownNow(); }
        catch (InterruptedException e) { worker.shutdownNow(); Thread.currentThread().interrupt(); }
    }
}
