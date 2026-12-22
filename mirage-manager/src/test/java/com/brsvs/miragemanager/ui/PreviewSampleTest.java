package com.brsvs.miragemanager.ui;

import static org.junit.jupiter.api.Assertions.*;

import com.brsvs.mirage.core.Invocation.TargetType;
import com.brsvs.miragemanager.DemoDatabase;
import com.brsvs.miragemanager.RuleDraft;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

class PreviewSampleTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test void httpSampleCarriesPathAndTemplateVariables() throws Exception {
        RuleDraft d = new RuleDraft();
        d.code = "P"; d.name = "p"; d.targetType = TargetType.HTTP_IN; d.targetName = "orders"; d.httpMethod = "GET";
        d.pathPattern = "/orders/{id}/lines/{line:\\d+}";
        d.contents.put("RESPONSE", "{\"id\":{\"$request\":\"$.pathParams.id\"},\"path\":{\"$request\":\"$.path\"}}");
        var definition = d.toDefinition(mapper);
        JsonNode sample = mapper.readTree(PreviewDialog.sample(definition, mapper));
        assertEquals("/orders/1/lines/1", sample.get("path").asText());
        assertEquals(mapper.readTree("{\"id\":\"1\",\"line\":\"1\"}"), sample.get("pathParams"));
        JsonNode out = DemoDatabase.open(mapper).preview(definition, sample);
        assertEquals("1", out.get("id").asText());
    }
}
