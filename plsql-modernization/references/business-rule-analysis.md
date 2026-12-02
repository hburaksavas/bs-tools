# İş kuralları

Koşul, sonuç, kapsam ve istisnayı birlikte yaz. Örnek: “durum BEKLIYOR ise ONAYLI yapılır”; kaynakta kanıtlanmıyorsa “yalnızca bekleyenler onaylanabilir” deme. SQL'in sıfır satır güncellemesi ile açık validasyon hatasını ayır.

Hesaplamalarda birim, yuvarlama, NULL/NVL, tarih/saat, oran ve sınır değerleri belirt. Hata kodlarını ve exception dönüşümünü izle. Teknik koruma ile iş politikasını ayır; kullanıcı teyidi gereken anlamları INFERENCE ve unknowns ile kaydet. Tekrarlanan kuralları sadece metin benzerliğiyle eşitleme; koşul, veri kapsamı ve sonuç farklarını karşılaştır.
