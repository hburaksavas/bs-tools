# Bağımlılıklar ve etki

Yön from → to, bağımlı → kullanılan nesnedir. Paket seviyesinde from OWNER.PACKAGE; rutin CALL kanıtını findingIds üzerinden koru. to yalnız çözülmüş canonical nesne kimliğidir; çözülemiyorsa null, targetExpression kaynak ifadesidir. Yerel çağrıları ve overload belirsizliğini kaybetme.

Dinamik SQL, DB link, synonym, view, trigger, job ve dolaylı çağrılarda bilinmeyenleri açıkça yaz. Bir metin içindeki nesne adını doğrulanmış bağımlılık sayma. Dependency aşamasında ilgili paket özetlerini kullan; çağrı sözleşmesi belirsizse gerçek spec/body kesitine dön.

Oracle erişimi verilmişse ortamın sürüm/yetki kapsamını kontrol ederek ALL_SOURCE, ALL_DEPENDENCIES, ALL_TAB_COLUMNS ve mevcut PL/Scope metadata export'larını kullan. ALL_IDENTIFIERS / ALL_STATEMENTS kapsamı derleme ayarları ve sürüme bağlıdır. Eksik metadata bağımlılık yokluğu demek değildir; sırf analiz için üretimde derleme veya ayar değişikliği yapma.

Etki hesabı çözümlenmiş paket kenarlarında ters yönde transitif yürür; döngüleri koru. Tablo/view değişimi için ilgili nesneye bağımlı tüm paketlerden başla. Kaynakta görünmeyen runtime bağları için sonuç eksiktir.
