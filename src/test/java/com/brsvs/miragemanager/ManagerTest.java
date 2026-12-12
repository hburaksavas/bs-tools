package com.brsvs.miragemanager;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.Rule;
import com.brsvs.mirage.core.RuleDefinition;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.OptimisticLockingFailureException;
import java.util.List;
import java.util.Map;
import java.util.prefs.Preferences;
import static org.junit.jupiter.api.Assertions.*;

/** H2 Oracle mode via demo database: exercises Mirage's management API as the UI calls it. */
class ManagerTest {
    final ObjectMapper mapper = new ObjectMapper();
    ManagerBackend backend;

    @BeforeEach void open() { backend = DemoDatabase.open(mapper); }
    @AfterEach void close() { backend.close(); }

    @Test void demoDatabaseHasExampleRulesAndLogs() {
        List<RuleDefinition> rules = backend.list();
        assertEquals(3, rules.size());
        assertTrue(rules.stream().anyMatch(r -> r.rule().code().equals("PAYMENT_DATASET")));
        var logs = backend.logs().recent(new LogRepository.Filter(null, null, null, 50));
        assertEquals(8, logs.size());
        var payment = backend.logs().recent(new LogRepository.Filter(null, "MOCK_RETURN", "payment", 50));
        assertEquals(1, payment.size());
        Map<String, String> contents = backend.logs().contents(payment.get(0).id());
        assertTrue(contents.get("REQUEST").contains("customerId"));
        assertTrue(contents.containsKey("RESPONSE"));
    }

    @Test void draftRoundTripCreateUpdateToggleDelete() {
        RuleDraft draft = new RuleDraft();
        draft.name = "Test"; draft.code = "UI_TEST"; draft.targetType = Invocation.TargetType.HTTP_IN; draft.targetName = "api";
        draft.httpMethod = "post"; draft.pathPattern = "/x/**"; draft.priority = "5";
        draft.contents.put("RESPONSE", "{\"ok\": {\"$request\": \"$.body.v\", \"default\": 1}}");
        RuleDefinition created = backend.create(draft.toDefinition(mapper));
        assertEquals(1, created.rule().revision());
        assertEquals("POST", created.rule().httpMethod());

        RuleDraft loaded = RuleDraft.from(backend.find(created.rule().id()).orElseThrow(), mapper);
        assertEquals("", loaded.methodName);
        assertTrue(loaded.contents.get("MATCH").isBlank());
        loaded.contents.put("MATCH", "{\"path\":\"$.body.v\",\"operator\":\"EXISTS\"}");
        RuleDefinition updated = backend.update(loaded.toDefinition(mapper), loaded.revision);
        assertEquals(2, updated.rule().revision());

        JsonNode preview = backend.preview(updated, mapper.createObjectNode().set("body", mapper.createObjectNode().put("v", 7)));
        assertEquals(7, preview.get("ok").asInt());

        long rev = backend.setEnabled(updated.rule().id(), 2, true);
        assertEquals(3, rev);
        // A stale editor (still on revision 2) must not overwrite.
        assertThrows(OptimisticLockingFailureException.class, () -> backend.update(loaded.toDefinition(mapper), 2));
        backend.delete(updated.rule().id(), rev);
        assertTrue(backend.find(updated.rule().id()).isEmpty());
    }

    @Test void draftErrorsNameTheirField() {
        RuleDraft draft = new RuleDraft();
        draft.contents.put("DATASET", "{\"a\": [1,}");
        var error = assertThrows(RuleDraft.DraftException.class, () -> draft.toDefinition(mapper));
        assertEquals("DATASET", error.field());
        draft.contents.put("DATASET", "");
        draft.priority = "high";
        assertEquals("priority", assertThrows(RuleDraft.DraftException.class, () -> draft.toDefinition(mapper)).field());
        draft.priority = "1";
        draft.contents.put("RESPONSE", "{} {}");
        assertEquals("RESPONSE", assertThrows(RuleDraft.DraftException.class, () -> draft.toDefinition(mapper)).field());
    }

    @Test void mirageValidationRejectsBeanRuleWithoutSignature() {
        RuleDefinition bean = new RuleDefinition("Bean", true, new Rule(0, 0, "BEAN_X", Invocation.TargetType.BEAN, "svc", "find",
            null, null, 1, Rule.Action.RETURN, 200, 0, false, Map.of()));
        assertThrows(IllegalArgumentException.class, () -> backend.validate(bean));
    }

    @Test void duplicateIsDisabledNewRule() {
        RuleDraft source = RuleDraft.from(backend.list().get(0), mapper);
        RuleDraft copy = source.duplicate();
        assertEquals(0, copy.id); assertFalse(copy.enabled); assertEquals(source.code + "_COPY", copy.code);
        assertEquals(source.contents, copy.contents);
        RuleDefinition saved = backend.create(copy.toDefinition(mapper));
        assertEquals(4, backend.list().size());
        assertFalse(saved.enabled());
    }

    @Test void profilesPersistWithoutPassword() throws Exception {
        Preferences root = Preferences.userRoot().node("com/brsvs/mirage-manager/test-" + System.nanoTime());
        try {
            ConnectionProfile.save(root, new ConnectionProfile("dev/1", "jdbc:oracle:thin:@//h:1521/S", "MOCK", "APP"));
            List<ConnectionProfile> all = ConnectionProfile.loadAll(root);
            assertEquals(1, all.size());
            assertEquals("dev/1", all.get(0).name());
            assertEquals("APP", all.get(0).schema());
            for (String child : root.childrenNames()) assertNull(root.node(child).get("password", null));
            ConnectionProfile.remove(root, "dev/1");
            assertTrue(ConnectionProfile.loadAll(root).isEmpty());
        } finally { root.removeNode(); }
    }
}
