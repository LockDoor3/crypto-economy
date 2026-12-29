---
navigation:
  parent: "category-realty.md"
  title: "Yerleştirmeyi yapılandırma"
  icon: "minecraft:compass"
  position: 30
---

# Yerleştirmeyi yapılandırma

<ItemImage id="minecraft:compass" scale="2" />

Şemayı taşımak, döndürmek veya aynalamak için önizleme kontrollerini kullanın. Yeni siparişlerin yerleştirme hızını ve işçilik fiyatını karşılaştırmak için **Hız ayarları** seçin. Eski siparişler kayıtlı tarifelerini korur.

| Mod | Blok/sn | Blok başına USDT |
| --- | --- | --- |
| Yavaş | 4 | 5 |
| Normal | 10 | 15 |
| Hızlı | 50 | 35 |
| Çok hızlı | 20 TPS'de toplu olarak 200 blok/sn | 75 |
| Anında | Bilerek beklemeden başlar; toplu işlem zaman bütçesine bağlı olarak sunucu tick'i başına 750'ye kadar yerleştirme | 150 |

Bir blok için yerleştirme okunu kullanın veya on blok için **Shift** basılı tutup tıklayın. Bu oyuncuyu değil şemayı taşır. Yerleştirme sınırı hâlâ geçerlidir.

## İnşa öncesi önizlemeyi okuyun

Yerleştirmeden açılan malzeme listesinin kapanması başlatıcıya değil aynı yerleştirme önizlemesine döner. Ayrılmak için yerleştirme ekranındaki **Geri**'yi kullanın.

| Sayaç | Hücrede olan |
| --- | --- |
| Yerleştir | Dünyaya yeni blok konur. Değiştirmeler dahil. |
| Kaldır | Eski blok temizlenir ve hücre boş kalır. |
| Değiştir | Eski blok yenisiyle değiştirilir. Zaten **Yerleştir** içinde sayılır; tekrar eklemeyin. |

Etrafa bakmak için orta fare tuşunu basılı tutup alışılmış hareket ve zıplama tuşlarını kullanın. Oyuncuyu hareket ettirmek şemayı taşımaz. Böyle hareket ettiyseniz **Geri** bilgisayarı yeniden açmak yerine önizlemeyi kapatır. 500 blokluk önizleme alanını terk etmek de kapatır. Bu, izin verilen inşa yarıçapını genişletmez.

## Değiştirme modları

**Blokları değiştir** yalnızca şemanın bir şey yerleştirdiği mevcut blokları değiştirir. **Tamamen değiştir** açıkça hava olarak kayıtlı hücreleri de temizleyebilir. Yapı `.nbt` dosyasından atlanmış hücre açık hava değildir. Gizli malzeme ve yok sayılan bloklar da havaya dönüştürülmez.

İki değiştirme seçeneği de blokları yok edebilir. Tam değiştirmeyi onaylamadan ayrı incelemeyi okuyun. Depolanmış verili bloklar ve korunan konumlar yine kontrol edilir. İki seçenek de ancak sunucu eşya, ganimet tablosu, özel ad, kilit veya başka saklı veri olmadığını kontrol edince sade, boş tek sandık veya fıçıyı kaldırmaya izin verir. İki yarısı onaylanmış plana dahil ve sunucu izin veriyorsa kullanılmayan vanilla yataklar kaldırılabilir. Sade büyü masaları, yapılandırılmamış fenerler, çanlar ve gün ışığı algılayıcıları korunan verileri yoksa ve kullanılmıyorsa uygundur. Çift sandıklar ve onaylanmamış blok varlıkları korumalı kalır. Kontrol kaldırmadan önce tekrarlanır; korunan konumlar korunur.

[Bina sipariş etme](realty.md) · [Rehber dizini](index.md)

