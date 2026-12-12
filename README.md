# bs-tools

Birden fazla bağımsız Java projesi için ortak GitHub deposu.

| Proje | Açıklama | Kaynak |
| --- | --- | --- |
| [spring-batch-parallel-starter](spring-batch-parallel-starter) | Java 17 / Spring Boot 4.1.1 için annotation ile anahtar bazında paralel step çalıştırma | [Proje branch'i](https://github.com/hburaksavas/bs-tools/tree/project/spring-batch-parallel-starter) |
| [jar-starter](jar-starter) | Taşınabilir Java runtime ile JAR başlatıcı; apps eşitleme, sistem tepsisi, JVM paneli ve TR/EN tema desteği | [Proje branch'i](https://github.com/hburaksavas/bs-tools/tree/project/jar-starter) |
| [swagger-ui-studio](swagger-ui-studio) | Swagger ile ortak auth/tema kullanan dashboard, sekmeli istek editörü ve Spring Boot starter | [Proje branch'i](https://github.com/hburaksavas/bs-tools/tree/project/swagger-ui-studio) · [0.3.26 sürümü](https://github.com/hburaksavas/bs-tools/releases/tag/swagger-ui-studio-v0.3.26) |

## Kurulum ve doğrulama

```bash
git clone --recurse-submodules https://github.com/hburaksavas/bs-tools.git
cd bs-tools
```

Mevcut bir checkout'ta alt modülleri almak veya üst deponun işaret ettiği commit'lere güncellemek için `git submodule update --init --recursive` çalıştırın.

Her proje için komutları kendi klasöründen çalıştırın. CI, Java 17 ve Swagger UI Studio'nun JavaScript kontrolleri için Node.js 24 kullanır.

| Proje | Linux/macOS | Windows PowerShell |
| --- | --- | --- |
| `spring-batch-parallel-starter` | `./mvnw verify` | `.\mvnw.cmd verify` |
| `jar-starter` | — | `./build.ps1` |
| `swagger-ui-studio` | `./mvnw verify` | `.\mvnw.cmd verify` |

JAR Starter'ı derlemek için JDK 17+ ve PowerShell gerekir; Maven gerekmez. `./build.ps1` testleri de çalıştırır. Derleme sonrasında `java -jar build/jar-starter.jar` ile uygulamayı başlatın. Gerçek pencereyi açan entegrasyon testi için `./build.ps1 -UiTest` çalıştırın.

Java kurulumu gerektirmeyen taşınabilir Windows paketini `./package-portable.ps1 -UiTest` ile oluşturun. Betik, JDK'nın `jlink` aracıyla runtime üretir; çıktı `build/releases/JarStarter-<zaman>/` klasörü ve aynı isimli ZIP dosyasıdır. ZIP'in tamamını çıkarıp `start.bat` dosyasını çalıştırın. Paket, üretildiği JDK'nın Windows mimarisini ve sürümünü taşır; diğer işletim sistemleri veya farklı mimariler için ayrı paket gerekir.

Swagger UI Studio'nun JavaScript kontrolleri için aynı proje klasöründe sırasıyla `npm ci`, `npm run check` ve `npm test` çalıştırın. PowerShell'de gerekirse `npm` yerine `npm.cmd` kullanın.

## Alt modülde geliştirme

Her proje ayrı Git çalışma ağacı ve kendi `git status` durumuna sahiptir. Aynı GitHub deposunda `project/<proje-adı>` branch'inde tutulur; `main` altında submodule olarak listelenir. GitHub'da proje klasörü ilgili commit'e bağlantı verir.

Bir proje üzerinde çalışmadan önce kendi klasöründe ilgili branch'e geçin. Örneğin, Swagger UI Studio için `git switch project/swagger-ui-studio` çalıştırın. Proje commit'ini uzak depoya gönderdikten sonra güncellenen alt modül referansını üst depoda ayrıca commit edip gönderin.
