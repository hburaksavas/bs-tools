# Tema fikirleri

13 Kasım 2026. Bu dosya tasarım fikirlerinin kaydıdır. Listelenen temalar 0.3.0 sürümünde uygulandı; güncel kullanım için THEMES.md dosyasına bakın.

Her tema renk paleti, arka plan hareketi ve küçük etkileşimleri birlikte tanımlar. Studio ve Swagger aynı seçimi kullanır. Hareketler tıklamaları engellemez; reduced-motion tercihinde kapanır. Kod ve yanıt alanlarının okunabilirliği korunur.

## İlk öneriler

| Tema | Palet | Efekt |
| --- | --- | --- |
| Rainy Night | Koyu mavi, buz mavisi | İnce yağmur ve hafif cam damlaları |
| Aurora | Gece laciverti, yeşil ve mor | Yavaş hareket eden kuzey ışıkları |
| Sakura | Krem, pastel pembe | Süzülen kiraz çiçeği yaprakları |
| Ember | Kömür, bakır ve turuncu | Yükselen köz parçacıkları |
| Ocean | Derin mavi, turkuaz | Hafif ışık dalgaları ve kabarcıklar |
| Cyberpunk | Siyah, neon pembe ve cyan | İnce ışık çizgileri ve neon vurgular |
| Terminal | Siyah, fosfor yeşili | Hafif tarama çizgileri ve imleç |
| Blueprint | Teknik mavi, beyaz | Izgara ve endpoint açılışında çizim animasyonu |

İlk öncelikler Aurora, Rainy Night ve Sakura idi; tüm liste artık tema kataloğundadır.

## Yeni öneriler

| Tema | Palet | Efekt |
| --- | --- | --- |
| Eclipse | Grafit, altın | Arka planda yavaş kayan tutulma halesi |
| Paper & Ink | Kırık beyaz, mürekkep laciverti | İnce kâğıt dokusu; yanıt geldiğinde mürekkep yayılması |
| Observatory | Gece mavisi, gümüş | Takımyıldız bağlantıları ve seyrek kayan yıldız |
| Autumn | Krem, kehribar, bordo | Yavaşça dönen sonbahar yaprakları |
| Monsoon | Antrasit, petrol yeşili | Pencereden süzülen yağmur izleri ve su halkaları |
| Circuit | Koyu petrol, elektrik mavisi | Devre yollarında ilerleyen ışık darbeleri |
| Sandstorm | Kum, terracotta, koyu kahve | Kenarlarda hafif kum/toz akışı |
| Bioluminescence | Derin petrol, mint | Yavaşça beliren ateş böceği benzeri ışıklar |
| Infrared | Siyah, mercan, sıcak sarı | İstek süresince nabız gibi yayılan ısı halkası |
| Zen | Taş grisi, bambu yeşili | Çok hafif sis; başarılı yanıtta tek su halkası |

## İstek yaşam döngüsü etkileşimleri

- Başarı: kısa ışık yayılması veya temaya uygun tek halka.
- Bekleme: hareketli kenarlık veya devre hattında ilerleyen darbe.
- Hata: kısa renk vurgusu; metin ve durum kodu her zaman görünür.
- İptal: hareketin yumuşak biçimde sönmesi.

Yanıp sönen ışık, yoğun glitch ve sürekli metin üstü animasyondan kaçınılır. Animasyonlar yalnız renkle anlam taşımaz; durum etiketi ve klavye odağı korunur.

## Mevcut temalarda hareket önerileri · 12 Aralık 2026

Ocean uygulandı. 14 parçacığın 10'u yüzey yansıması, 4'ü kabarcık. Büyük kabarcıklar daha hızlı yükselir ve daha geniş bir yay çizer. Hareket ekranın alt yarısında kalır.

| Öncelik | Tema | Öneri | Görsel kontrol |
| --- | --- | --- | --- |
| 1 | Sakura ve Autumn | Yapraklara ortak bir rüzgâr ekle. Her 18 saniyede 3 saniye boyunca yatay sürüklenmeyi artır. Yakındaki yapraklar daha fazla savrulsun. | Yapraklar birlikte yön değiştirirken bağımsız dönüşlerini korumalı. |
| 2 | Bosphorus | Martıları üçlü gruplara ayır. Her grubun lideri süzülmeye geçtiğinde diğerleri 200–400 ms arayla kanat çırpmayı bıraksın. | Kuşlar aynı rotayı izlerken üst üste binmemeli. |
| 3 | Winter | Büyük kar tanelerine yavaş dönüş ekle. Küçük noktaların hareketini koru. | Dönüş döngüsü tamamlandığında açı sıçramamalı. |

Her öneriyi mevcut parçacık sayısıyla dene. Swagger ve Studio'da uzun bir JSON yanıtı açıkken okunabilirliği kontrol et. Hareket azaltma tercihi açılınca sahne kalkmalı ve tema değişince önceki animasyonlar durmalı.
## Uygulanan hareketler · 12 Aralık 2026

- Ocean’da 14 parçacığın 10'u yüzey yansıması, 4'ü kabarcık. Kabarcıklar ekranın alt yarısında yükselir.
- Sakura ve Autumn’da rüzgâr 18 saniyede bir güçlenir ve 3 saniyede zirveye ulaşır. Autumn’da yakındaki yapraklar uzaktakilere göre daha fazla savrulur.
- Bosphorus’ta üçer martı aynı rotayı izler. Gruptaki her martı bir öncekinden 300 ms sonra süzülmeye geçer.
- Winter’da 42 kar tanesinden kristal biçimindeki 8 tanesi kendi ekseninde döner. Bir tur 12–32 saniye sürer.
