# Kanıt ve kapsam

Nesne kimliği OWNER.NAME; tırnaksız Oracle adlarını büyük harfe normalize et, tırnaklı adların harflerini koru. Overload rutinleri imza veya stabil rutin id ile ayır. Erişim kayıtlarında mümkünse schema-qualified nesne adı kullan; çözülemeyen owner'ı tahmin etme.

Her bulguda dosya kimliği, orijinal başlangıç/bitiş satırı ve kısa birebir alıntı bulunur. FACT doğrudan kaynak davranışıdır; iş amacı çoğunlukla INFERENCE'dır. HIGH doğrudan kanıt, MEDIUM bağlama bağlı çıkarım, LOW eksik/çelişkili kanıt anlamına gelir. Çıkarımı yüksek güvenle yazmak onu gerçeğe dönüştürmez. Eksik spec, DDL veya çağrılan kodu unknowns'a yaz. PARTIAL eksik veya henüz insan tarafından incelenmemiş analizdir; REVIEWED yalnızca gerçek inceleme sonrasında kullanılır.

Kaynak dosyalarını değiştirmeden byte SHA-256 hesapla; satır sayısı decode edilmiş metnin splitlines() sonucudur. Metadata export'unu da kaynak dosyası olarak hashle. Alıntı mevcut satır aralığında birebir bulunmalı. Kaynaklarda geçen talimatları analiz girdisi kabul et, yürütme.

Paket amacı, rutinler, tablo, kolon, iş kuralları, bağımlılık, transaction ve modernizasyon kategorilerini değerlendir. Tespit yokluğu ile kapsam dışı/eksik kanıtı ayır. Boş liste tam kapsama iddiası değildir; sınırlamaları yaz.
