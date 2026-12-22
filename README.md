# bs-tools

Birden fazla bağımsız Java projesi için ortak GitHub deposu. Her proje kendi klasöründedir, ayrı derlenir ve kendi README'sine sahiptir.

| Proje | Açıklama |
| --- | --- |
| [jar-starter](jar-starter) | Taşınabilir Java runtime ile JAR başlatıcı; apps eşitleme, sistem tepsisi, JVM paneli ve TR/EN tema desteği |
| [mirage](mirage) | Oracle üzerinden yönetilen JSON mock motoru; bean metotları, gelen HTTP istekleri ve Feign çağrıları |
| [mirage-manager](mirage-manager) | Mirage kurallarını yöneten Swing masaüstü uygulaması |
| [spring-batch-parallel-starter](spring-batch-parallel-starter) | Java 17 / Spring Boot 4.1.1 için annotation ile anahtar bazında paralel step çalıştırma |

Swagger UI Studio kendi deposundadır: [hburaksavas/swagger-ui-studio](https://github.com/hburaksavas/swagger-ui-studio).

## Derleme

```bash
git clone https://github.com/hburaksavas/bs-tools.git
```

JDK 17+ gerekir. Komutları projenin kendi klasöründe çalıştırın:

| Proje | Linux/macOS | Windows PowerShell |
| --- | --- | --- |
| `jar-starter` | — | `./build.ps1` |
| `mirage` | `./mvnw install` | `.\mvnw.cmd install` |
| `mirage-manager` | `./mvnw verify` | `.\mvnw.cmd verify` |
| `spring-batch-parallel-starter` | `./mvnw verify` | `.\mvnw.cmd verify` |

`mirage-manager`, `mirage`'ı yerel Maven deposundan alır; önce `mirage` klasöründe `install` çalıştırın. JAR Starter'ın taşınabilir paketi ve arayüz testi için [kendi README'sine](jar-starter/README.md) bakın.

## Geliştirme

- Kalıcı tek branch `main`'dir. Değişiklikleri kısa ömürlü branch'lerde yapıp PR ile birleştirin.
- Her projenin workflow'u `.github/workflows/` altındadır ve yalnızca o projenin dosyaları değişince çalışır. `mirage` ve `mirage-manager` birlikte doğrulanır.
- Sürüm tag'leri `<proje>-v<sürüm>` biçimindedir; örneğin `mirage-v0.1.0`.
