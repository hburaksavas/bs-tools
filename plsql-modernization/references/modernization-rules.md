# Dönüşüm kararı

Kararları paket analizinden ayrı migration dosyasında sakla. findingRefs gerçek envanter bulgularını göstermeli; inventorySha256 kullanılan envanter dosyasının byte hash'idir. Kararlar başlangıçta PROPOSED olur; ACCEPTED yalnız kullanıcının veya belgelenmiş karar sahibinin kararıyla verilir.

Package → domain/application service, procedure → use case, function → hesaplama/domain mantığı, cursor → repository/pagination/batch, exception → domain exception, job → scheduler/batch ve DB link → entegrasyon yalnız aday eşlemelerdir. Global değişkenlerde session state, connection pooling ve eşzamanlılığı değerlendir. Dinamik SQL'de bind parametreleri ve identifier üretimini ayrı incele.

Java/Spring Boot, Oracle ve hibrit alternatiflerini karşılaştır. Veri yoğunluğu, round-trip, toplu DML, tutarlılık ve lock maliyeti nedeniyle Oracle'da kalmayı geçerli seçenek say. Servis sınırlarını global veri sahipliği, iş akışı ve transaction bütünlüğüyle değerlendir; paket başına microservice önerme. Dağıtık transaction ve eventual consistency iş gereksinimleri doğrulanmadan seçilmez.

Her öneri için risk, önkoşul ve doğrulama yaz: davranış eşdeğerliği, NULL/tarih/yuvarlama, rollback, concurrency, temsilî hacimde performans ve hata sözleşmeleri. Dalga sırası, geri dönüş stratejisi ve açık kararlar raporda yer alır. Kod üretimi/taşıma bu analizden ayrı bir görevdir.
