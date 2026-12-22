package com.brsvs.miragemanager;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.Rule;
import com.brsvs.mirage.core.RuleDefinition;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class SuggestionsTest {
    final ObjectMapper mapper = new ObjectMapper();
    ManagerBackend backend;

    @BeforeEach void open() { backend = DemoDatabase.open(mapper); }
    @AfterEach void close() { backend.close(); }

    @Test void knownTargetsMergeRulesAndLogs() {
        KnownTargets known = backend.knownTargets(backend.list());
        List<String> beans = known.targets(Invocation.TargetType.BEAN).stream().map(KnownTargets.Target::name).toList();
        // accountService has no rule: discovered only through its NO_MATCH call log.
        assertEquals(List.of("customerService", "accountService"), beans);

        var methods = known.operations(Invocation.TargetType.BEAN, "customerService");
        var find = methods.stream().filter(o -> "findCustomer".equals(o.method())).findFirst().orElseThrow();
        assertEquals("[\"java.lang.String\"]", find.signature().toString(), "signature comes from the rule");
        assertEquals(1, find.callCount(), "logged call folded into the rule entry");
        assertEquals("findCustomer(String)", find.label());
        var list = methods.stream().filter(o -> "listOrders".equals(o.method())).findFirst().orElseThrow();
        assertNull(list.signature());
        assertEquals(3, list.callCount());

        var feign = known.operations(Invocation.TargetType.FEIGN, "payment-service");
        assertTrue(feign.stream().anyMatch(o -> "GET".equals(o.method()) && "/payments/42".equals(o.path())));
        assertTrue(feign.stream().anyMatch(o -> "POST".equals(o.method()) && "/payments".equals(o.path()) && o.ruleCount() == 1));
    }

    @Test void everyTemplateValidatesOnceTargetIsFilled() {
        for (RuleTemplates.Template t : RuleTemplates.all()) {
            RuleDraft d = t.draft().get();
            assertFalse(d.enabled, t.title() + " must start disabled");
            d.targetName = "svc";
            if (d.targetType == Invocation.TargetType.BEAN) d.methodName = "find";
            RuleDefinition definition = d.toDefinition(mapper);
            assertDoesNotThrow(() -> backend.validate(definition), t.title());
        }
    }

    @Test void draftFromBeanLogUsesLoggedSignatureAndResponse() {
        var entry = new LogRepository.Entry(1, Instant.now(), "t", "i", "BEAN", "customerService", "findCustomer", 7L, 1L,
            "MOCK_RETURN", 1, null, null);
        RuleDraft d = RuleTemplates.fromInvocation(entry, "{\"arguments\":[\"1\"],\"parameterTypes\":[\"java.lang.String\"]}",
            "{\"id\":\"1\",\"name\":\"Ayşe\"}", mapper);
        assertEquals(Invocation.TargetType.BEAN, d.targetType);
        assertEquals("findCustomer", d.methodName);
        assertEquals("CUSTOMERSERVICE_FINDCUSTOMER", d.code);
        assertTrue(d.contents.get("TARGET_SIGNATURE").contains("java.lang.String"));
        assertTrue(d.contents.get("RESPONSE").contains("Ayşe"));
        assertFalse(d.enabled);
        assertDoesNotThrow(() -> backend.validate(d.toDefinition(mapper)));
        assertTrue(RuleTemplates.previewInput("{\"arguments\":[\"1\"]}", mapper).contains("arguments"));
    }

    @Test void draftFromHttpLogWithoutBodies() {
        var entry = new LogRepository.Entry(2, Instant.now(), null, null, "FEIGN", "ödeme-servisi", "GET /payments/42", null, null,
            "NO_MATCH", 1, null, null);
        RuleDraft d = RuleTemplates.fromInvocation(entry, null, null, mapper);
        assertEquals("GET", d.httpMethod);
        assertEquals("/payments/42", d.pathPattern);
        assertEquals("ODEME_SERVISI_GET_PAYMENTS_42", d.code);
        assertEquals("{}", d.contents.get("RESPONSE"));
        RuleDefinition saved = backend.create(d.toDefinition(mapper));
        assertEquals(Rule.Action.RETURN, saved.rule().action());
        assertNull(RuleTemplates.previewInput(null, mapper));
    }
}
