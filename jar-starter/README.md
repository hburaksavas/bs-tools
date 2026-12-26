# JAR Starter

Java ile yazılmış, bağımlılık gerektirmeyen Swing masaüstü uygulaması. Starter Java 17 veya üzeriyle çalışır; başlattığı uygulamalar için farklı Java kurulumları kullanılabilir.

## Çalıştırma

### Java kurulumu gerektirmeyen Windows paketi

```powershell
./package-portable.ps1 -UiTest
```

JDK'nın `jlink` aracıyla runtime oluşturulur. Sonuç `build/releases/JarStarter-<zaman>/` klasörü ve aynı isimli ZIP dosyasıdır:

```text
start.bat
jar-starter.jar
runtime/
```

Kullanıcı ZIP'in tamamını çıkarıp `start.bat` dosyasına çift tıklar. Başlatıcı kendi klasörüne göre yolları çözer; sistem Java'sını veya `JAVA_HOME` değişkenini kullanmaz. Klasör taşınabilir, boşluk içeren yollardan çalışır. Konsol yalnızca başlatma sırasında kısa süre görünebilir. Java runtime içindeki native `javaw.exe` kullanılır; uygulama için ayrı EXE veya kısayol üretilmez.

Paket üretildiği JDK'nın Windows mimarisini ve sürümünü taşır; diğer işletim sistemleri veya farklı mimariler için ayrı paket gerekir. Starter paketlenen Java'yı otomatik keşfeder. Diğer JAR'lar farklı Java sürümleri gerektirebilir. Bu amaçla runtime, yalnızca Starter'ın ihtiyaçlarıyla küçültülmez; JDK'nın mevcut tüm modülleri dahil edilir ve Java başlatıcıları korunur. Runtime lisans/bildirim dosyaları paket içinde kalır. Güvenlik güncellemeleri için güncel JDK ile yeniden paketleyin. Kullanıcı ayarları hâlâ kullanıcı klasöründeki `.jar-starter` altında tutulur.

Derleme, pencere ikonu için `AppIcon` çizimini kullanır; ayrıca `build/jar-starter.png` ve `build/jar-starter.ico` üretir. Windows'ta **build/JAR Starter.lnk** aynı ikonla uygulamayı `javaw.exe` üzerinden açar. Kısayol yerel Java/JAR/ICO yollarını içerir; projeyi taşırsanız yeniden derleyin. `.jar` dosyasının Explorer ikonu Windows dosya ilişkilendirmesine bağlıdır; kişisel uygulama ikonu için bu kısayolu kullanın.

JDK 17+ ve PowerShell ile:

```powershell
./build.ps1
java -jar build/jar-starter.jar
```

Derleme betiği testleri de çalıştırır. Maven gerekmez.

Gerçek pencereyi açan, örnek JAR çalıştıran ve ekran görüntüleri üreten entegrasyon testi:

```powershell
./build.ps1 -UiTest
```

Bu test ayrı geçici kullanıcı klasörü kullanır; mevcut kısayolları değiştirmez. Ekran görüntüleri `build/workspace-*.png` altındadır.

## Kullanım

### Apps klasörünün arka planda eşitlenmesi

Paketin içindeki `apps/` klasörü açılışta ve ardından beş saniyede bir arka planda taranır; pencere tepsiye gizlendiğinde tarama devam eder. Yeni bir uygulama klasörü listeye ve tepsideki Recent menüsüne otomatik eklenir. Uygulamalar otomatik **çalıştırılmaz**. Ana menüde **Apps klasörünü aç** düğmesi vardır. Alt durum satırı eşitleme durumunu ve hatalı klasör sayısını gösterir; hata ayrıntıları üzerine gelince görünür.

Her uygulama kendi alt klasöründe olmalıdır:

```text
apps/
  rapor/
    app.properties
    rapor.jar
    config/settings.yml
    lib/
```

`app.properties` UTF-8 metindir:

```properties
name=Rapor Aracı
jar=rapor.jar
workingDirectory=.
jvmArgs=-Xmx512m
args=--config config/settings.yml
```

Tanım dosyası yoksa doğrudan alt klasördeki **tek JAR** otomatik seçilir. Birden fazla JAR varsa çalıştırılacak dosyayı `jar=` ile belirtin; bağımlılık klasörleri rastgele taranmaz. Göreli yollar uygulama klasöründen çözülür; Windows yollarında da `/` kullanın. Varsayılan çalışma klasörü uygulamanın klasörüdür. Klasör dışına çıkan yollar ve bağlantılar kabul edilmez. `lib` bağımlılıklarının yüklenmesi uygulamanın manifestine veya mevcut paketleme biçimine bağlıdır.

Klasör silinirse yalnızca o klasörden yönetilen kısayol kaldırılır; elle eklenen diğer kısayollara dokunulmaz. Uygulama çalışıyorsa süreç sonlandırılmaz, kaynak kullanılamıyor olarak işaretlenir ve süreç bitince kayıt kaldırılır. Windows çalışan JAR'ın fiziksel silinmesini dosya kilidi nedeniyle engelleyebilir. Mevcut kaynağın tanımı bozuksa kayıt geçici olarak pasif tutulur; düzeltildiğinde yeniden kullanılabilir. Klasörün tümü okunamıyorsa eski liste korunur ve tekrar denenir.

JAR boyutu/değiştirilme zamanı veya tanım içeriği değiştiğinde kayıt yenilenir. Çalışan uygulamanın ayar güncellemesi süreç bitene kadar ertelenir. Favoriler korunur; arayüzden yapılan ad/JVM/argüman değişiklikleri tanım veya JAR yeniden değişene kadar geçerlidir. Kaynak klasör tamamen silinip yeniden eklendiğinde yeni kayıt sayılır. Paket taşındığında yönetilen dosya yolları yeni apps konumuna bağlanır. Düz JAR çalıştırmada apps klasörü JAR'ın yanındadır; geliştirme/test için `-Djarstarter.apps=<klasör>` kullanılabilir.

### Sistem tepsisi

Desteklenen sistemlerde uygulama açıldığında kendi ikonuyla sistem tepsisine eklenir. Pencerenin **X** düğmesi uygulamayı kapatmak yerine tepsiye gizler; çalışan JAR'lar ve süreç takibi devam eder. İkona çift tıklamak veya menüden **JAR Starter'ı aç** seçmek pencereyi geri getirir. Menüde **JVM süreçleri**, **Favoriler**, **Recent · Son eklenenler**, çalışan/başlatılan uygulama sayısı ve **Çıkış** bulunur. **Favoriler**, ada göre sıralanan en fazla 5 favoriyi gösterir. **Recent**, çalıştırma tarihine göre değil kütüphaneye eklenme sırasına göre en son eklenen 4 JAR’ı, en yeni üstte olacak şekilde gösterir. İlgili alt menüde uygulama adına tıklamak kayıtlı Java/JVM/argüman ayarlarıyla başlatır; pencereyi açmak gerekmez. Çalışan/başlatılan uygulamalar tekrar başlatılamaz; Java taraması sürerken menüden başlatma devre dışıdır. Boş menüler açıklayıcı pasif öğe gösterir. Favori, ad ve kütüphane değişiklikleri menüye yansır. JAR ekleme ana pencereden yapılır. Sayaç yalnızca bu Starter'ın yönettiği uygulamaları kapsar.

Tamamen kapatmak için tepsi menüsündeki **Çıkış** seçilir. Çalışan uygulama varsa açık kalacağına dair onay gösterilir; çıkış onların süreçlerini sonlandırmaz. Tepsi desteklenmezse veya ikon eklenemezse X düğmesi normal çıkış davranışını kullanır. Windows ikonu gizli simgeler alanında gösterebilir. Simge durumuna küçültme düğmesi normal görev çubuğu davranışını korur.

- JAR dosyalarını listeye sürükleyin veya **JAR ekle** düğmesini kullanın.
- Çift tıklama ya da Enter uygulamayı çalıştırır.
- Sağ tık → **Çalıştırma ayarları** veya ayrıntı panelindeki **Ayarlar** ile kısayol adı, Java executable yolu, JVM seçenekleri, uygulama argümanları ve çalışma klasörünü ayarlayın.
- Arama alanı uygulama adı ve dosya yolunu filtreler. Ada veya son çalıştırma zamanına göre sıralayın.
- Favoriler ve Çalışanlar bölümleriyle kütüphaneyi filtreleyin. Sağ panelde Java gereksinimi, dosya yolu ve son çalıştırma bilgisi görünür.
- **Canlı çıktı** sekmesi stdout/stderr çıktısını saniyede bir yeniler; son 128 KB gösterilir. **Log dosyası** düğmesi tam dosyayı açar. Log içeriği UTF-8 olarak yorumlanır.
- **Durdur** çalışan süreci ve o anda bilinen alt süreçlerini sonlandırır; gerekirse üç saniye sonra zorla kapatılır. Kaydedilmemiş veriler kaybolabilir.
- **Java kurulumları** bölümünde bulunan sürümleri görüntüleyin, yeniden tarayın veya `java.exe` / `java` seçerek kurulum ekleyin. Eklenen yollar kalıcı saklanır.
- Java yolu boşsa önce çalışma dizinindeki `java` klasöründen JAR için yeterli en düşük sürüm seçilir. Burada uygun sürüm yoksa diğer kurulumlar arasından yeterli en düşük sürüm seçilir. Elle seçilen Java yolu önceliklidir.
- Birden fazla kelimeli argümanları tek veya çift tırnak içine alın. Ters eğik çizgiler korunur. Shell genişletmesi ve shell kaçış kuralları uygulanmaz.
- **Kısayolu kaldır** yalnızca listedeki kaydı kaldırır.

Kısayollar kullanıcı klasöründeki `.jar-starter/shortcuts.properties` dosyasına, birleşik stdout/stderr çıktısı `.jar-starter/logs/` altına kaydedilir. Eski sürümün kısayolları doğrudan okunur. Favoriler, son çalıştırma zamanı ve son log yolu saklanır. Aynı uygulamanın eşzamanlı tekrar başlatılması engellenir. Kısayollar uygulama içindedir; işletim sistemi masaüstüne kısayol oluşturulmaz. Starter kapatıldığında başlatılan uygulamalar çalışmaya devam edebilir; yeniden açıldığında bu süreçlere bağlanılmaz. Log dosyaları otomatik temizlenmez. Ctrl+O dosya ekleme penceresini açar.

## Java sürümü tespiti

Uygulamanın çalışma dizinindeki `java` klasörü varsa en fazla beş seviye derinliğe kadar taranır. Örneğin `start.bat` ile başlatıldığında aynı dizindeki `java/bin/java.exe` ve `java/jdk-21/bin/java.exe` bulunur. Sürüm kontrolü için bulunan dosyalar `-version` ile çalıştırıldığından bu klasöre yalnızca güvendiğiniz kurulumları koyun.

Windows'ta `C:\Java` ve `C:\` altında adında `java` geçen veya `jdk` / `jre` ile başlayan klasörler de taranır. Bu klasörlerde en fazla beş seviye derindeki `bin/java.exe` dosyaları aranır; sembolik bağlantılar izlenmez ve erişilemeyen klasörler atlanır. Örneğin `C:\Java\jdk-17\bin\java.exe` veya `C:\jdk-21\bin\java.exe` bulunabilir.

Manifestte `Main-Class` aranır. Normal class dosyalarının bytecode sürümlerinden muhafazakâr bir alt sınır hesaplanır. `META-INF/versions/` altındaki isteğe bağlı multi-release sınıfları bu hesaba katılmaz. Güncel JVM, `JAVA_HOME`, `JDK_HOME`, `PATH`, kullanıcı `.jdks` klasörü, `/usr/lib/jvm` ve Windows'taki yaygın JDK klasörleri taranır. Diğer kurulumlar elle seçilebilir; Java indirilmez.

Bu analiz tam uyumluluk garantisi değildir: iç içe JAR bağımlılıkları, harici kütüphaneler, kaldırılan Java API'leri, native bağımlılıklar ve uygulamanın kendi sürüm kontrolleri ayrıca hata oluşturabilir. Hata ayrıntıları log dosyasındadır. Preview bytecode bu ilk sürümde reddedilir. Uygun sürüm bulunamazsa hata gösterilir; başka sürümlerde tekrar tekrar çalıştırma yapılmaz.

## Kapsam

Web paneli görünümünde açık temalı kütüphane, sürükle bırak, arama/sıralama, favoriler, uygulama ayrıntıları, Java yönetimi, çalıştırma ayarları, canlı log ve süreç durdurma mevcuttur. JDK indirme, konsola stdin gönderme ve işletim sistemi kısayolları henüz yoktur.


## Modern arayüz

### Windows JVM süreçleri

Sol menüdeki **JVM süreçleri**, Starter dışında başlatılanlar dahil `java.exe` ve `javaw.exe` süreçlerini gösterir. Windows PowerShell üzerinden salt okunur `Win32_Process` CIM sorgusu kullanılır; JVM'lere attach yapılmaz. Özel isimli executable içine gömülü JVM'ler bu taramanın kapsamı dışındadır.

PID, üst süreç PID'si, Java executable yolu, başlangıç zamanı, çalışma süresi, komut satırı, RAM çalışma kümesi ve toplam CPU süresi görüntülenir. RAM değeri heap değildir; CPU değeri anlık yüzde değil, başlangıçtan beri tüketilen işlemci saniyesidir. Erişim izni olmayan alanlar ayrıntıda belirtilir. Java'nın tam çalışan sürümü bu süreç verilerinden çıkarılmaz.

**Bu Starter**, **Starter ile** ve **Harici** etiketleri süreçlerin kaynağını ayırır. Starter yeniden açılırsa önceki oturumda başlatılan süreçler harici olarak görünür. Arama PID, uygulama adı, Java yolu ve komut satırını kapsar; sütun başlıkları sıralama yapar. Panel açıkken isteğe bağlı beş saniyelik yenileme vardır. Komut satırı yalnızca yerel panelde gösterilir; sorgu dosyaları silinir. Komut satırı gizli argümanlar içerebileceğinden, kopyalama kullanıcı düğmesine bağlıdır. Harici süreç durdurma veya değiştirme yapılmaz.

Mor vurgulu açık tema, ikonlu gezinme, özet sayaçları, pencere genişliğine göre sütun sayısını değiştiren uygulama kartları ve ayrı ayar diyaloğu kullanılır. Uygulama Java/Swing ile çalışır; tarayıcı veya yerel web sunucusu gerektirmez. Arama, sağ tık, sürükle bırak ve klavye kısayolları korunur.

Açık bir sürüm JAR dosyasını kilitliyorsa farklı paket adı kullanabilirsiniz:

```powershell
./build.ps1 -UiTest -OutputJar build/jar-starter-modern.jar
```

## Görünüm ve dil

Sol alttaki **Görünüm ve dil** sayfasından Türkçe/English ve Açık/Koyu tema seçilir. Değişiklikler pencere, uygulama seçimi veya çalışan süreçler yeniden oluşturulmadan anında uygulanır; tepsi menüsü de seçilen dile geçer. Tercihler kullanıcı klasöründe `.jar-starter/appearance.properties` dosyasında saklanır.

Ana ekran uygulama sayısı, arama ve uygulama kartlarıyla sınırlıdır. Özet sekmesi durum, Java ve son çalıştırmayı gösterir; dosya yolları ve JVM seçenekleri Teknik sekmesindedir. Rutin apps eşitleme metni gizlenir; sorun varsa durum satırında görünür. Klasör işlemleri tek menüde toplanır. Sıralama ve görünüm tercihleri bölüm düğmeleri, JVM otomatik yenileme özel aç/kapat anahtarı, Java seçimi ise metin alanı ve menüyle yapılır. Yerel checkbox/combobox kullanılmaz.

Çeviriler UTF-8 `src/main/resources/messages-en.tsv` dosyasındadır; kullanıcı uygulama adları ve log içerikleri çevrilmez. İşletim sisteminden dönen hata metinlerinin dili Windows'a bağlıdır.
