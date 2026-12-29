---
navigation:
  parent: "category-realty.md"
  title: "İnşaat hataları"
  icon: "minecraft:barrier"
  position: 40
---

# İnşaat hataları

<ItemImage id="minecraft:barrier" scale="2" />

**Dosya eksik veya okunamıyor:** mevcut örneğin şema klasörünü açın, paketi çıkarın, biçimi kontrol edin ve yenileyin. Aşırı büyük dosya veya şema okuma sırasında reddedilebilir.

**Alan engelli:** önizlemeyi izin verilen yarıçap ve dünya sınırı içindeki oluşturulmuş, yüklenmiş araziye taşıyın. Önizleme oyuncunuzla kesişiyorsa çekilin. Mod inşa öncesi dolu konumları, korunan blokları ve depolamayı kontrol eder.

**Malzemeler veya para:** araştırılmamış mağaza malzemeleri eksik görünür ancak siparişi engellemez. Yerleştirmelerine devam etmek için araştırın. Uygun fiyatsız bloklarda eşleşen eşyayı sağlayın veya malzemeyi gizleyin. Tahmin değiştiyse yeniden açın veya yenileyin ve onay öncesi yeni toplamı kontrol edin. Başka etkin iş de yenisini engelleyebilir.

**Boyut sınırları:** varsayılan 5.000.000 blok değişikliği, 10.000.000 incelenen alan hücresi ve hava dahil 5.000.000 içe aktarılan hücredir. Sunucu ayarları 250.000.000 / 500.000.000 / 50.000.000'a çıkarabilir. Sıkıştırılmış dosya ve çözülmüş NBT varsayılan 16 / 256 MiB olup 1.024 / 16.384 MiB'a çıkarılabilir. Etkin sınırlar JVM öbeğine bağlıdır. Satın alma noktasından yerleştirme erişimi yine en fazla 500 bloktur.

**İnşaat bekliyor:** elle duraklatma, oyuncu varlığı ve yüklenmiş chunk'lar için **Yapılarım**'ı kontrol edin. **Malzeme bekleniyor**'a tıklayın veya etkin siparişten **Eksik malzemeler**'i açın. Normal eşleşen eşyalarla rezerve / gerekli miktarı doldurmak için **Envanterden al** kullanın veya eksik miktar olmadan açıkça devam edin. Eşyaları taşımak tek başına rezervi doldurmaz; mod onları otomatik almaz.

**Engelli veya stok bekliyor:** beklenmeyen blok ilgili yerleştirmeyi iade etmeden veya tüketmeden etkin siparişi duraklatır. Devam etmek için onaylanmış alanı geri yükleyin veya açıkça iptal edin. Sipariş sahibi yayın değil özel oyun içi sohbet bildirimi alır. Başarılı tamamlama, sohbet tamamlama mesajı olmadan yapı adı ve maliyetini sesiyle gösterir.

**Kurtarma gerekli:** geri yüklenen malzeme veya yerleştirme kaydı doğrulanamazsa sipariş dünyanın tek etkin inşa yuvasındaki yerini korur. Blok yerleştirmeye devam etmez veya otomatik iade vermez. Bu elle duraklatma değildir: ikinci sipariş vermeyin veya ilkini silmeyin. Dünya yedeğini yönetici için koruyun.

**Sunucuda kapalı:** kullanılamayan Emlak düğmesi bakiye sorununu değil sunucu ayarını gösterir. Operatör `/crypto_economy settings realty` ile kontrol edebilir; değiştirmek için `on` veya `off` ekleyin. Erişimi kapatmak kabul edilen siparişleri iptal etmez. Eşleşen istemci ve sunucu JAR'ları ile Emlak'ın açılması sınırlandırılmış standart geometri aracılığıyla yerel şema aktarımına izin verir; sunucu izinleri ve sınırları geçerlidir.

## Duraklatma bildirimini okuyun

Özel sohbet bildirimi genel “yolda blok var” durumundan daha kesin nedeni gösterir. Canlı engel adını/türünü, gerçek koordinatlarını ve hedef blok koordinatlarını içerir; varlığı kenara çekin. Eksik destek bildirimi takılı eşyayı ve gereken destek konumunu belirtir. Destek başka planlı yerleştirmeyse inşaat mevcut ödenmiş başlangıcı değiştirmeden ödenmemiş bağımlılıkları önce sıralar. Destek kendi yerleştirmesi bitince eksikse ilgisiz blokları kırmak yerine plan izin verdiğinde geri yükleyin. Döngülü veya araştırılmamış destek yeni ücret olmadan duraklatılır. Akan su/lav temizleme gerektirmez; gerçek kaynaklar, korunan içerik ve değişmiş onaylı hücreler korunur. Mod derlemesini değiştirmeden dünya yedeği alın: etkin sipariş yeni bağımlılık sırası kontrol noktası kaydedebilir ve önceki derleme bunu anlayamayabilir. Mesajın sıklığı sınırlıdır; duraklatılmış iş kontrol noktasını ve rezerve parasını korur. Doğrulamayı aşmak için blokları zorla kaldırmayın veya kontrol noktasını atmayın.

Eski siparişte su kaynağı yerleştirmesi yapışkan piston yanındaki magma veya ruh kumuyla engellenirse mekanizma kendi bloğunu gelecekteki su sütununa itmiş olabilir. Bloğu körlemesine kaldırmayın: asansörün ödenmiş parçası olabilir. Yeni siparişler yeni kurdukları pistonları erteler, kabul edilen eski siparişleri geriye dönük değiştirmez. Doğrulanamayan piston yerleştirme günlüğü blok sahipliğini tahmin etmek yerine yeni siparişi duraklatır.

[Bina sipariş etme](realty.md) · [Rehber dizini](index.md)

