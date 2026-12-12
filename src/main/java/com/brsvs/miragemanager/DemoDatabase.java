package com.brsvs.miragemanager;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.Rule;
import com.brsvs.mirage.core.RuleDefinition;
import com.brsvs.mirage.oracle.DataBlocks;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** In-memory H2 (Oracle mode) with Mirage's schema script and example rules; nothing is written to Oracle. */
public final class DemoDatabase {
    private DemoDatabase() { }

    public static ManagerBackend open(ObjectMapper mapper) {
        String url = "jdbc:h2:mem:mirage-demo-" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1";
        DriverManagerDataSource source = new DriverManagerDataSource(url, "sa", "");
        String ddl = resource("/mirage/sql/001_create_schema.sql").replace("WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK", "");
        try (Connection connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ByteArrayResource(ddl.getBytes(StandardCharsets.UTF_8)));
        } catch (java.sql.SQLException e) { throw new IllegalStateException("Demo şeması oluşturulamadı", e); }
        JdbcTemplate jdbc = new JdbcTemplate(source);
        AutoCloseable shutdown = () -> jdbc.execute("SHUTDOWN");
        ManagerBackend backend = new ManagerBackend(source, shutdown, "Demo (H2 bellek içi, Oracle modu)", mapper);
        seed(backend, jdbc, mapper);
        backend.useCatalog(demoCatalog());
        return backend;
    }

    /** Two sample OpenAPI documents (OpenAPI 3 YAML for a Feign client, Swagger 2 JSON for incoming HTTP) in a temp folder. */
    public static com.brsvs.miragemanager.openapi.SpecCatalog demoCatalog() {
        try {
            var catalog = new com.brsvs.miragemanager.openapi.SpecCatalog(java.nio.file.Files.createTempDirectory("mirage-demo-openapi"));
            catalog.add("Payment Service", "demo: payment-service.yaml", resource("/mirage/openapi/payment-service.yaml"),
                com.brsvs.mirage.core.Invocation.TargetType.FEIGN, "payment-service", "");
            catalog.add("Order API", "demo: order-api.json", resource("/mirage/openapi/order-api.json"),
                com.brsvs.mirage.core.Invocation.TargetType.HTTP_IN, "order-api", "");
            return catalog;
        } catch (java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    private static void seed(ManagerBackend backend, JdbcTemplate jdbc, ObjectMapper mapper) {
        try {
            RuleDefinition payment = backend.create(mapper.readValue(resource("/mirage/examples/payment-dataset.json"), RuleDefinition.class));
            RuleDefinition customer = backend.create(new RuleDefinition("Müşteri bulunamadı", true, new Rule(0, 0, "CUSTOMER_NOT_FOUND",
                Invocation.TargetType.BEAN, "customerService", "findCustomer", null, null, 20, Rule.Action.THROW, 200, 0, false, Map.of(
                    "TARGET_SIGNATURE", mapper.readTree("[\"java.lang.String\"]"),
                    "MATCH", mapper.readTree("{\"path\":\"$.arguments[0]\",\"operator\":\"EQ\",\"value\":\"404\"}"),
                    "EXCEPTION", mapper.readTree("{\"code\":\"CUSTOMER_NOT_FOUND\",\"message\":\"Müşteri yok\"}")))));
            backend.create(new RuleDefinition("Sipariş API gecikmesi", false, new Rule(0, 0, "ORDER_SLOW",
                Invocation.TargetType.HTTP_IN, "order-api", null, "GET", "/orders/**", 50, Rule.Action.RETURN, 200, 1500, true, Map.of(
                    "HEADERS", mapper.readTree("{\"X-Mock\":\"mirage\"}"),
                    "RESPONSE", mapper.readTree("{\"orders\":{\"$repeat\":3,\"template\":{\"no\":{\"$request\":\"$.index\"},\"id\":{\"$generate\":\"uuid\"}}}}")))));
            log(jdbc, "FEIGN", "payment-service", "POST /payments", payment.rule().id(), "MOCK_RETURN", 200, null,
                "{\"body\":{\"customerId\":\"123\",\"items\":[{\"productId\":\"P1\",\"quantity\":2}]}}",
                "{\"paymentId\":\"4b7c...\",\"status\":\"APPROVED\"}");
            log(jdbc, "BEAN", "customerService", "findCustomer", customer.rule().id(), "MOCK_THROW", null, "CUSTOMER_NOT_FOUND: Müşteri yok",
                "{\"arguments\":[\"404\"],\"parameterTypes\":[\"java.lang.String\"]}", null);
            log(jdbc, "HTTP_IN", "order-api", "GET /orders/7", null, "NO_MATCH", null, null, null, null);
            // Calls of proxied bean methods without a rule are logged too: they show what else can be mocked.
            for (int i = 0; i < 3; i++) log(jdbc, "BEAN", "customerService", "listOrders", null, "NO_MATCH", null, null, null, null);
            log(jdbc, "BEAN", "accountService", "balance", null, "NO_MATCH", null, null, null, null);
            log(jdbc, "FEIGN", "payment-service", "GET /payments/42", null, "NO_MATCH", null, null, null, null);
        } catch (IOException e) { throw new IllegalStateException("Demo kuralları okunamadı", e); }
    }

    private static void log(JdbcTemplate jdbc, String type, String target, String operation, Long ruleId, String outcome,
                            Integer status, String error, String request, String response) {
        long id = jdbc.queryForObject("SELECT SEQ_MOCK_INVOCATION_LOG.NEXTVAL FROM DUAL", Long.class);
        jdbc.update("""
            INSERT INTO MOCK_INVOCATION_LOG (ID, TRACE_ID, INSTANCE_ID, TARGET_TYPE, TARGET_NAME, OPERATION, RULE_ID, RULE_REVISION,
              OUTCOME, DURATION_MS, HTTP_STATUS, ERROR_MESSAGE) VALUES (?, ?, 'demo-1', ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """, id, UUID.randomUUID().toString().substring(0, 8), type, target, operation, ruleId, ruleId == null ? null : 1L,
            outcome, 3, status, error);
        for (var content : new String[][] {{"REQUEST", request}, {"RESPONSE", response}}) {
            if (content[1] == null) continue;
            List<String> blocks = DataBlocks.split(content[1]);
            long contentId = jdbc.queryForObject("SELECT SEQ_MOCK_LOG_CONTENT.NEXTVAL FROM DUAL", Long.class);
            jdbc.update("INSERT INTO MOCK_LOG_CONTENT (ID, LOG_ID, CONTENT_TYPE, BLOCK_COUNT) VALUES (?, ?, ?, ?)", contentId, id, content[0], blocks.size());
            for (int i = 0; i < blocks.size(); i++)
                jdbc.update("INSERT INTO MOCK_LOG_DATA_BLOCK (CONTENT_ID, BLOCK_NO, BLOCK_DATA) VALUES (?, ?, ?)", contentId, i + 1, blocks.get(i));
        }
    }

    static String resource(String path) {
        try (InputStream in = DemoDatabase.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("Paket kaynağı eksik: " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) { throw new IllegalStateException(e); }
    }
}
