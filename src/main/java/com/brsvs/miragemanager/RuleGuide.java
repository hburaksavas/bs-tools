package com.brsvs.miragemanager;

import com.brsvs.mirage.core.Invocation.TargetType;
import com.brsvs.mirage.core.Rule.Action;
import java.util.ArrayList;
import java.util.List;

/**
 * Plain-language rules of what each field and content means for a target type and action.
 * Mirrors Mirage's runtime: MockEngine (delay/THROW/PROCEED), MockBeanPostProcessor (BEAN input, return conversion),
 * MockFeignClient / MockHttpFilter (body/headers/query input, status + headers + body output).
 */
public final class RuleGuide {
    public enum Use { REQUIRED, OPTIONAL, UNUSED }
    private RuleGuide() { }

    // ---- types & actions ----------------------------------------------------------------------------------------------

    public static String typeTitle(TargetType t) {
        return switch (t) {
            case BEAN -> "Spring bean metodu";
            case FEIGN -> "Giden Feign çağrısı";
            case HTTP_IN -> "Gelen HTTP isteği";
        };
    }
    public static String typeHelp(TargetType t) {
        return switch (t) {
            case BEAN -> "mirage.bean-names listesindeki bir Spring bean'in metodu. Gerçek metot yerine kuralın sonucu döner.";
            case FEIGN -> "Uygulamanızın başka bir servise yaptığı Feign çağrısı. Ağa çıkmadan normal bir Feign yanıtı döner.";
            case HTTP_IN -> "Uygulamanıza gelen HTTP isteği. Controller çalışmadan, isteğe doğrudan yanıt verilir.";
        };
    }
    public static String actionTitle(Action a) {
        return switch (a) {
            case RETURN -> "Mock yanıt döndür";
            case THROW -> "Hata fırlat";
            case PROCEED -> "Gerçek çağrıya bırak";
        };
    }
    public static String actionHelp(TargetType t, Action a) {
        return switch (a) {
            case RETURN -> t == TargetType.BEAN ? "Yanıt gövdesi metodun dönüş tipine çevrilip döndürülür."
                : "HTTP durum kodu, yanıt başlıkları ve yanıt gövdesi ile yanıt verilir.";
            case THROW -> t == TargetType.BEAN ? "Metodu çağıran koda MockException(code, message) fırlatılır."
                : t == TargetType.FEIGN ? "Feign çağrısını yapan koda MockException fırlatılır; HTTP yanıtı üretilmez. "
                    + "HTTP hata kodu istiyorsanız 'Mock yanıt döndür' + 4xx/5xx durum kullanın."
                : "Filtreden MockException fırlar; sunucu genel bir 500 hatası döner. "
                    + "Kontrollü bir hata yanıtı için 'Mock yanıt döndür' + 4xx/5xx durum kullanın.";
            case PROCEED -> "Eşleşen çağrı mock'lanmadan gerçek koda/servise gider. "
                + "Daha düşük öncelikli (sonraki) kurallar bu çağrı için değerlendirilmez.";
        };
    }

    // ---- form fields --------------------------------------------------------------------------------------------------

    public static Use methodName(TargetType t) { return t == TargetType.BEAN ? Use.REQUIRED : Use.UNUSED; }
    public static Use httpRouting(TargetType t) { return t == TargetType.BEAN ? Use.UNUSED : Use.OPTIONAL; }
    public static Use httpStatus(TargetType t, Action a) { return t != TargetType.BEAN && a == Action.RETURN ? Use.REQUIRED : Use.UNUSED; }
    public static Use delay(Action a) { return a == Action.PROCEED ? Use.UNUSED : Use.OPTIONAL; }

    public static String targetNameHelp(TargetType t) {
        return switch (t) {
            case BEAN -> "Spring bean adı; mirage.bean-names listesinde olmalı (ör. customerService).";
            case FEIGN -> "MockFeignCapability'ye verdiğiniz hedef adı (ör. payment-service).";
            case HTTP_IN -> "MockHttpFilter'a verdiğiniz hedef adı (ör. customer-api).";
        };
    }
    public static final String METHOD_HELP = "Metodun adı. Aynı adlı birden fazla metot varsa hangisi olduğunu Metot imzası sekmesi belirler.";
    public static final String HTTP_METHOD_HELP = "Boş: tüm HTTP metotları.";
    public static String pathHelp(TargetType t) {
        return (t == TargetType.FEIGN ? "Çağrılan URL'in path'i" : "Gelen isteğin path'i (context path hariç)")
            + "; Ant pattern: /orders/{id} tek segment ve değeri $.pathParams.id olarak okunur, /orders/* tek segment, "
            + "/orders/** alt yollar. Boş: tüm path'ler. Aynı çağrıya uyan desenlerde Mirage öncelik sırasına bakar, "
            + "desenin ne kadar özel olduğuna bakmaz: /orders/summary için /orders/{id}'den küçük öncelik verin.";
    }
    public static final String PRIORITY_HELP = "Aynı çağrıya birden fazla kural uyarsa küçük sayı önce denenir; ilk eşleşen kazanır.";
    public static final String DELAY_HELP = "Yanıttan / hatadan önce beklenecek süre (0–60000 ms). Timeout denemeleri için.";
    public static final String LOG_HELP = "Açıksa eşleşen çağrıların istek ve yanıt gövdeleri loglanır (maskeleme yapılmaz).";

    // ---- contents -----------------------------------------------------------------------------------------------------

    public static String contentTitle(String type) {
        return switch (type) {
            case "MATCH" -> "Eşleşme koşulu";
            case "RESPONSE" -> "Yanıt gövdesi";
            case "HEADERS" -> "Yanıt başlıkları";
            case "EXCEPTION" -> "Hata";
            case "TARGET_SIGNATURE" -> "Metot imzası";
            case "DATASET" -> "Veri seti";
            default -> type;
        };
    }

    public static Use content(String type, TargetType t, Action a) {
        return switch (type) {
            case "MATCH" -> Use.OPTIONAL;
            case "TARGET_SIGNATURE" -> t == TargetType.BEAN ? Use.REQUIRED : Use.UNUSED;
            case "RESPONSE" -> a == Action.RETURN ? Use.OPTIONAL : Use.UNUSED;
            case "HEADERS" -> a == Action.RETURN && t != TargetType.BEAN ? Use.OPTIONAL : Use.UNUSED;
            case "DATASET" -> a == Action.RETURN ? Use.OPTIONAL : Use.UNUSED;
            case "EXCEPTION" -> a == Action.THROW ? Use.REQUIRED : Use.UNUSED;
            default -> Use.UNUSED;
        };
    }

    /** Why a content is not used for this type/action (shown when it still holds text). */
    public static String unusedReason(String type, TargetType t, Action a) {
        return switch (type) {
            case "TARGET_SIGNATURE" -> "Metot imzası yalnızca Spring bean kurallarında kullanılır.";
            case "HEADERS" -> t == TargetType.BEAN ? "Bean metotlarının HTTP başlığı yoktur; bu içerik yok sayılır."
                : "Yanıt başlıkları yalnızca 'Mock yanıt döndür' aksiyonunda kullanılır.";
            case "EXCEPTION" -> "Hata içeriği yalnızca 'Hata fırlat' aksiyonunda kullanılır.";
            default -> contentTitle(type) + " yalnızca 'Mock yanıt döndür' aksiyonunda kullanılır.";
        };
    }

    public static String contentHelp(String type, TargetType t, Action a) {
        return switch (type) {
            case "MATCH" -> "Kural hangi çağrılara uygulansın? Boş bırakırsanız hedefe gelen her çağrı eşleşir. "
                + "Koşul, çağrı girdisi üzerinde JSONPath ile yazılır. " + inputShape(t)
                + " Operatörler: EQ, NE, GT, GTE, LT, LTE, IN, EXISTS; gruplar: all (hepsi), any (herhangi), not.";
            case "RESPONSE" -> (t == TargetType.BEAN
                ? "Metodun döndüreceği değer, JSON olarak. Dönüş tipine (DTO, List, String…) Jackson ile çevrilir. "
                : "Yanıtın JSON gövdesi. ")
                + "Sabit JSON yazabilir veya dinamik değer kullanabilirsiniz: {\"$request\":\"$.body.id\"} istekten kopyalar, "
                + "{\"$generate\":\"uuid\"} / \"timestamp\" / \"integer\" üretir, $if, $choose, $map, $repeat, $dataset.";
            case "HEADERS" -> "Yanıta eklenecek HTTP başlıkları: {\"X-Request-Id\": {\"$generate\":\"uuid\"}}. Content-Type otomatik application/json'dır.";
            case "EXCEPTION" -> "Fırlatılacak MockException'ın kodu ve mesajı: {\"code\":\"NOT_FOUND\",\"message\":\"…\"}. "
                + "Gerçek exception sınıfı seçilemez; çağıran kod MockException yakalar. " + (t == TargetType.BEAN ? "" : actionHelp(t, Action.THROW));
            case "TARGET_SIGNATURE" -> "Hangi metot? Parametre tiplerinin tam sınıf adları, sırasıyla: [\"java.lang.String\", \"java.lang.Long\"]. "
                + "Parametresiz metot için []. Aynı adlı (overload) metotları birbirinden ayırır.";
            case "DATASET" -> "Yanıtta kullanılacak hazır kayıtlar (ör. test müşterileri). Tek başına hiçbir şey yapmaz; "
                + "Yanıt gövdesinde {\"$dataset\":\"customers\",\"key\":\"id\",\"value\":{\"$request\":\"$.body.customerId\"}} "
                + "ile istekteki ID'ye göre kayıt seçilir. index ile sıradan, seçim belirtilmezse rastgele kayıt gelir.";
            default -> "";
        };
    }
    public static String inputShape(TargetType t) {
        return t == TargetType.BEAN
            ? "Bean girdisi: {\"arguments\":[…metot argümanları…],\"parameterTypes\":[…]} — ör. $.arguments[0]."
            : "HTTP girdisi: {\"body\":…, \"headers\":{\"x-ad\":[\"değer\"]}, \"query\":{\"p\":[\"değer\"]}, \"path\":\"/orders/42\", "
                + "\"pathParams\":{\"id\":\"42\"}} — başlık adları küçük harf, başlık/query değerleri listedir; "
                + "pathParams, path deseni /orders/{id} gibi yazılınca dolar. Ör. $.body.amount, $.headers['x-tenant'][0], $.pathParams.id.";
    }

    public static String example(String type, TargetType t) {
        return switch (type) {
            case "MATCH" -> t == TargetType.BEAN ? """
                {
                  "path": "$.arguments[0]",
                  "operator": "EQ",
                  "value": "404"
                }""" : """
                {
                  "all": [
                    { "path": "$.body.amount", "operator": "GTE", "value": 1000 },
                    { "path": "$.headers['x-tenant'][0]", "operator": "IN", "value": ["A", "B"] }
                  ]
                }""";
            case "RESPONSE" -> t == TargetType.BEAN ? """
                {
                  "id": { "$request": "$.arguments[0]" },
                  "name": "Test Müşteri",
                  "createdAt": { "$generate": "timestamp" }
                }""" : """
                {
                  "id": { "$generate": "uuid" },
                  "amount": { "$request": "$.body.amount", "default": 0 },
                  "status": { "$if": { "path": "$.body.amount", "operator": "GT", "value": 5000 }, "then": "REVIEW", "else": "APPROVED" }
                }""";
            case "HEADERS" -> """
                {
                  "X-Request-Id": { "$generate": "uuid" },
                  "X-Mock": "mirage"
                }""";
            case "EXCEPTION" -> """
                {
                  "code": "NOT_FOUND",
                  "message": "Kayıt bulunamadı"
                }""";
            case "TARGET_SIGNATURE" -> """
                [
                  "java.lang.String"
                ]""";
            case "DATASET" -> """
                {
                  "customers": [
                    { "id": "123", "name": "Ayşe", "tier": "GOLD" },
                    { "id": "456", "name": "Mehmet", "tier": "STANDARD" }
                  ]
                }""";
            default -> "";
        };
    }

    // ---- live summary & warnings --------------------------------------------------------------------------------------

    /** One sentence: "When X is called and Y, then Z." */
    public static String summary(RuleDraft d) {
        String target = d.targetName == null || d.targetName.isBlank() ? "…" : d.targetName.trim();
        String when = switch (d.targetType) {
            case BEAN -> target + "." + blankTo(d.methodName, "…") + "(" + params(d.contents.get("TARGET_SIGNATURE")) + ") çağrıldığında";
            case FEIGN -> target + " servisine " + route(d) + " Feign çağrısı yapıldığında";
            case HTTP_IN -> target + " uygulamasına " + route(d) + " isteği geldiğinde";
        };
        String condition = blank(d.contents.get("MATCH")) ? "" : " ve eşleşme koşulu sağlanırsa";
        String then = switch (d.action) {
            case RETURN -> d.targetType == TargetType.BEAN ? "gerçek metot çalışmaz, yanıt gövdesi dönüş değeri olarak döner"
                : (d.targetType == TargetType.FEIGN ? "servise gidilmez, " : "controller çalışmaz, ")
                + "HTTP " + blankTo(d.httpStatus, "200") + " ve yanıt gövdesi döner";
            case THROW -> "MockException(" + exceptionCode(d) + ") fırlatılır";
            case PROCEED -> "çağrı gerçek " + (d.targetType == TargetType.BEAN ? "metoda" : d.targetType == TargetType.FEIGN ? "servise" : "controller'a")
                + " gider ve sonraki kurallar denenmez";
        };
        String delay = d.action != Action.PROCEED && !blank(d.delayMs) && !d.delayMs.trim().equals("0") ? " (" + d.delayMs.trim() + " ms bekledikten sonra)" : "";
        return when + condition + ", " + then + delay + ".";
    }

    /** Non-blocking hints about likely mistakes; Mirage validation still decides what can be saved. */
    public static List<String> warnings(RuleDraft d) {
        List<String> w = new ArrayList<>();
        for (String type : RuleDraft.CONTENT_TYPES)
            if (!blank(d.contents.get(type)) && content(type, d.targetType, d.action) == Use.UNUSED)
                w.add(contentTitle(type) + " doldurulmuş ama bu kuralda kullanılmıyor: " + unusedReason(type, d.targetType, d.action));
        boolean datasetUsed = contains(d.contents.get("RESPONSE"), "$dataset") || contains(d.contents.get("HEADERS"), "$dataset");
        if (!blank(d.contents.get("DATASET")) && d.action == Action.RETURN && !datasetUsed)
            w.add("Veri seti tanımlı ama yanıtta {\"$dataset\": …} ile kullanılmıyor.");
        if (datasetUsed && blank(d.contents.get("DATASET")))
            w.add("Yanıt $dataset kullanıyor ama Veri seti sekmesi boş.");
        if (d.action == Action.THROW && d.targetType != TargetType.BEAN)
            w.add("HTTP tiplerinde 'Hata fırlat' HTTP yanıtı değil exception üretir; hata yanıtı için 'Mock yanıt döndür' + 4xx/5xx kullanın.");
        if (d.action == Action.RETURN && blank(d.contents.get("RESPONSE")))
            w.add(d.targetType == TargetType.BEAN ? "Yanıt gövdesi boş: metot null döner." : "Yanıt gövdesi boş: gövde olarak null döner.");
        return w;
    }

    private static String route(RuleDraft d) {
        String method = blank(d.httpMethod) ? "her metotla" : d.httpMethod.trim().toUpperCase(java.util.Locale.ROOT);
        String path = blank(d.pathPattern) ? "her path'e" : d.pathPattern.trim();
        return method + " " + path;
    }
    private static String params(String signature) {
        if (blank(signature)) return "…";
        return signature.replaceAll("[\\[\\]\"\\s]", "").replaceAll("[a-zA-Z0-9_$]+\\.", "").replace(",", ", ");
    }
    private static String exceptionCode(RuleDraft d) {
        String ex = d.contents.get("EXCEPTION");
        if (blank(ex)) return "…";
        var m = java.util.regex.Pattern.compile("\"code\"\\s*:\\s*\"([^\"]*)\"").matcher(ex);
        return m.find() ? m.group(1) : "…";
    }
    private static boolean contains(String text, String token) { return text != null && text.contains(token); }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String blankTo(String s, String fallback) { return blank(s) ? fallback : s.trim(); }
}
