package com.brsvs.miragemanager;

import com.brsvs.mirage.core.RuleDefinition;
import com.brsvs.mirage.core.RuleValidator;
import com.brsvs.mirage.management.RuleManagementService;
import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.oracle.OracleRuleRepository;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import javax.sql.DataSource;
import java.time.Clock;
import java.util.List;
import java.util.Optional;

/**
 * All database work of the manager. Rule writes go through Mirage's own {@link RuleManagementService},
 * so validation, block splitting, hashing and revision checks are identical to the host application.
 */
public final class ManagerBackend implements AutoCloseable {
    private final DataSource dataSource;
    private final AutoCloseable closer;
    private final String description;
    private final RuleManagementService management;
    private final LogRepository logs;
    private final JdbcTemplate jdbc;

    public ManagerBackend(DataSource dataSource, AutoCloseable closer, String description, ObjectMapper mapper) {
        this.dataSource = dataSource; this.closer = closer; this.description = description;
        jdbc = new JdbcTemplate(dataSource);
        Conditions conditions = new Conditions(mapper);
        // Custom ValueGenerator beans of host applications are not available here; such rules fail validation.
        JsonResponseGenerator generator = new JsonResponseGenerator(conditions, Clock.systemUTC());
        OracleRuleRepository repository = new OracleRuleRepository(jdbc, mapper);
        management = new RuleManagementService(jdbc, new DataSourceTransactionManager(dataSource), repository,
            new RuleValidator(conditions, generator), generator);
        logs = new LogRepository(jdbc);
    }

    /** Opens a small pool and checks that the Mirage tables are reachable. */
    public static ManagerBackend connect(ConnectionProfile profile, char[] password, ObjectMapper mapper) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(profile.url());
        config.setUsername(profile.user());
        config.setPassword(new String(password));
        config.setMaximumPoolSize(2);
        config.setMinimumIdle(0);
        config.setConnectionTimeout(15_000);
        config.setPoolName("mirage-manager");
        config.setAutoCommit(true);
        if (profile.schema() != null && !profile.schema().isBlank()) config.setSchema(profile.schema().trim());
        HikariDataSource source = new HikariDataSource(config);
        try {
            ManagerBackend backend = new ManagerBackend(source, source, profile.user() + " @ " + profile.url(), mapper);
            backend.checkSchema();
            return backend;
        } catch (RuntimeException e) { source.close(); throw e; }
    }

    public void checkSchema() {
        try { jdbc.queryForObject("SELECT COUNT(*) FROM MOCK_RULE", Long.class); }
        catch (RuntimeException e) {
            throw new IllegalStateException("MOCK_RULE tablosuna erişilemedi. Mirage şeması (001_create_schema.sql) bu kullanıcıda/şemada kurulu mu?", e);
        }
    }

    public String description() { return description; }

    private com.brsvs.miragemanager.openapi.SpecCatalog catalog;
    /** OpenAPI documents of this user (demo: a temporary sample catalog). Local files, never the Mirage database. */
    public synchronized com.brsvs.miragemanager.openapi.SpecCatalog catalog() {
        if (catalog == null) catalog = com.brsvs.miragemanager.openapi.SpecCatalog.userDefault();
        return catalog;
    }
    public synchronized void useCatalog(com.brsvs.miragemanager.openapi.SpecCatalog value) { catalog = value; }
    public com.brsvs.miragemanager.openapi.ApiIndex apiIndex(List<RuleDefinition> rules) {
        try { return com.brsvs.miragemanager.openapi.ApiIndex.load(catalog(), rules); }
        catch (RuntimeException e) { return com.brsvs.miragemanager.openapi.ApiIndex.EMPTY; } // the catalog is optional for suggestions
    }
    public DataSource dataSource() { return dataSource; }
    public List<RuleDefinition> list() { return management.list(); }
    public Optional<RuleDefinition> find(long id) { return management.find(id); }
    public void validate(RuleDefinition definition) { management.validate(definition); }
    public JsonNode preview(RuleDefinition definition, JsonNode input) { return management.preview(definition, input); }
    public RuleDefinition create(RuleDefinition definition) { return management.create(definition); }
    public RuleDefinition update(RuleDefinition definition, long expectedRevision) { return management.update(definition, expectedRevision); }
    public long setEnabled(long id, long expectedRevision, boolean enabled) { return management.setEnabled(id, expectedRevision, enabled); }
    public void delete(long id, long expectedRevision) { management.delete(id, expectedRevision); }
    public LogRepository logs() { return logs; }

    /** Rules plus the last 30 days of called operations, for autocomplete. */
    public KnownTargets knownTargets(List<RuleDefinition> rules) {
        List<LogRepository.OperationStat> stats;
        try { stats = logs.operationStats(30, 2000); }
        catch (RuntimeException e) { stats = List.of(); } // logs are optional for suggestions
        return KnownTargets.build(rules, stats, apiIndex(rules).rows());
    }

    @Override public void close() {
        try { if (closer != null) closer.close(); } catch (Exception ignored) { }
    }
}
