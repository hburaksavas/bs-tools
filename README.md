# Mirage

Java 17 ile çalışan, Oracle üzerinden yönetilen JSON mock motoru. Kaynak kodunu mevcut Spring Boot projesine kopyalayarak kullanılır; starter, otomatik keşif veya ayrı sunucu gerektirmez.

## Mevcut kapsam

- Spring service/component bean metotlarını seçili bean adları üzerinden mocklama.
- Mevcut controller yollarına gelen JSON isteklerini controller çalışmadan karşılama.
- Feign çağrılarına ağ bağlantısı kurmadan normal Feign response döndürme.
- JSONPath koşulları, tip duyarlı karşılaştırma, öncelik ve birleşik koşullar.
- Sabit/dinamik JSON; istekten değer kopyalama, varsayılan, koşul, UUID, zaman ve rastgele sayı.
- Oracle'dan tek sorguyla tutarlı kural görüntüsü; periyodik, atomik cache yenileme.
- Java API ile kural CRUD, revizyon kontrolü, doğrulama ve yanıt önizlemesi.
- Veri setinden seçim, seed, sayaç ve dizi üretimi.
- Altı Oracle tablosu, dört `SEQ_` sequence; CLOB yok, 4000 byte bloklar var.
- Ayrı transaction'da asenkron loglama; isteğe bağlı tam içerik, maskeleme yok.

Bu Maven projesi kaynakları derlemek ve test etmek içindir. Spring Boot executable uygulaması veya starter değildir. Temel uyumluluk: Java 17, Spring Boot 3.4.x / Spring Framework 6, Jakarta Servlet, Jackson 2, Feign 13. Spring Boot 4 / Jackson 3 uyumluluğu bu sürümde doğrulanmamıştır.

## Oracle kurulumu

SQLcl / SQL*Plus ile uygulamanın kullanacağı schema'da sırasıyla çalıştırın:

```sql
@database/oracle/001_create_schema.sql
-- İsteğe bağlı, yalnızca örnek kurallar:
@database/oracle/002_example_rules.sql
```

Scriptler otomatik çalıştırılmaz. Ortam ayrımı farklı DB bağlantılarıyla yapılır; ortam veya release tablosu yoktur. İlk script boş schema için tasarlanmıştır, tekrar çalıştırılabilir migration değildir. Oracle DDL implicit commit yaptığı için kısmi DDL hataları transaction rollback ile geri alınmaz.

`VARCHAR2(4000 BYTE)` standart Oracle string sınırını kullanır. Türkçe ve emoji içeren metinler 4000 karakterden önce bu sınıra ulaşabilir. `DataBlocks.split` AL32UTF8/UTF-8 için Unicode karakterlerini bölmeden en fazla 4000 byte parçalar üretir. Farklı veritabanı karakter seti kullanılıyorsa byte hesabı o karakter setine uyarlanmalıdır.

Tablolar:

| Tablo | Açıklama |
| --- | --- |
| MOCK_RULE | Hedef, öncelik, aksiyon, gecikme ve revizyon |
| MOCK_CONTENT | MATCH / RESPONSE / HEADERS / EXCEPTION / TARGET_SIGNATURE / DATASET |
| MOCK_DATA_BLOCK | İçerik parçaları; PK: CONTENT_ID, BLOCK_NO |
| MOCK_INVOCATION_LOG | Çağrı, kural revizyonu, sonuç ve motor süresi |
| MOCK_LOG_CONTENT | REQUEST / RESPONSE / ERROR_DETAIL içerik başlığı |
| MOCK_LOG_DATA_BLOCK | Log içerik parçaları |

Sequence'ler: `SEQ_MOCK_RULE`, `SEQ_MOCK_CONTENT`, `SEQ_MOCK_INVOCATION_LOG`, `SEQ_MOCK_LOG_CONTENT`. ID'ler insert sırasında açıkça sequence'den alınır. Blok tablolarında sequence yoktur. Kural silinse de geçmiş çağrı kaydı kalır; logun RULE_ID alanında foreign key yoktur.

## Projeye ekleme

1. `src/main/java/com/brsvs/mirage` paketini projenize kopyalayın.
2. POM'daki web, AOP, JDBC, Jackson/JSONPath bağımlılıklarını projenizin dependency management'iyle hizalayın. Oracle driver runtime'da gerekir. Feign kullanmıyorsanız `feign` paketini ve `feign-core` bağımlılığını almayabilirsiniz.
3. Mevcut `DataSource` ve `ObjectMapper` bean'lerini sağlayın.
4. Core configuration'ı açıkça import edin. Mirage paketini uygulamanın geniş component scan kapsamı dışında tutun; aksi halde isteğe bağlı configuration'lar da keşfedilebilir.

```java
@Configuration(proxyBeanMethods = false)
@Import(MirageConfiguration.class)
class ApplicationMockConfiguration { }
```

```yaml
mirage:
  refresh-interval-ms: 10000
  journal-enabled: true
  journal-capacity: 1000
  instance-id: customer-app-1
  bean-names:
    - customerService
```

Bu sürümde Mirage import edilerek etkinleştirilir; `enabled` ayarı yoktur. Test profiline ait configuration'dan import edilebilir. Birden çok DataSource varsa kopyalanan `MirageConfiguration` içindeki DataSource parametrelerine uygulamanızın qualifier'ını ekleyin. Transactional uygulama DataSource'unun gerçek bağlantı havuzunu kullanın.

## Service/component bean

Core import'una ek olarak `MirageBeanConfiguration` import edin:

```java
@Import({MirageConfiguration.class, MirageBeanConfiguration.class})
```

Yalnızca `mirage.bean-names` listesinde adı bulunan bean'ler proxy'lenir. Liste uygulama başlangıcında belirlenir; mevcut listedeki bean'lerin kuralları Oracle'dan canlı değişir. Yeni bir bean'i listeye eklemek yeniden başlatma gerektirir.

Oracle örneği `customerService.findCustomer(String)` metoduna yöneliktir. `TARGET_SIGNATURE` içeriği parametre sınıflarını sıra ile içerir:

```json
["java.lang.String"]
```

Eşleştirme girdisi:

```json
{"arguments":["123"],"parameterTypes":["java.lang.String"]}
```

Generic dönüş tipleri (`List<Customer>` gibi) Jackson ile dönüştürülür. `void` çağrısı atlanabilir; primitive dönüşe null verilirse hata üretilir. Argümanların ve dönüş DTO'larının Jackson ile işlenebilir olması gerekir.

Spring proxy üzerinden geçen çağrılar desteklenir. Self-invocation, private/static/final metotlar, final sınıflar, `new` ile oluşturulan nesneler, reactive ve async dönüşler bu sürümün kapsamı dışındadır. Transaction/cache/security gibi diğer advisor'ların sırası host uygulamada ayrıca doğrulanmalıdır. Aksiyon `THROW` uygulamaya `MockException(code,message)` verir; keyfî exception sınıfı yüklenmez.

## Controller endpoint'i

Sadece seçili URL alanına filter kaydedin; filter'ı ayrıca component olarak kaydetmeyin:

```java
@Bean
FilterRegistrationBean<MockHttpFilter> customerMockFilter(MockEngine engine, ObjectMapper mapper) {
    var filter = new MockHttpFilter(engine, mapper, "customer-api", 1_048_576);
    var registration = new FilterRegistrationBean<>(filter);
    registration.addUrlPatterns("/customers/*");
    registration.setOrder(0); // Host uygulamadaki security filter zincirinden SONRA konumlandırın.
    return registration;
}
```

Filter sırası uygulamanın security yapılandırmasına bağlıdır. Eşleşen hedeflerde JSON body işlenir; HTTP eşleştirme girdisi `body`, `headers`, `query`, `path` ve `pathParams` alanlarını taşır. `pathParams`, kuralın path deseninde `/orders/{id}` gibi yazılan değişkenleri içerir (`$.pathParams.id`); MATCH ve yanıt şablonlarında kullanılabilir. Header anahtarları küçük harf, header/query değerleri liste şeklindedir. İlgili metot/path adayı yoksa request'e dokunulmaz. Koşul eşleşmezse okunan body controller'a tekrar sağlanır. İlgili hedefte geçersiz JSON için 400, body sınırı aşımında 413 dönülür. Multipart, form ve servlet nonblocking I/O bu sürümün kapsamı dışındadır.

## Feign

Seçili `@FeignClient(configuration=...)` yapılandırmasında capability bean'i sağlayın; bu configuration'ı global component scan'e eklemeyin:

```java
@Bean
Capability paymentMockCapability(MockEngine engine, ObjectMapper mapper) {
    return new MockFeignCapability("payment-service", engine, mapper);
}
```

Programatik Feign için `.addCapability(new MockFeignCapability(...))` kullanılabilir. Mevcut `Client` sarılır; normal decoder/error decoder çalışır. Mevcut SSL, havuz ve load balancer davranışı gerçek çağrıda delegate'e bırakılır. Gerçek çağrı adresi ile kural path'i uyumlu olmalıdır; retry ve circuit breaker davranışı host uygulamanın Feign ayarlarına bağlıdır.

## Eşleştirme ve yanıt

Hedefler tam isimle seçilir. HTTP path'lerinde Ant pattern kullanılır (`{id}` değişkenleri dahil). Desenin özgüllüğüne bakılmaz: `/orders/summary` ile `/orders/{id}` aynı çağrıya uyabilir, özel olana daha küçük PRIORITY verilmelidir. Kurallar küçük PRIORITY önce, eşitlikte küçük ID önce sıralanır. Eşleşme yoksa veya aksiyon `PROCEED` ise gerçek akış devam eder. Bu sürümde ayrı bir unmatched=FAIL politikası yoktur.

```json
{"all":[
  {"path":"$.body.amount","operator":"GTE","value":1000},
  {"path":"$.body.currency","operator":"IN","value":["TRY","EUR"]}
]}
```

Operatörler: `EQ`, `NE`, `GT`, `GTE`, `LT`, `LTE`, `IN`, `EXISTS`; gruplar: `all`, `any`, `not`. Sayı ile string eşit sayılmaz. Eksik alan null değildir. `EXISTS` için false değeri alanın bulunmamasını arar.

```json
{
  "id":{"$generate":"uuid"},
  "amount":{"$request":"$.body.amount"},
  "currency":{"$request":"$.body.currency","default":"TRY"},
  "createdAt":{"$generate":"timestamp"},
  "status":{"$if":{"path":"$.body.amount","operator":"GT","value":5000},"then":"REVIEW","else":"APPROVED"}
}
```

JSON metin birleştirmesi kullanılmaz; nesne/dizi/sayı/boolean tipleri korunur. Üreticiler: `uuid`, `timestamp` (UTC), `integer` (varsayılan 0..999999, iki uç dahil), `counter`. Durum tutan iş akışı senaryoları bu sürümde yoktur.

## Java üzerinden kural yönetimi

`MirageConfiguration`, `RuleManagementService` bean'ini sağlar. Yönetim ekranı veya HTTP endpoint'i kendiliğinden açılmaz; servis uygulamanın kendi araçlarından çağrılır.

```java
// examples/rules/payment-dataset.json tam, içe aktarılabilir bir RuleDefinition örneğidir.
RuleDefinition definition = mapper.readValue(
    Files.readString(Path.of("examples/rules/payment-dataset.json")), RuleDefinition.class);
management.validate(definition);
JsonNode input = mapper.readTree("""
    {"body":{"customerId":"123","items":[{"productId":"P1","quantity":2}]}}
    """);
JsonNode preview = management.preview(definition, input);
RuleDefinition saved = management.create(definition);
List<RuleDefinition> rules = management.list(); // Etkin ve devre dışı kurallar.
RuleDefinition current = management.find(saved.rule().id()).orElseThrow();
// Tam tanımı değiştirerek update(definition, expectedRevision) çağrılabilir.
long nextRevision = management.setEnabled(current.rule().id(), current.rule().revision(), false);
management.delete(current.rule().id(), nextRevision);
```

- Create sırasında ID ve REVISION giriş değerleri dikkate alınmaz; sequence ID ve revizyon 1 atanır.
- Update tam değiştirmedir; içerik haritasında bulunmayan eski içerikler silinir. ID mevcut kuralı belirtir, yeni revizyon expectedRevision + 1 olur.
- Update/açma-kapatma/silme revizyon kontrolü yapar. Kural silinmişse veya revizyon değişmişse `OptimisticLockingFailureException` oluşur.
- İçerikler UTF-8 byte sınırına göre otomatik parçalanır; BLOCK_COUNT ve SHA-256 otomatik yazılır.
- Metadata, tüm content ve bloklar tek transaction'da kaydedilir. Alt tablo hatasında tüm işlem geri alınır.
- Yönetim yazıları `REQUIRES_NEW` kullanır: host iş transaction'ından bağımsız commit edilir; host transaction'ın daha sonra rollback olması bu değişikliği geri almaz.
- Ortak validator hem yönetim yazılarında hem cache yüklemede çalışır. Aktif olmayan tanımlar da API üzerinden kaydedilirken doğrulanır.
- Değişiklikler sonraki periyodik yenilemede devreye girer. Yerel anlık yükleme istenirse commit sonrasında `RuleCache.refresh()` çağrılabilir.
- `preview` veritabanına yazmaz, gecikme uygulamaz ve canlı sayaçları ilerletmez. THROW/PROCEED yerine yalnızca RETURN yanıtını önizler. Custom generator yan etkilerini host uygulama kontrol etmelidir.

## Gelişmiş yanıt üretimi

| Tanım | Davranış |
| --- | --- |
| `{"$generate":"integer","min":10,"max":20}` | İki uç dahil sayı üretir |
| `{"$generate":"counter","name":"orders","start":100,"step":1}` | Adlandırılmış atomik sayaç |
| `{"$choose":["APPROVED","REVIEW"]}` | Listeden rastgele bir şablon seçip işler |
| `{"$seed":42,"$template":{...}}` | İç şablon için tekrarlanabilir rastgele akış |
| `{"$repeat":3,"template":{...}}` | Tekrarlı dizi; sayı bir `$request` ifadesi de olabilir |
| `{"$map":"$.body.items","template":{...}}` | İstek dizisinin her elemanı için yanıt üretir |
| `{"$dataset":"customers","index":0}` | Veri setinden indeksle seçim |
| `{"$dataset":"customers","key":"id","value":{"$request":"$.body.customerId"}}` | Veri setinden anahtarla seçim |

`DATASET` içeriği `{"customers":[{"id":"123","name":"Test"}]}` gibi isimlendirilmiş diziler içerir. Anahtarla seçimde ilk eşleşen satır döner; seçim yöntemi verilmezse rastgele satır seçilir. Bulunamayan satır ve geçersiz indeks hata üretir. Dataset satırları literal JSON'dur; içlerinde şablon çalıştırılmaz.

Map/repeat iç şablonlarında `$.index` sıfırdan başlayan sıra numarasıdır. Map ayrıca `$.item` üzerinden mevcut elemana erişim sağlar; asıl girdinin `$.body`/`$.arguments` alanları erişilebilir kalır. İç içe map'te item/index en içteki döngüyü belirtir.

Seed UUID, integer, choice ve rastgele dataset seçimlerini tekrar üretir. Saat ve sayaçlar seed ile sabitlenmez. Sayaçlar kural ID + revizyon + ad kapsamında, process belleğinde tutulur; restart veya yeni revizyonda yeniden başlar. Küme genelinde ortak veya kalıcı değildir. En fazla 10000 sayaç anahtarı tutulur; `resetCounters()` bunları temizler. Her dizi en fazla 10000 eleman, değerlendirme en fazla 100000 şablon düğümü ve 100 seviye derinlik ile sınırlandırılır.

Kendi üreticiniz için thread-safe `ValueGenerator` uygulayın ve bean adına göre kaydedin:

```java
@Bean("customerCode")
ValueGenerator customerCodeGenerator() {
    return new ValueGenerator() {
        public void validate(JsonNode definition) { }
        public JsonNode generate(JsonNode definition, JsonNode input, Random random, Clock clock) {
            return TextNode.valueOf("C-" + random.nextInt(100000));
        }
    };
}
```

Şablonda `{"$generate":"customerCode"}` kullanılır. Generator kendi ek seçeneklerini validate eder. Yerleşik üretici adları değiştirilemez. Custom generator supplied Random'u kullanırsa seed davranışına katılır.

Mevcut eski kurulumlarda DATASET için `database/oracle/004_add_dataset_content.sql` uygulanmalıdır. Yeni kurulumlarda güncel `001_create_schema.sql` yeterlidir; ek tablo veya CLOB gerekmez.

## Kural güncelleme

Kural, content ve blok değişikliklerini **aynı transaction** içinde yapın. Bloklar 1'den başlamalı ve kesintisiz olmalı; BLOCK_COUNT doğru olmalıdır. İsteğe bağlı CONTENT_HASH, birleştirilmiş UTF-8 metnin SHA-256 hex değeridir.

```sql
UPDATE MOCK_RULE
SET REVISION = REVISION + 1, UPDATED_AT = SYSTIMESTAMP
WHERE RULE_CODE = 'PAYMENT_FEIGN';
COMMIT;
```

Motor her yenilemede tüm etkin kuralları tek sorguyla yükler, doğrular ve snapshot'ı atomik değiştirir. Tek bozuk kuralda önceki snapshot korunur ve hata loglanır. `RuleCache.lastRefreshError()` periyodik yükleme hatasını verir. İlk yükleme başarısızsa uygulama başlangıcı başarısız olur. Devre dışı bırakılmış veya silinmiş kurallar sonraki başarılı yenilemede cache'den çıkar. Instance'lar aynı anda geçmek zorunda değildir. DB sorguları istek işleme yolunda yapılmaz.

## Loglama

`LOG_BODY='Y'` olan eşleşmiş kurallarda istek/argüman ve üretilen yanıt metni saklanır; maskeleme yapılmaz. Özet kayıtları içerikten bağımsız tutulur. Motor süresi gerçek metoda/ağ çağrısına geçilmeden önce biter; REAL_CALL yalnızca devir kararını, MOCK_RETURN üretilen yanıtı ifade eder. Sonraki decoder/DTO dönüşümünün veya gerçek çağrının başarısını ifade etmez. HTTP adaptörlerinde hiç hedef adayı olmayan çağrılar kaydedilmez. BEAN invocation loglarında trace ID şu an otomatik aktarılmaz.

Log kuyruğu sınırlıdır. Dolarsa kayıt düşürülür; DB hatası mock çağrısını bozmaz. `OracleInvocationJournal.droppedCount()` ve `failedCount()` sayaçları izlenebilir. Kuyruk kalıcı değildir; process çökmesinde bekleyen kayıtlar kaybolabilir. `003_purge_logs.sql` örnek 30 günlük temizliktir; kendiliğinden zamanlanmaz.

## Doğrulama

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-17.0.18.8-hotspot'
.\mvnw.cmd verify
```

Testler eşleştirme, dinamik JSON, Unicode bloklama, cache hata davranışı, gerçek Spring bean proxy'si, servlet body tekrar okuma ve Feign capability/decoder akışını doğrular. Oracle bağlantısı gerektirmeyen testler Oracle DDL/JDBC uyumluluğunu kanıtlamaz; schema scriptleri ve gerçek DB round-trip'i hedef Oracle ortamında ayrıca çalıştırılmalıdır.
