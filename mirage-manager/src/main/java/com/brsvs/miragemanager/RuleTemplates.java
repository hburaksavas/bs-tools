package com.brsvs.miragemanager;

import com.brsvs.mirage.core.Invocation;
import com.brsvs.mirage.core.Rule;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** Starting points for new rules: ready-made templates and drafts built from a logged invocation. */
public final class RuleTemplates {
    public record Template(String title, String description, Supplier<RuleDraft> draft) { }
    private RuleTemplates() { }

    public static List<Template> all() {
        return List.of(
            new Template("Sabit JSON yanıt", "200 ile her zaman aynı gövdeyi döner", () -> http("MOCK_STATIC", "Sabit yanıt",
                "{\n  \"status\": \"OK\"\n}")),
            new Template("Dinamik yanıt", "UUID, zaman damgası ve istekten kopyalanan değerler", () -> http("MOCK_DYNAMIC", "Dinamik yanıt", """
                {
                  "id": { "$generate": "uuid" },
                  "createdAt": { "$generate": "timestamp" },
                  "customerId": { "$request": "$.body.customerId", "default": null },
                  "status": { "$choose": ["APPROVED", "REVIEW"] }
                }""")),
            new Template("HTTP hata yanıtı", "500 durum kodu ve hata gövdesi (Feign / HTTP_IN)", () -> {
                RuleDraft d = http("MOCK_HTTP_ERROR", "Sunucu hatası", "{\n  \"error\": \"INTERNAL_ERROR\",\n  \"message\": \"Mirage ile üretilen hata\"\n}");
                d.httpStatus = "500"; return d;
            }),
            new Template("Gecikmeli yanıt", "Yanıttan önce 2 saniye bekler; timeout denemeleri için", () -> {
                RuleDraft d = http("MOCK_SLOW", "Yavaş yanıt", "{\n  \"status\": \"OK\"\n}");
                d.delayMs = "2000"; return d;
            }),
            new Template("Koşullu yanıt", "Yalnızca tutar 1000 ve üzeriyse mock'lar; diğer çağrılar gerçek servise gider", () -> {
                RuleDraft d = http("MOCK_CONDITIONAL", "Büyük tutar incelemesi", "{\n  \"status\": \"REVIEW\"\n}");
                d.contents.put("MATCH", "{\n  \"path\": \"$.body.amount\",\n  \"operator\": \"GTE\",\n  \"value\": 1000\n}");
                return d;
            }),
            new Template("Veri setinden yanıt", "İstekteki ID ile DATASET içinden kayıt seçer", () -> {
                RuleDraft d = http("MOCK_DATASET", "Müşteri veri seti", """
                    {
                      "$dataset": "customers",
                      "key": "id",
                      "value": { "$request": "$.body.customerId" }
                    }""");
                d.contents.put("DATASET", "{\n  \"customers\": [\n    { \"id\": \"123\", \"name\": \"Test Müşteri\" },\n    { \"id\": \"456\", \"name\": \"Diğer Müşteri\" }\n  ]\n}");
                return d;
            }),
            new Template("Bean metodu sonucu", "Spring bean metodunun dönüşünü mock'lar", () -> {
                RuleDraft d = base("MOCK_BEAN_RESULT", "Bean sonucu", Invocation.TargetType.BEAN);
                d.contents.put("TARGET_SIGNATURE", "[\n  \"java.lang.String\"\n]");
                d.contents.put("RESPONSE", "{\n  \"id\": { \"$request\": \"$.arguments[0]\" },\n  \"name\": \"Test\"\n}");
                return d;
            }),
            new Template("Bean exception", "Bean metodu MockException(code, message) fırlatır", () -> {
                RuleDraft d = base("MOCK_BEAN_ERROR", "Bean hatası", Invocation.TargetType.BEAN);
                d.action = Rule.Action.THROW;
                d.contents.put("TARGET_SIGNATURE", "[\n  \"java.lang.String\"\n]");
                d.contents.put("EXCEPTION", "{\n  \"code\": \"NOT_FOUND\",\n  \"message\": \"Kayıt bulunamadı\"\n}");
                return d;
            }),
            new Template("Gerçek çağrıya bırak", "Eşleşen çağrıyı mock'lamadan geçirir; daha düşük öncelikli kuralları atlatır", () -> {
                RuleDraft d = http("MOCK_PASS_THROUGH", "Gerçek servise bırak", "");
                d.action = Rule.Action.PROCEED; d.priority = "1";
                d.contents.put("MATCH", "{\n  \"path\": \"$.headers['x-real-call'][0]\",\n  \"operator\": \"EQ\",\n  \"value\": \"true\"\n}");
                return d;
            }),
            new Template("Boş kural", "Tüm alanları kendiniz doldurun", () -> http("NEW_RULE", "Yeni kural", "{}")));
    }

    private static RuleDraft base(String code, String name, Invocation.TargetType type) {
        RuleDraft d = new RuleDraft();
        d.code = code; d.name = name; d.targetType = type; d.enabled = false;
        return d;
    }
    private static RuleDraft http(String code, String name, String response) {
        RuleDraft d = base(code, name, Invocation.TargetType.FEIGN);
        d.httpMethod = "POST"; d.pathPattern = "/**";
        d.contents.put("RESPONSE", response);
        return d;
    }

    /**
     * Draft from one MOCK_INVOCATION_LOG row. OPERATION is "method" for BEAN and "HTTPMETHOD /path" otherwise (as Mirage writes it).
     * Logged request/response exist only when a LOG_BODY rule matched; the response then seeds RESPONSE.
     */
    public static RuleDraft fromInvocation(LogRepository.Entry entry, String requestText, String responseText, ObjectMapper mapper) {
        Invocation.TargetType type = Invocation.TargetType.valueOf(entry.targetType());
        RuleDraft d = base("", "", type);
        d.targetName = entry.targetName();
        String operation = entry.operation() == null ? "" : entry.operation().trim();
        JsonNode request = parse(requestText, mapper), response = parse(responseText, mapper);
        if (type == Invocation.TargetType.BEAN) {
            d.methodName = operation;
            JsonNode types = request == null ? null : request.get("parameterTypes");
            d.contents.put("TARGET_SIGNATURE", types != null && types.isArray() ? RuleDraft.pretty(mapper, types) : "[]");
            d.name = entry.targetName() + "." + operation;
        } else {
            int space = operation.indexOf(' ');
            d.httpMethod = space < 0 ? operation : operation.substring(0, space);
            d.pathPattern = space < 0 ? "/**" : operation.substring(space + 1).trim();
            d.name = entry.targetName() + " " + operation;
        }
        d.contents.put("RESPONSE", response != null ? RuleDraft.pretty(mapper, response) : "{}");
        if (entry.httpStatus() != null) d.httpStatus = String.valueOf(entry.httpStatus());
        d.logBody = true;
        d.code = code(entry.targetName() + "_" + operation);
        d.name = truncateBytes(d.name, 200);
        return d;
    }

    /** Request of a logged call, or a sample input, to prefill the preview dialog. */
    public static String previewInput(String requestText, ObjectMapper mapper) {
        JsonNode request = parse(requestText, mapper);
        return request == null ? null : RuleDraft.pretty(mapper, request);
    }

    /** RULE_CODE-friendly: upper case ASCII letters, digits and underscores, at most 100 bytes. */
    public static String code(String text) {
        String ascii = text.toUpperCase(new Locale("tr")).replace('İ', 'I').replace('Ş', 'S').replace('Ğ', 'G').replace('Ü', 'U')
            .replace('Ö', 'O').replace('Ç', 'C');
        String code = ascii.replaceAll("[^A-Z0-9]+", "_").replaceAll("^_+|_+$", "");
        if (code.isEmpty()) code = "RULE";
        return truncateBytes(code, 100);
    }
    private static String truncateBytes(String s, int max) {
        while (s.getBytes(StandardCharsets.UTF_8).length > max) s = s.substring(0, s.length() - 1);
        return s;
    }
    private static JsonNode parse(String text, ObjectMapper mapper) {
        if (text == null || text.isBlank()) return null;
        try { return mapper.readTree(text); } catch (Exception e) { return null; }
    }
}
