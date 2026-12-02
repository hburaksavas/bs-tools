# Transaction davranışı

COMMIT, ROLLBACK, SAVEPOINT, autonomous transaction, SELECT FOR UPDATE, NOWAIT/SKIP LOCKED ve exception akışlarını kaynak satırlarıyla kaydet. DDL'nin örtük commit etkisini, dinamik DDL olasılığını ve çağrılan rutinlerin sınırlarını incele. WHEN OTHERS içinde hata yutma, RAISE/RAISE_APPLICATION_ERROR, OUT parametreli hata sözleşmeleri ve dış çağıranın transaction sahipliğini belirt.

Commit görünmemesi transaction olmadığı anlamına gelmez. İç içe çağrılar, trigger, DB link ve kısmi başarı/batch davranışları bilinmiyorsa açık bırak. Spring @Transactional birebir eşdeğer kabul edilmez: checked exception rollback kuralları, propagation, isolation, self-invocation ve bağlantı kapsamı dönüşüm testlerinde değerlendirilir.
