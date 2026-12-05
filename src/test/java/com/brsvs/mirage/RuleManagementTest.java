package com.brsvs.mirage;

import com.brsvs.mirage.core.*;
import com.brsvs.mirage.management.RuleManagementService;
import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.oracle.*;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.brsvs.mirage.config.MirageConfiguration;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.*;
import org.springframework.dao.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.core.io.ByteArrayResource;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Clock;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** H2 Oracle mode tests real JDBC/transaction behavior, not actual Oracle compatibility. */
class RuleManagementTest {
    final ObjectMapper mapper = new ObjectMapper();
    JdbcTemplate jdbc; RuleManagementService service; OracleRuleRepository repository;
    @BeforeEach void setup() throws Exception {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", "");
        String ddl = Files.readString(Path.of("database/oracle/001_create_schema.sql"))
            .replace("WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK", "");
        try (var connection = source.getConnection()) { ScriptUtils.executeSqlScript(connection, new ByteArrayResource(ddl.getBytes(StandardCharsets.UTF_8))); }
        jdbc = new JdbcTemplate(source); repository = new OracleRuleRepository(jdbc, mapper);
        var conditions = new Conditions(mapper); var generator = new JsonResponseGenerator(conditions, Clock.systemUTC());
        service = new RuleManagementService(jdbc, new DataSourceTransactionManager(source), repository, new RuleValidator(conditions, generator), generator);
    }
    RuleDefinition definition(long id, String body, boolean enabled) throws Exception {
        Rule rule = new Rule(id, 0, "TEST", Invocation.TargetType.FEIGN, "payments", null, "POST", "/payments", 1,
            Rule.Action.RETURN, 200, 0, true, Map.of("RESPONSE", mapper.readTree(body)));
        return new RuleDefinition("Payment rule", enabled, rule);
    }
    @Test void createUpdateToggleDeleteRoundTrip() throws Exception {
        RuleDefinition created = service.create(definition(0, "{\"value\":1}", false));
        assertEquals(1, created.rule().revision()); assertTrue(repository.load().isEmpty());
        assertEquals("Payment rule", service.find(created.rule().id()).orElseThrow().name());
        long revision = service.setEnabled(created.rule().id(), 1, true);
        assertEquals(2, revision); assertEquals(1, repository.load().size());
        RuleDefinition updated = service.update(definition(created.rule().id(), "{\"value\":2}", true), revision);
        assertEquals(3, updated.rule().revision());
        assertEquals(2, service.find(created.rule().id()).orElseThrow().rule().content("RESPONSE").get("value").asInt());
        assertEquals(1, service.list().size());
        service.delete(created.rule().id(), 3);
        assertTrue(service.find(created.rule().id()).isEmpty());
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM MOCK_DATA_BLOCK", Integer.class));
    }
    @Test void staleEditsCannotOverwriteOrDelete() throws Exception {
        var created = service.create(definition(0, "{}", true));
        service.setEnabled(created.rule().id(), 1, false);
        assertThrows(OptimisticLockingFailureException.class, () -> service.update(definition(created.rule().id(), "{\"bad\":true}", true), 1));
        assertThrows(OptimisticLockingFailureException.class, () -> service.delete(created.rule().id(), 1));
        assertEquals(2, service.find(created.rule().id()).orElseThrow().rule().revision());
    }
    @Test void longUnicodeContentIsSplitHashedAndReassembled() throws Exception {
        String text = mapper.writeValueAsString(Map.of("value", "ş😀汉".repeat(2000)));
        var created = service.create(definition(0, text, true));
        assertEquals(mapper.readTree(text), service.find(created.rule().id()).orElseThrow().rule().content("RESPONSE"));
        assertTrue(jdbc.queryForObject("SELECT BLOCK_COUNT FROM MOCK_CONTENT", Integer.class) > 1);
        assertEquals(64, jdbc.queryForObject("SELECT CONTENT_HASH FROM MOCK_CONTENT", String.class).length());
    }
    @Test void childWriteFailureRollsBackParentAndContents() throws Exception {
        jdbc.execute("ALTER TABLE MOCK_DATA_BLOCK ADD CONSTRAINT CK_TEST_FAIL CHECK (BLOCK_NO < 2)");
        RuleDefinition definition = definition(0, mapper.writeValueAsString(Map.of("value", "x".repeat(5000))), true);
        assertThrows(DataAccessException.class, () -> service.create(definition));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM MOCK_RULE", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM MOCK_CONTENT", Integer.class));
    }
    @Test void invalidTemplateNeverReachesDatabase() throws Exception {
        var invalid = definition(0, "{\"$generate\":\"bogus\"}", true);
        assertThrows(IllegalArgumentException.class, () -> service.create(invalid));
        assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM MOCK_RULE", Integer.class));
    }
    @Test void duplicateCodeRollsBackAndPreservesFirstRule() throws Exception {
        service.create(definition(0, "{}", true));
        assertThrows(DataIntegrityViolationException.class, () -> service.create(definition(0, "{}", true)));
        assertEquals(1, service.list().size());
    }
    @Test void datasetsPersistAndPreviewUsesThem() throws Exception {
        Rule base = definition(0, "{}", true).rule();
        Rule rule = new Rule(0, 0, base.code(), base.targetType(), base.targetName(), null, "POST", "/payments", 1,
            Rule.Action.RETURN, 200, 0, false, Map.of(
                "DATASET", mapper.readTree("{\"customers\":[{\"id\":123,\"name\":\"Test\"}]}"),
                "RESPONSE", mapper.readTree("{\"$dataset\":\"customers\",\"key\":\"id\",\"value\":{\"$request\":\"$.id\"}}")));
        RuleDefinition created = service.create(new RuleDefinition("Dataset rule", true, rule));
        RuleDefinition loaded = service.find(created.rule().id()).orElseThrow();
        assertEquals("Test", service.preview(loaded, mapper.createObjectNode().put("id", 123)).get("name").asText());
    }
    @Test void shippedExampleCanBeImportedSavedAndPreviewed() throws Exception {
        RuleDefinition example = mapper.readValue(Files.readString(Path.of("examples/rules/payment-dataset.json")), RuleDefinition.class);
        var saved = service.create(example);
        JsonNode input = mapper.readTree("{\"body\":{\"customerId\":\"123\",\"items\":[{\"productId\":\"P1\",\"quantity\":2}]}}");
        JsonNode response = service.preview(service.find(saved.rule().id()).orElseThrow(), input);
        assertEquals("Test Customer", response.get("customer").get("name").asText());
        assertEquals("P1", response.get("items").get(0).get("productId").asText());
    }
    @Test void updateChildFailureRestoresPreviousRevisionAndResponse() throws Exception {
        var saved = service.create(definition(0, "{\"value\":1}", true));
        jdbc.execute("ALTER TABLE MOCK_DATA_BLOCK ADD CONSTRAINT CK_TEST_UPDATE CHECK (BLOCK_NO < 2)");
        var edited = definition(saved.rule().id(), mapper.writeValueAsString(Map.of("value", "x".repeat(5000))), true);
        assertThrows(DataAccessException.class, () -> service.update(edited, 1));
        var actual = service.find(saved.rule().id()).orElseThrow();
        assertEquals(1, actual.rule().revision()); assertEquals(1, actual.rule().content("RESPONSE").get("value").asInt());
    }
    @Test void importedConfigurationStartsWithoutCustomGeneratorsAndExposesManagementApi() {
        try (var context = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
            context.getEnvironment().getPropertySources().addFirst(new org.springframework.core.env.MapPropertySource("test", Map.of("mirage.journal-enabled", false)));
            context.registerBean(javax.sql.DataSource.class, jdbc::getDataSource);
            context.registerBean(ObjectMapper.class, () -> mapper);
            context.register(MirageConfiguration.class); context.refresh();
            assertNotNull(context.getBean(RuleManagementService.class));
            assertTrue(context.getBean(RuleCache.class).snapshot().isEmpty());
        }
    }
}
