package com.brsvs.miragemanager.openapi;

import static org.junit.jupiter.api.Assertions.*;

import com.brsvs.mirage.core.Invocation.TargetType;
import com.brsvs.mirage.core.RuleDefinition;
import com.brsvs.miragemanager.DemoDatabase;
import com.brsvs.miragemanager.ManagerBackend;
import com.brsvs.miragemanager.RuleDraft;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OpenApiTest {
    private final ObjectMapper mapper = new ObjectMapper();
    @TempDir Path dir;

    static String resource(String name) throws Exception {
        try (var in = OpenApiTest.class.getResourceAsStream("/mirage/openapi/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
    private ApiSpec.Op op(ApiSpec spec, String operationId) {
        return spec.operations().stream().filter(o -> operationId.equals(o.operationId())).findFirst().orElseThrow();
    }

    @Test void parsesOpenApi3YamlWithRefsExamplesAndUnsupportedMedia() throws Exception {
        ApiSpec spec = ApiSpec.parse(resource("payment-service.yaml"));
        assertEquals("Payment Service", spec.title());
        assertEquals("", spec.serverBasePath());
        assertEquals(5, spec.operations().size());

        ApiSpec.Op get = op(spec, "getPayment");
        assertEquals("200", get.defaultResponse().code());
        JsonNode body = get.defaultResponse().body();
        assertEquals("$.pathParams.paymentId", body.at("/paymentId/$request").asText(), "path variable copied into the response");
        assertEquals("timestamp", body.at("/createdAt/$generate").asText());
        assertEquals("APPROVED", body.get("status").asText());

        ApiSpec.Op create = op(spec, "createPayment");
        assertEquals(201, create.defaultResponse().status());
        assertEquals("$.body.customerId", create.defaultResponse().body().at("/customerId/$request").asText(), "request field echoed");
        assertEquals("123", create.requestSample().get("customerId").asText());
        assertEquals("uuid", create.defaultResponse().headers().at("/X-Request-Id/$generate").asText());
        assertTrue(create.responses().stream().anyMatch(r -> r.code().equals("422") && r.json()), "problem+json counts as JSON");

        assertTrue(op(spec, "paymentSummary").defaultResponse().fromExample());
        assertEquals(42, op(spec, "paymentSummary").defaultResponse().body().get("count").asInt());

        assertFalse(op(spec, "uploadReceipt").supported());
        assertTrue(op(spec, "uploadReceipt").unsupportedReason().contains("multipart/form-data"));
        assertFalse(op(spec, "paymentPdf").supported());
    }

    @Test void parsesSwagger2Json() throws Exception {
        ApiSpec spec = ApiSpec.parse(resource("order-api.json"));
        assertEquals("Order API", spec.title());
        assertEquals(3, spec.operations().size());
        ApiSpec.Op get = op(spec, "getOrder");
        assertEquals("$.pathParams.orderId", get.defaultResponse().body().at("/orderId/$request").asText());
        assertEquals("SKU-1", get.defaultResponse().body().at("/lines/0/sku").asText());
        ApiSpec.Op cancel = op(spec, "cancelOrder");
        assertTrue(cancel.supported());
        assertNull(cancel.defaultResponse().media(), "204 has no body");
    }

    @Test void rejectsTextThatIsNotOpenApi() {
        assertThrows(IllegalArgumentException.class, () -> ApiSpec.parse("{\"hello\":\"world\"}"));
    }

    @Test void catalogKeepsSeveralDocumentsAcrossRestarts() throws Exception {
        SpecCatalog catalog = new SpecCatalog(dir);
        var a = catalog.add("Ödeme", "C:/specs/payment.yaml", resource("payment-service.yaml"), TargetType.FEIGN, "payment-service", "api/");
        var b = catalog.add("Sipariş", "https://orders.example.com/v3/api-docs", resource("order-api.json"), TargetType.HTTP_IN, "order-api", "");
        assertEquals("/api", a.basePath());
        assertTrue(b.remote());

        SpecCatalog reopened = new SpecCatalog(dir);
        assertEquals(List.of("Ödeme", "Sipariş"), reopened.entries().stream().map(SpecCatalog.Entry::name).toList());
        assertTrue(reopened.text(a.id()).contains("Payment Service"));
        reopened.update(reopened.find(a.id()).orElseThrow().with("Ödeme v1", TargetType.FEIGN, "payment-service", ""));
        reopened.remove(b.id());
        SpecCatalog again = new SpecCatalog(dir);
        assertEquals(1, again.entries().size());
        assertEquals("Ödeme v1", again.entries().get(0).name());
        assertEquals("", again.entries().get(0).basePath());
        assertFalse(Files.exists(dir.resolve("specs").resolve(b.id() + ".txt")));
    }

    @Test void indexFlagsExistingRulesConflictsAndUnsupportedCalls() throws Exception {
        ManagerBackend backend = DemoDatabase.open(mapper);
        List<RuleDefinition> rules = backend.list();
        SpecCatalog catalog = new SpecCatalog(dir);
        catalog.add("Ödeme v1", "a.yaml", resource("payment-service.yaml"), TargetType.FEIGN, "payment-service", "");
        catalog.add("Ödeme v2", "b.yaml", resource("payment-service.yaml"), TargetType.FEIGN, "payment-service", "");
        catalog.add("Sipariş", "c.json", resource("order-api.json"), TargetType.HTTP_IN, "order-api", "");
        catalog.add("Bozuk", "d.json", "{\"hello\":1}", TargetType.FEIGN, "x", "");

        ApiIndex index = ApiIndex.load(catalog, rules);
        assertEquals(4, index.loaded().size());
        assertNotNull(index.loaded().get(3).error(), "a broken document does not hide the others");
        assertEquals(5 + 5 + 3, index.rows().size());

        ApiIndex.Row create = index.rows().stream().filter(r -> "createPayment".equals(r.op().operationId())).findFirst().orElseThrow();
        assertEquals("Kural var", create.state(), "PAYMENT_DATASET already serves POST /payments");
        ApiIndex.Row get = index.rows().stream().filter(r -> "getPayment".equals(r.op().operationId())).findFirst().orElseThrow();
        assertEquals("Çakışma", get.state());
        assertEquals("Ödeme v2", get.alsoIn().get(0).name());
        ApiIndex.Row order = index.rows().stream().filter(r -> "getOrder".equals(r.op().operationId())).findFirst().orElseThrow();
        assertEquals("Kapsanıyor", order.state(), "ORDER_SLOW GET /orders/** also matches");
        assertEquals("JSON değil", index.rows().stream().filter(r -> "uploadReceipt".equals(r.op().operationId())).findFirst().orElseThrow().state());
    }

    @Test void draftsValidateAndPreviewWithPathVariables() throws Exception {
        ManagerBackend backend = DemoDatabase.open(mapper);
        SpecCatalog catalog = new SpecCatalog(dir);
        catalog.add("Ödeme", "a.yaml", resource("payment-service.yaml"), TargetType.FEIGN, "payment-service", "/api");
        ApiIndex index = ApiIndex.load(catalog, backend.list());

        for (ApiIndex.Row row : index.rows()) {
            if (!row.op().supported()) continue;
            for (ApiSpec.Resp r : row.op().responses()) {
                if (!r.supported()) continue;
                RuleDraft d = ApiIndex.draft(row, r, mapper);
                var def = d.toDefinition(mapper);
                assertDoesNotThrow(() -> backend.validate(def), row.op().operationId() + " " + r.code());
            }
        }
        ApiIndex.Row get = index.rows().stream().filter(r -> "getPayment".equals(r.op().operationId())).findFirst().orElseThrow();
        RuleDraft d = ApiIndex.draft(get, get.op().defaultResponse(), mapper);
        assertEquals("/api/payments/{paymentId}", d.pathPattern);
        assertEquals("GET", d.httpMethod);
        assertFalse(d.enabled);
        assertEquals("ODEME_GETPAYMENT", d.code);
        JsonNode out = backend.preview(d.toDefinition(mapper), mapper.readTree(ApiIndex.previewInput(get, mapper)));
        assertEquals("1", out.get("paymentId").asText());

        RuleDraft notFound = ApiIndex.draft(get, get.op().responses().stream().filter(r -> r.code().equals("404")).findFirst().orElseThrow(), mapper);
        assertEquals("404", notFound.httpStatus);
        assertEquals("ODEME_GETPAYMENT_404", notFound.code);
    }

    @Test void catalogOperationsBecomeSuggestionsForTargetsWithoutRules() throws Exception {
        SpecCatalog catalog = new SpecCatalog(dir);
        catalog.add("Sipariş", "c.json", resource("order-api.json"), TargetType.FEIGN, "order-client", "/v2");
        catalog.add("Ödeme", "a.yaml", resource("payment-service.yaml"), TargetType.FEIGN, "payment-service", "");
        ApiIndex index = ApiIndex.load(catalog, List.of());
        var known = com.brsvs.miragemanager.KnownTargets.build(List.of(), List.of(), index.rows());
        assertTrue(known.targets(TargetType.FEIGN).stream().anyMatch(t -> t.name().equals("order-client") && t.apiCount() == 3));
        var paths = known.operations(TargetType.FEIGN, "order-client").stream().map(o -> o.method() + " " + o.path()).toList();
        assertTrue(paths.contains("GET /v2/orders/{orderId}"), paths.toString());
        assertTrue(known.operations(TargetType.FEIGN, "payment-service").stream().noneMatch(o -> o.path().endsWith("/pdf")), "unsupported calls are not suggested");
        assertEquals("api", known.operations(TargetType.FEIGN, "order-client").get(0).source());
    }

    @Test void literalPathsGetSmallerPriorityThanTemplates() {
        assertTrue(ApiIndex.priority("/payments/summary") < ApiIndex.priority("/payments/{id}"));
        assertTrue(ApiIndex.priority("/payments/{id}") < ApiIndex.priority("/payments/{id}/lines/{line}"));
    }
}
