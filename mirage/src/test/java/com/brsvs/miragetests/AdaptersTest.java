package com.brsvs.miragetests;

import com.brsvs.mirage.bean.MockBeanPostProcessor;
import com.brsvs.mirage.core.*;
import com.brsvs.mirage.feign.*;
import com.brsvs.mirage.inbound.MockHttpFilter;
import com.brsvs.mirage.matching.Conditions;
import com.brsvs.mirage.response.JsonResponseGenerator;
import com.fasterxml.jackson.databind.*;
import feign.*;
import org.junit.jupiter.api.*;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.mock.web.*;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.jupiter.api.Assertions.*;

class AdaptersTest {
    final ObjectMapper mapper = new ObjectMapper();
    final Conditions conditions = new Conditions(mapper);
    final JsonResponseGenerator generator = new JsonResponseGenerator(conditions, Clock.systemUTC());
    RuleCache cache;
    @AfterEach void close() { if (cache != null) cache.close(); }
    MockEngine engine(Invocation.TargetType type, String target, String method, String path, Map<String, JsonNode> content) {
        Rule r = new Rule(1, 1, "TEST", type, target, method, "POST", path, 1, Rule.Action.RETURN, 201, 0, false, content);
        cache = new RuleCache(() -> List.of(r), conditions, generator); cache.refresh();
        return new MockEngine(cache, conditions, generator, InvocationJournal.noop());
    }
    @Test void httpReturnsMockWithoutController() throws Exception {
        MockEngine engine = engine(Invocation.TargetType.HTTP_IN, "api", null, "/payments", Map.of("RESPONSE", mapper.readTree("{\"id\":1}")));
        MockHttpFilter filter = new MockHttpFilter(engine, mapper, "api", 1000);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/payments"); request.setContent("{}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req,res) -> fail("Controller must not run"));
        assertEquals(201, response.getStatus()); assertEquals(1, mapper.readTree(response.getContentAsByteArray()).get("id").asInt());
    }
    @Test void httpUnmatchedBodyRemainsReadable() throws Exception {
        MockEngine engine = engine(Invocation.TargetType.HTTP_IN, "api", null, "/payments", Map.of(
            "MATCH", mapper.readTree("{\"path\":\"$.body.id\",\"value\":2}"), "RESPONSE", mapper.readTree("{}")));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/payments"); request.setContent("{\"id\":1}".getBytes(StandardCharsets.UTF_8));
        AtomicBoolean ran = new AtomicBoolean();
        new MockHttpFilter(engine, mapper, "api", 1000).doFilter(request, new MockHttpServletResponse(), (req,res) -> {
            assertEquals("{\"id\":1}", new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8)); ran.set(true);
        });
        assertTrue(ran.get());
    }
    @Test void unrelatedNonJsonEndpointIsUntouched() throws Exception {
        MockEngine engine = engine(Invocation.TargetType.HTTP_IN, "api", null, "/payments", Map.of());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/upload"); request.setContent("not-json".getBytes(StandardCharsets.UTF_8));
        new MockHttpFilter(engine, mapper, "api", 1000).doFilter(request, new MockHttpServletResponse(), (req,res) -> {
            assertSame(request, req); assertEquals("not-json", new String(req.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
        });
    }
    @Test void httpBodyLimitIsEnforced() throws Exception {
        MockEngine engine = engine(Invocation.TargetType.HTTP_IN, "api", null, "/payments", Map.of());
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/payments"); request.setContent(new byte[11]);
        MockHttpServletResponse response = new MockHttpServletResponse();
        new MockHttpFilter(engine, mapper, "api", 10).doFilter(request, response, (req,res) -> fail());
        assertEquals(413, response.getStatus());
    }
    interface PaymentClient { @RequestLine("POST /payments") String create(); }
    @Test void feignCapabilityUsesNormalDecoderWithoutNetwork() throws Exception {
        MockEngine engine = engine(Invocation.TargetType.FEIGN, "payments", null, "/payments", Map.of("RESPONSE", mapper.readTree("{\"id\":7}")));
        PaymentClient client = Feign.builder().client((r,o) -> { throw new AssertionError("Network must not run"); })
            .addCapability(new MockFeignCapability("payments", engine, mapper)).target(PaymentClient.class, "http://example.invalid");
        assertEquals(7, mapper.readTree(client.create()).get("id").asInt());
    }
    @Test void unmatchedFeignDelegatesOriginalRequest() throws Exception {
        MockEngine engine = engine(Invocation.TargetType.FEIGN, "payments", null, "/payments", Map.of());
        Request request = Request.create(Request.HttpMethod.GET, "http://example.invalid/other", Map.of(), (byte[]) null, StandardCharsets.UTF_8, null);
        AtomicBoolean delegated = new AtomicBoolean();
        Client client = new MockFeignClient((r,o) -> { assertSame(request, r); delegated.set(true); return Response.builder().request(r).status(204).headers(Map.of()).build(); }, "payments", engine, mapper);
        assertEquals(204, client.execute(request, new Request.Options()).status()); assertTrue(delegated.get());
    }
    public record Customer(String id) { }
    public static class CustomerService {
        public List<Customer> findCustomer(String id) { return List.of(new Customer("real:" + id)); }
        public List<Customer> findCustomer(int id) { return List.of(new Customer("real-int:" + id)); }
    }
    @Test void beanReturnsGenericDtoAndSelectsExactOverload() throws Exception {
        MockEngine engine = engine(Invocation.TargetType.BEAN, "customerService", "findCustomer", null, Map.of(
            "TARGET_SIGNATURE", mapper.readTree("[\"java.lang.String\"]"), "RESPONSE", mapper.readTree("[{\"id\":\"mock\"}]")));
        try (GenericApplicationContext context = new GenericApplicationContext()) {
            context.registerBean("mockEngine", MockEngine.class, () -> engine);
            context.registerBean("objectMapper", ObjectMapper.class, () -> mapper);
            context.registerBean("mirageBeanPostProcessor", MockBeanPostProcessor.class, () -> new MockBeanPostProcessor(
                Set.of("customerService"), context.getBeanProvider(MockEngine.class), context.getBeanProvider(ObjectMapper.class)));
            context.registerBean("customerService", CustomerService.class);
            context.refresh();
            CustomerService service = context.getBean(CustomerService.class);
            assertEquals(new Customer("mock"), service.findCustomer("123").get(0));
            assertEquals(new Customer("real-int:123"), service.findCustomer(123).get(0));
        }
    }
}
