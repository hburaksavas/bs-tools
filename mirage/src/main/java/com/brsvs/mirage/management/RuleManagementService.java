package com.brsvs.mirage.management;

import com.brsvs.mirage.core.*;
import com.brsvs.mirage.oracle.*;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import java.util.*;

/** Explicit Java management API; no admin HTTP endpoints are installed. */
public final class RuleManagementService {
    private final JdbcTemplate jdbc;
    private final OracleRuleRepository repository;
    private final RuleValidator validator;
    private final JsonResponseGenerator generator;
    private final TransactionTemplate transaction;
    public RuleManagementService(JdbcTemplate jdbc, PlatformTransactionManager manager, OracleRuleRepository repository,
                                 RuleValidator validator, JsonResponseGenerator generator) {
        this.jdbc = jdbc; this.repository = repository; this.validator = validator; this.generator = generator;
        transaction = new TransactionTemplate(manager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }
    public List<RuleDefinition> list() { return repository.list(); }
    public Optional<RuleDefinition> find(long id) { return repository.find(id); }
    public void validate(RuleDefinition definition) { validator.validate(definition); }
    public JsonNode preview(RuleDefinition definition, JsonNode input) {
        validator.validate(definition);
        if (definition.rule().action() != Rule.Action.RETURN) throw new IllegalArgumentException("Preview requires RETURN action");
        return generator.preview(definition.rule().content("RESPONSE"), input, definition.rule().content("DATASET"));
    }
    public RuleDefinition create(RuleDefinition definition) {
        validator.validate(definition);
        RuleDefinition detached = copy(definition, 0, 1);
        return transaction.execute(status -> {
            long id = Objects.requireNonNull(jdbc.queryForObject("SELECT SEQ_MOCK_RULE.NEXTVAL FROM DUAL", Long.class));
            RuleDefinition saved = copy(detached, id, 1); Rule r = saved.rule();
            jdbc.update("""
                INSERT INTO MOCK_RULE (ID, RULE_CODE, NAME, TARGET_TYPE, TARGET_NAME, METHOD_NAME, HTTP_METHOD,
                  PATH_PATTERN, PRIORITY, ENABLED, ACTION_TYPE, HTTP_STATUS, DELAY_MS, LOG_BODY, REVISION)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, r.code(), saved.name(), r.targetType().name(), r.targetName(), r.methodName(), r.httpMethod(),
                r.pathPattern(), r.priority(), flag(saved.enabled()), r.action().name(), r.httpStatus(), r.delayMs(), flag(r.logBody()), 1);
            writeContents(r); return saved;
        });
    }
    public RuleDefinition update(RuleDefinition definition, long expectedRevision) {
        validator.validate(definition); revision(expectedRevision);
        if (definition.rule().id() <= 0) throw new IllegalArgumentException("Update requires rule ID");
        RuleDefinition saved = copy(definition, definition.rule().id(), Math.addExact(expectedRevision, 1));
        return transaction.execute(status -> {
            Rule r = saved.rule();
            int count = jdbc.update("""
                UPDATE MOCK_RULE SET RULE_CODE=?, NAME=?, TARGET_TYPE=?, TARGET_NAME=?, METHOD_NAME=?, HTTP_METHOD=?,
                  PATH_PATTERN=?, PRIORITY=?, ENABLED=?, ACTION_TYPE=?, HTTP_STATUS=?, DELAY_MS=?, LOG_BODY=?,
                  REVISION=REVISION+1, UPDATED_AT=SYSTIMESTAMP WHERE ID=? AND REVISION=?
                """, r.code(), saved.name(), r.targetType().name(), r.targetName(), r.methodName(), r.httpMethod(), r.pathPattern(),
                r.priority(), flag(saved.enabled()), r.action().name(), r.httpStatus(), r.delayMs(), flag(r.logBody()), r.id(), expectedRevision);
            changed(count);
            jdbc.update("DELETE FROM MOCK_CONTENT WHERE RULE_ID=?", r.id());
            writeContents(r); return saved;
        });
    }
    public long setEnabled(long id, long expectedRevision, boolean enabled) {
        revision(expectedRevision);
        return Objects.requireNonNull(transaction.execute(status -> {
            if (enabled) validator.validate(repository.find(id).orElseThrow(() -> new NoSuchElementException("Rule not found: " + id)));
            changed(jdbc.update("UPDATE MOCK_RULE SET ENABLED=?, REVISION=REVISION+1, UPDATED_AT=SYSTIMESTAMP WHERE ID=? AND REVISION=?",
                flag(enabled), id, expectedRevision));
            return Math.addExact(expectedRevision, 1);
        }));
    }
    public void delete(long id, long expectedRevision) {
        revision(expectedRevision);
        transaction.executeWithoutResult(status -> changed(jdbc.update("DELETE FROM MOCK_RULE WHERE ID=? AND REVISION=?", id, expectedRevision)));
    }
    private void writeContents(Rule rule) {
        for (var content : new TreeMap<>(rule.contents()).entrySet()) {
            String text = content.getValue().toString();
            List<String> blocks = DataBlocks.split(text);
            long id = Objects.requireNonNull(jdbc.queryForObject("SELECT SEQ_MOCK_CONTENT.NEXTVAL FROM DUAL", Long.class));
            jdbc.update("INSERT INTO MOCK_CONTENT (ID,RULE_ID,CONTENT_TYPE,BLOCK_COUNT,CONTENT_HASH) VALUES (?,?,?,?,?)",
                id, rule.id(), content.getKey(), blocks.size(), DataBlocks.hash(text));
            jdbc.batchUpdate("INSERT INTO MOCK_DATA_BLOCK (CONTENT_ID,BLOCK_NO,BLOCK_DATA) VALUES (?,?,?)",
                new org.springframework.jdbc.core.BatchPreparedStatementSetter() {
                    @Override public void setValues(java.sql.PreparedStatement ps, int i) throws java.sql.SQLException {
                        ps.setLong(1, id); ps.setInt(2, i + 1); ps.setString(3, blocks.get(i));
                    }
                    @Override public int getBatchSize() { return blocks.size(); }
                });
        }
    }
    private static RuleDefinition copy(RuleDefinition source, long id, long revision) {
        Rule r = source.rule(); Map<String, JsonNode> contents = new HashMap<>();
        r.contents().forEach((key, value) -> contents.put(key, value.deepCopy()));
        return new RuleDefinition(source.name(), source.enabled(), new Rule(id, revision, r.code(), r.targetType(), r.targetName(),
            r.methodName(), r.httpMethod(), r.pathPattern(), r.priority(), r.action(), r.httpStatus(), r.delayMs(), r.logBody(), contents));
    }
    private static String flag(boolean value) { return value ? "Y" : "N"; }
    private static void revision(long value) { if (value < 1) throw new IllegalArgumentException("Expected revision must be positive"); }
    private static void changed(int rows) {
        if (rows != 1) throw new OptimisticLockingFailureException("Rule deleted or revision changed; reload before editing");
    }
}
