# Mirage Manager

[Mirage](../mirage) mock kurallarını Oracle üzerinden yöneten Java 17 Swing masaüstü uygulaması. Tek JAR olarak çalışır; host uygulamaya veya Mirage'a HTTP endpoint eklemez.

Kural yazma, doğrulama, bloklara bölme, hash ve revizyon kontrolü Mirage'ın kendi `RuleManagementService`, `RuleValidator` ve `OracleRuleRepository` sınıflarıyla yapılır. Bu nedenle manager ile host uygulama aynı kuralları aynı şekilde yorumlar.

## Özellikler

- Kural listesi: arama, tip ve durum filtresi, sıralama, sağ tık menüsü.
- Editör: tüm `MOCK_RULE` alanları ve `MATCH`, `RESPONSE`, `HEADERS`, `EXCEPTION`, `TARGET_SIGNATURE`, `DATASET` içerikleri için JSON editörleri. Boş bırakılan içerik kaydedilmez.
- Doğrula, kaydet, aç/kapat, kopyala ve sil. Revizyon çakışmasında ("başkası değiştirdi") kayıt reddedilir; üzerine yazılmaz.
- Önizleme: Mirage'ın `preview` metoduyla RESPONSE üretir. Veritabanına yazmaz, gecikme uygulamaz, canlı sayaçları ilerletmez. MATCH koşulu önizlemede değerlendirilmez.
- İçe/dışa aktarma: `RuleDefinition` JSON'u, tek nesne veya dizi. Örnek: `../mirage/examples/rules/payment-dataset.json`.
- Çağrı logları: `MOCK_INVOCATION_LOG` kayıtları, kural, sonuç ve metin filtresi. `LOG_BODY='Y'` olan kurallarda REQUEST/RESPONSE içerikleri gösterilir.
- Şablonlar: "Yeni kural" menüsünde sabit/dinamik yanıt, HTTP 500, gecikme, koşullu yanıt, veri seti, bean sonucu, bean exception, gerçek çağrıya bırakma ve boş kural.
- Logdan kural: log ayrıntısındaki "Bu çağrıdan kural" düğmesi; hedef, metot/path ve kayıtlıysa yanıt gövdesi ile BEAN imzası dolu, kapalı ve kaydedilmemiş bir taslak açar. İstek gövdesi önizleme girdisi olur. "Kurala git" eşleşen kuralı açar.
- Otomatik tamamlama: Hedef adı, Bean metodu ve Path alanları mevcut kuralları, son 30 günün çağrı loglarını ve API kataloğunu önerir. Bean metodu seçilince, imza biliniyorsa `TARGET_SIGNATURE` dolar; path seçilince HTTP metodu da dolar.
- API kataloğu: birden fazla OpenAPI 3.x / Swagger 2.0 tanımı (JSON/YAML, dosya veya URL); seçilen endpoint ve yanıttan kural taslağı. Ayrıntılar aşağıda.
- Bağlantı profilleri: JDBC URL, kullanıcı ve isteğe bağlı şema, Java Preferences'ta saklanır. Şifre kaydedilmez.
- Açık ve koyu tema.
- Demo modu: Mirage'ın `001_create_schema.sql` scriptiyle bellek içi H2 (Oracle modu), örnek kurallar ve iki örnek OpenAPI tanımı (geçici klasörde; asıl kataloğa dokunmaz). Oracle'a dokunmaz.

### Önerilerin kaynağı ve sınırı

- `mirage.bean-names` listesindeki bean'lerin her çağrısı, kuralı olmasa da `NO_MATCH` olarak loglanır. Bu nedenle bean metotları kural yazılmadan önce de önerilir. Loglarda imza bulunmadığından, aynı metot için kural yoksa `TARGET_SIGNATURE` elle yazılır.
- FEIGN ve HTTP_IN'de Mirage, hiçbir kuralın hedeflemediği çağrıları loglamaz. Bu yüzden yalnızca en az bir kuralı olan hedeflerin diğer çağrıları önerilir; yeni bir Feign/HTTP hedefi öneri olarak çıkmaz.
- Request/response gövdeleri yalnızca `LOG_BODY='Y'` olan kural eşleştiğinde saklanır; diğer loglardan oluşturulan taslaklarda `RESPONSE` `{}` ile başlar.

## API kataloğu (OpenAPI)

"API kataloğu" sayfası birden fazla OpenAPI tanımını birlikte tutar. Her tanım bir Mirage hedefine bağlanır: hedef tipi (Giden Feign çağrısı / Gelen HTTP isteği), hedef adı ve path ön eki. Tüm tanımların endpoint'leri tek tabloda listelenir; soldan bir tanım seçilerek daraltılabilir.

- **Ekleme:** "Tanım ekle" → dosya seç veya URL yaz (ör. springdoc `/v3/api-docs`) → "Oku". Ad, hedef adı ve path ön eki tanımdan önerilir. `$ref`, `allOf`/`oneOf` çözülür; Swagger 2.0 otomatik dönüştürülür.
- **Saklama:** Tanımlar Mirage veritabanına yazılmaz. `~/.mirage-manager/openapi` altında liste (`catalog.json`) ve her tanımın bir kopyası tutulur; dosya taşınsa veya servis kapalı olsa da katalog çalışır. "Yeniden oku" kaynağı tekrar okur; okunamayan bir içerik çalışan kopyanın yerine konmaz. Klasör `-Dmirage.manager.home=...` ile değiştirilebilir.
- **Taslak:** Endpoint ve yanıt (200, 201, 404, …) seçilip "Kural taslağı oluştur" ile kapalı, kaydedilmemiş bir kural açılır:
  - Path deseni = path ön eki + tanımdaki path. `{id}` korunur ve yanıtta `$.pathParams.id` olarak okunur.
  - Yanıt gövdesi tanımdaki örnekten, örnek yoksa şemadan üretilir. Şemadan üretilen iskelette path değişkeniyle aynı adlı alanlar `$.pathParams.x`'ten, istek gövdesinde de bulunan alanlar `$.body.x`'ten kopyalanır. `uuid` ve `date-time` alanları Mirage üreticilerini kullanır. Diğer alanlar örnek değerdir; test verisiyle düzenlenmelidir.
  - Yanıt başlıkları tanımdan gelir. Öncelik desenin özgüllüğüne göre verilir: `/payments/summary` 40, `/payments/{id}` 50, iki değişkenli path 60.
  - İstek örneği, önizleme girdisi olarak hazırlanır.
- **Durum işaretleri:**
  - `Kural var`: aynı hedef, metot ve path için kural zaten var ("Kurala git").
  - `Kapsanıyor`: daha genel bir kural (ör. `/orders/**`) bu çağrıya da uyuyor. Mirage yalnızca önceliğe baktığı için yeni kurala daha küçük öncelik verin.
  - `Çakışma`: aynı hedef için aynı çağrı birden fazla tanımda var (ör. v1 ve v2). Yalnızca birinden kural oluşturun.
  - `JSON değil`: istek multipart/form gibi JSON dışı bir tür ya da yanıt yalnızca PDF/metin gibi JSON dışı. Mirage bu çağrıları mock'layamaz, taslak oluşturulmaz.
- **Hata yanıtları:** 4xx/5xx yanıtından oluşturulan taslak, eşleşme koşulu eklenmezse o hedefe gelen tüm aynı metotlu çağrılara uygulanır.
- **Path ön eki:**
  - Feign'de Mirage, istemci adresindeki path dahil tam path'i görür. Örneğin `url = http://payments/api` için ön ek `/api` olur.
  - Gelen HTTP'de Mirage path'i context path olmadan görür; context path ön eke yazılmaz.

## Kural editörü: hangi alan ne zaman kullanılır?

Editör, seçilen hedef tipine ve aksiyona göre yalnızca Mirage'ın gerçekten kullandığı alanları ve tanım sekmelerini gösterir. Üstteki "Bu kural ne yapar?" kutusu kuralı tek cümleyle anlatır. Her alanın ⓘ etiketi açıklamasını gösterir. Her tanım sekmesinde açıklama ve "Örnek ekle" düğmesi vardır. Kullanılmayan ama dolu bir tanım silinmez: sekmesi ⚠ ile işaretlenir ve "Dikkat" kutusunda nedeni yazar.

| Tanım (teknik ad) | Spring bean | Feign / Gelen HTTP |
|---|---|---|
| Eşleşme koşulu (`MATCH`) | İsteğe bağlı; girdi `$.arguments[i]` | İsteğe bağlı; girdi `$.body`, `$.headers['ad'][0]`, `$.query.p[0]` |
| Metot imzası (`TARGET_SIGNATURE`) | Zorunlu; parametre sınıfları, ör. `["java.lang.String"]` | Kullanılmaz |
| Yanıt gövdesi (`RESPONSE`) | Mock yanıt döndür: dönüş değeri | Mock yanıt döndür: JSON gövde |
| Yanıt başlıkları (`HEADERS`) | Kullanılmaz | Mock yanıt döndür: HTTP başlıkları |
| Veri seti (`DATASET`) | Mock yanıt döndür | Mock yanıt döndür |
| Hata (`EXCEPTION`) | Hata fırlat: zorunlu | Hata fırlat: zorunlu |

Alanlar:
- **HTTP durum kodu:** yalnızca Feign / Gelen HTTP'de ve "Mock yanıt döndür" aksiyonunda kullanılır.
- **HTTP metodu ve Path:** yalnızca Feign / Gelen HTTP'de kullanılır.
- **Bean metodu:** yalnızca Spring bean'de kullanılır.
- **Gecikme:** "Gerçek çağrıya bırak" dışında kullanılır.

Bilinmesi gerekenler:
- **Veri seti tek başına bir şey yapmaz.** Yanıt gövdesinde `{"$dataset":"customers","key":"id","value":{"$request":"$.body.customerId"}}` ile kayıt seçilir. Seçim verilmezse rastgele bir kayıt gelir. Tanımlı ama kullanılmayan veri seti için editör uyarır.
- **Hata fırlat, HTTP hatası üretmez.** Feign ve Gelen HTTP'de "Hata fırlat" bir `MockException` fırlatır, HTTP hata yanıtı üretmez. Örneğin gelen HTTP'de sunucu genel bir 500 döner. Kontrollü bir 4xx/5xx yanıtı için "Mock yanıt döndür" ile durum kodu kullanılır.
- **Gerçek çağrıya bırak, sonraki kuralları atlar.** Eşleşen çağrı için daha düşük öncelikli kurallar denenmez.

## Derleme

Mirage bu projeye Maven bağımlılığı olarak girer. Mirage'ın şema scripti ve örnek kuralları derleme sırasında `../mirage` klasöründen pakete kopyalanır. Önce Mirage'ı yerel Maven deposuna kurun:

```powershell
$env:JAVA_HOME='C:\Program Files\Eclipse Adoptium\jdk-17.0.18.8-hotspot'
cd ..\mirage; .\mvnw.cmd install -DskipTests
cd ..\mirage-manager; .\mvnw.cmd verify
```

Çıktı: `target/mirage-manager-0.1.0-SNAPSHOT.jar` (bağımlılıklarla birlikte çalıştırılabilir JAR).

Gerçek pencereyi açıp kural seçme, kaydetme, log ve önizleme akışını süren testi çalıştırmak için masaüstü oturumunda `.\mvnw.cmd verify -Dui.test=true` kullanın. Ekran görüntüleri `target/ui-snapshots/` altına yazılır.

## Çalıştırma

```powershell
java -jar target\mirage-manager-0.1.0-SNAPSHOT.jar          # bağlantı penceresi
java -jar target\mirage-manager-0.1.0-SNAPSHOT.jar --demo   # bellek içi demo veritabanı
```

Bağlanılan kullanıcının Mirage tablolarında `SELECT/INSERT/UPDATE/DELETE` yetkisi ve sequence'lerde `SELECT` yetkisi olmalıdır. Tablolar başka bir şemadaysa "Şema" alanına o şemanın adını yazın; bağlantıda `CURRENT_SCHEMA` olarak ayarlanır.

Kısayollar: `Ctrl+N` yeni kural, `Ctrl+S` kaydet, `Ctrl+D` kopyala, `Ctrl+T` aç/kapat, `Ctrl+F` ara, `Ctrl+L` seçili kuralın logları, `Ctrl+O` içe aktar, `F5` yenile.

## Dikkat edilecekler

- Değişiklikler host uygulamalarda hemen değil, bir sonraki periyodik cache yenilemesinde (`mirage.refresh-interval-ms`) devreye girer.
- Host uygulamada tanımlı özel `ValueGenerator` bean'leri manager'da yoktur. `{"$generate":"<özel-ad>"}` kullanan kurallar burada doğrulamadan geçmez.
- Kural silmek içeriklerini ve bloklarını da kalıcı olarak siler; çağrı logları korunur.
- Testler H2 Oracle modunda çalışır; gerçek Oracle uyumluluğunu kanıtlamaz. Log sorgusu `FETCH FIRST n ROWS ONLY` kullandığı için Oracle 12c+ gerekir.
- Arayüz simgeleri Windows'un Segoe Fluent Icons / Segoe MDL2 Assets yazı tipinden gelir. Bu yazı tipleri olmayan sistemlerde butonlar yalnızca metin gösterir.
