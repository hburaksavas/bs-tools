package com.brsvs.miragemanager;

import static org.junit.jupiter.api.Assertions.*;

import com.brsvs.mirage.core.Invocation.TargetType;
import com.brsvs.mirage.core.Rule.Action;
import com.brsvs.miragemanager.RuleGuide.Use;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class RuleGuideTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test void contentRelevanceFollowsTypeAndAction() {
        assertEquals(Use.REQUIRED, RuleGuide.content("TARGET_SIGNATURE", TargetType.BEAN, Action.RETURN));
        assertEquals(Use.UNUSED, RuleGuide.content("TARGET_SIGNATURE", TargetType.FEIGN, Action.RETURN));
        assertEquals(Use.UNUSED, RuleGuide.content("HEADERS", TargetType.BEAN, Action.RETURN));
        assertEquals(Use.OPTIONAL, RuleGuide.content("HEADERS", TargetType.HTTP_IN, Action.RETURN));
        assertEquals(Use.REQUIRED, RuleGuide.content("EXCEPTION", TargetType.FEIGN, Action.THROW));
        assertEquals(Use.UNUSED, RuleGuide.content("RESPONSE", TargetType.FEIGN, Action.THROW));
        assertEquals(Use.UNUSED, RuleGuide.content("DATASET", TargetType.BEAN, Action.PROCEED));
        assertEquals(Use.OPTIONAL, RuleGuide.content("MATCH", TargetType.BEAN, Action.PROCEED));
        assertEquals(Use.UNUSED, RuleGuide.httpStatus(TargetType.BEAN, Action.RETURN));
        assertEquals(Use.UNUSED, RuleGuide.delay(Action.PROCEED));
    }

    @Test void everyExampleIsValidJsonAndPassesMirageValidation() throws Exception {
        ManagerBackend backend = DemoDatabase.open(mapper);
        for (TargetType t : TargetType.values()) {
            RuleDraft d = new RuleDraft();
            d.code = "EX_" + t; d.name = "örnek"; d.targetType = t; d.targetName = "svc";
            if (t == TargetType.BEAN) d.methodName = "find";
            for (String type : RuleDraft.CONTENT_TYPES)
                if (RuleGuide.content(type, t, Action.RETURN) != Use.UNUSED) d.contents.put(type, RuleGuide.example(type, t));
            String response = d.contents.get("RESPONSE");
            d.contents.put("RESPONSE", response.replaceFirst("\\{", "{\n  \"customer\": {\"\\$dataset\":\"customers\",\"key\":\"id\",\"value\":\"123\"},"));
            assertDoesNotThrow(() -> backend.validate(d.toDefinition(mapper)), t + " examples");
            d.action = Action.THROW; d.contents.put("EXCEPTION", RuleGuide.example("EXCEPTION", t));
            d.contents.put("RESPONSE", ""); d.contents.put("HEADERS", ""); d.contents.put("DATASET", "");
            assertDoesNotThrow(() -> backend.validate(d.toDefinition(mapper)), t + " THROW");
        }
    }

    @Test void summaryAndWarningsDescribeTheRule() {
        RuleDraft d = new RuleDraft();
        d.targetType = TargetType.FEIGN; d.targetName = "payment-service"; d.httpMethod = "POST"; d.pathPattern = "/payments";
        d.httpStatus = "201"; d.delayMs = "1500"; d.contents.put("MATCH", "{\"path\":\"$.body.a\",\"operator\":\"EXISTS\"}");
        d.contents.put("RESPONSE", "{\"ok\":true}");
        assertEquals("payment-service servisine POST /payments Feign çağrısı yapıldığında ve eşleşme koşulu sağlanırsa, "
            + "servise gidilmez, HTTP 201 ve yanıt gövdesi döner (1500 ms bekledikten sonra).", RuleGuide.summary(d));
        assertTrue(RuleGuide.warnings(d).isEmpty());

        d.contents.put("DATASET", "{\"c\":[]}");
        assertTrue(RuleGuide.warnings(d).get(0).contains("$dataset"));
        d.action = Action.THROW; d.contents.put("EXCEPTION", "{\"code\":\"DOWN\",\"message\":\"x\"}");
        assertTrue(RuleGuide.summary(d).endsWith("MockException(DOWN) fırlatılır (1500 ms bekledikten sonra)."));
        assertTrue(RuleGuide.warnings(d).stream().anyMatch(w -> w.startsWith("Yanıt gövdesi doldurulmuş")));
        assertTrue(RuleGuide.warnings(d).stream().anyMatch(w -> w.contains("4xx/5xx")));

        RuleDraft bean = new RuleDraft();
        bean.targetType = TargetType.BEAN; bean.targetName = "customerService"; bean.methodName = "findCustomer";
        bean.contents.put("TARGET_SIGNATURE", "[\"java.lang.String\", \"java.lang.Long\"]"); bean.action = Action.PROCEED;
        assertEquals("customerService.findCustomer(String, Long) çağrıldığında, çağrı gerçek metoda gider ve sonraki kurallar denenmez.",
            RuleGuide.summary(bean));
    }

}
