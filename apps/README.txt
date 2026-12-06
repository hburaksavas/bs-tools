Her uygulamayi kendi alt klasorune koyun. Starter bu klasoru 5 saniyede bir tarar.

apps/rapor/app.properties
apps/rapor/rapor.jar
apps/rapor/config/settings.yml

Ornek app.properties (UTF-8):
name=Rapor Araci
jar=rapor.jar
workingDirectory=.
jvmArgs=-Xmx512m
args=--config config/settings.yml

app.properties yoksa alt klasorun dogrudan icindeki tek JAR otomatik bulunur.
Birden fazla JAR varsa jar=... ile calistirilacak dosyayi secin.
Goreli yollarda / kullanin. Yeni uygulamalar otomatik CALISTIRILMAZ.
