---
name: plsql-modernization
description: PL/SQL paketlerini kanıta dayalı teknik ve işlevsel olarak analiz eder, paketler arası merkezi envanter ve Java/Spring Boot/Oracle dönüşüm değerlendirmesi üretir. Paket kaynakları veya mevcut analizler üzerinde keşif, iş kuralı çıkarımı ve dönüşüm planlaması için kullanılır.
---

# PL/SQL modernizasyon analizi

Çalışma kökü bu klasördür. Kaynakları `sources/`, gerçek çıktıları `analysis/packages/` altında tut; kullanıcı farklı bir konum verirse onu kullan. `examples/` sentetiktir ve gerçek envantere katılmaz. Kaynak veya Oracle erişimi yoksa bunları varmış gibi analiz etme.

Ara adım JSON çıktılarını kısıtlamalar nedeniyle daima `.txt` uzantısıyla kaydet: paket analizi, ayrı bağımlılık çıktısı, dönüşüm kararları ve merkezi envanter buna dahildir. İçerik geçerli JSON kalır. Şema dosyaları da `.schema.txt` uzantısıyla saklanır; insan raporları `.md` kullanır. `.json` uzantılı dosya üretme. Paket girdi klasörüne yalnız paket analizi `.txt` dosyalarını koy.

## İş akışı

1. Kapsamı belirle: owner, paket specification/body, DDL, kaynak sürümü. [Analiz kurallarını](references/analysis-rules.md) oku. Her dosyanın SHA-256 değerini kaydet; orijinal satır numaralarını koru.
2. **Local:** Tek paket ve ilgili DDL ile çalış. Amaç, rutinler/parametreler, tablo/kolon erişimleri, iş kuralları, bağımlılıklar, transaction davranışları ve modernizasyon adaylarını çıkar. [Tablo/kolon](references/table-column-analysis.md), [iş kuralı](references/business-rule-analysis.md), [transaction](references/transaction-analysis.md) rehberlerini ihtiyaç duydukça oku.
3. Önce [package-analysis.schema.txt](schemas/package-analysis.schema.txt) uyumlu JSON üret; paket çıktısını `analysis/packages/OWNER.PACKAGE.txt` olarak kaydet. Her bulguyu FACT veya INFERENCE olarak işaretle; kaynak kanıtı, güven ve belirsizlik ekle. Düşük güvenli yorumları gerçek olarak sunma. Kaynak bulunmayan sonuçları bulgu yerine `unknowns` içine yaz. Sonra [paket raporunu](templates/package-report.md) üret.
4. **Dependency:** [Bağımlılık rehberine](references/dependency-analysis.md) göre yalnızca ilgili paketlerin analizlerini, gerektiğinde kaynak kesitlerini yükle. Çözülemeyen çağrıları koru. Paket JSON içindeki bağımlılıkları dependency şemasına göre yaz.
5. **Global:** `scripts/inventory.py build` ile analizleri birleştir. Ortak tablolar, kolon kullanımları, bağımlılıklar, veri sahipliği adayları ve tekrarlanan kuralları değerlendir. Tüm kaynak kodlarını aynı context'e yükleme. [Tablo envanteri şablonunu](templates/table-inventory.md) kullan.
6. [Modernizasyon rehberini](references/modernization-rules.md) okuyup global kanıttan [migration.schema.txt](schemas/migration.schema.txt) uyumlu karar adayları ve [dönüşüm raporu](templates/migration-report.md) üret. Tek paket üzerinden kesin servis sınırı belirleme.

## Doğrulama ve güncelleme

Komutlar ve çıktı yolları [kullanım belgesinde](README.md). JSON doğrulanmadan envantere alma. Gerçek kaynak dosyaları erişilebiliyorsa hash kontrolünü kullan. Şema doğrulaması semantik doğruluğu kanıtlamaz; örneklem kaynak incelemesi yap.

Bir kaynak değiştiğinde paketi yeniden analiz et. `inventory.py affected --package OWNER.PACKAGE` ters bağımlılık kapanımını verir; bu liste yeniden inceleme adayıdır. Dinamik/çözülemeyen bağımlılıklar varsa etki listesinin eksik olabileceğini belirt. Yeniden analiz tamamlanmadan önceki raporları güncel kabul etme. Farklı kaynak sürümlerinin birleştiği envanter bir veritabanı snapshot'ı değildir.

MVP statik parser içermez: kaynakta elle/AI ile görülen tespitlerin yöntemini `SOURCE_REVIEW` olarak yaz. Oracle metadata ve ileride parser çıktısı eklenebilir; AI tespitlerini deterministik parser sonucu diye etiketleme. Veritabanına bağlanma, DDL değiştirme veya kod taşıma bu skill'in varsayılan eylemi değildir.
