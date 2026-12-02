# PL/SQL Modernization MVP

Paket bazlı, kanıta dayalı analiz skill'i ve JSON analizlerinden merkezi envanter oluşturan Python aracı. Parser, Oracle bağlantısı veya otomatik Java dönüşümü içermez. Belgeler Türkçe, JSON alan adları İngilizcedir. `examples/` altındaki üç bağımlı paket sentetiktir; eksik spec/DDL nedeniyle derlenebilir bir Oracle uygulaması veya eksiksiz analiz değildir.

Ara adım çıktıları (paket analizi, bağımlılık, dönüşüm ve merkezi envanter) JSON içerikli `.txt` dosyaları olarak saklanır. Örneğin `APP.PKG_CREDIT.txt`, `dependencies.txt`, `migration.txt` ve `inventory.txt`. Şema tanımları da `schemas/*.schema.txt` olarak saklanır; insan raporları Markdown kullanır. Envanter girdisi yalnız paket analizi `.txt` dosyalarını içermelidir.

## Başlatma

PowerShell, bu klasörde:

```powershell
python -m venv .venv
.\.venv\Scripts\python -m pip install -r requirements.txt
.\.venv\Scripts\python scripts/inventory.py validate --input examples/packages --source-root examples/sources
.\.venv\Scripts\python scripts/inventory.py build --input examples/packages --source-root examples/sources --output examples/inventory.txt
.\.venv\Scripts\python scripts/inventory.py affected --inventory examples/inventory.txt --package DEMO.PKG_AUDIT
```

Son komut AUDIT, CREDIT ve ORDER paketlerini yeniden inceleme adayı olarak listeler. Linux/macOS için `.venv/bin/python` kullanın.

Skill bu klasörde tutulur; global Codex kurulumu yapılmaz. Başka bir oturumda `SKILL.md` dosyasını açıkça referans gösterin. Otomatik keşif gerekiyorsa bu klasörü Codex skill dizinine kurabilirsiniz; kurulum çalışma envanterini de taşıyacağı için gerçek kaynak/çıktı yollarını ayrıca belirtin.

## Gerçek paket analizi

1. Spec/body ve ilgili DDL dosyalarını `sources/` altına koyun; gizli verileri ve bağlantı sırlarını eklemeyin. UTF-8 kaynak kullanın; farklı encoding varsa dönüştürülmüş dosyayı analiz edip onun hash'ini kaydedin.
2. Skill'e örneğin şunu söyleyin: “Bu klasördeki SKILL.md yönergelerini uygula. sources altındaki APP.PKG_CREDIT spec/body ve ilgili DDL'leri local kapsamda analiz et; sonucu analysis/packages/APP.PKG_CREDIT.txt ve insan raporu olarak kaydet. Eksik bağımlılıkları belirt.”
3. `schemas/package-analysis.schema.txt` sözleşmesini kullanın. Kaynak path değerleri `--source-root` dizinine göre göreli olmalıdır. Kimlikler paket içinde benzersiz, bulgu referansları çözülebilir olmalıdır. `routine` alanı rutin adına değil `routines[].id` değerine referanstır.
4. Doğrulayın ve gerçek envanteri üretin:

```powershell
.\.venv\Scripts\python scripts/inventory.py validate --source-root sources
.\.venv\Scripts\python scripts/inventory.py build --source-root sources
.\.venv\Scripts\python scripts/inventory.py affected --package APP.PKG_CREDIT
```

`analysis/inventory.txt` başlangıçta boştur. Araç her build işleminde girdi klasöründeki tüm `.txt` uzantılı JSON dosyalarından envanteri yeniden oluşturur; aynı paket için yalnız güncel bir `.txt` dosyası tutun. Hatalı girdide çıktı yazılmaz. Gerçek ve sentetik örnekler varsayılan olarak karışmaz. Kaynak kontrolü verilmezse yalnız şema ve iç referanslar denetlenir, bu sınırlama envantere kaydedilir.

`packages` tam analizleri, `accesses` tablo/kolon bulgularını, `dependencies` yönlü nesne ilişkilerini korur. Örneğin `accesses` içinde `object == "APP.CREDIT"` ve `column == "STATUS"` filtreleyerek kullanımları sorgulayabilirsiniz. AI güven seviyeleri araç tarafından doğrulanmış doğruluk puanı değildir.

Kaynak değiştiğinde önce eski envanterden etki adaylarını alın, değişen paketi analiz edin, yeni envanteri üretin ve eski/yeni etki kümelerinin birleşimini inceleyin. Çözülemeyen/dinamik ilişkiler için ek inceleme gerekir. Araç otomatik değişiklik izleme veya yeniden analiz yapmaz.

## Dönüşüm çıktısı

Global analizde `templates/` ve `schemas/migration.schema.txt` kullanın. Migration dosyası envanter aracının girdisi değildir. `inventorySha256` için üretilmiş envanter dosyasının SHA-256 değerini kullanın; `findingRefs` değerlerini bu envantere karşı gözden geçirin. Şemalar Draft 2020-12'dir; migration şeması alan yapısını denetler, mimari önerinin doğruluğunu veya paketler arası referansları tek başına doğrulamaz.

İlk kalite kontrolünde her kategoriden kaynak örneği, dinamik SQL/eksik DDL belirsizlikleri, FACT/INFERENCE ayrımı ve transaction sınırları insan tarafından incelenmelidir. Gerçek paketler gelmeden analiz kalitesi veya servis sınırları doğrulanmış sayılmaz.

## Araç kontrolleri

```powershell
.\.venv\Scripts\python -m unittest discover -s tests -v
```
