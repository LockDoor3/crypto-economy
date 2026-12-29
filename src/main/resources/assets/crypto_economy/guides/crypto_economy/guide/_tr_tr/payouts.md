---
navigation:
  parent: "category-mining.md"
  title: "Madencilik ödemeleri"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Madencilik ödemeleri

<ItemImage id="minecraft:gold_nugget" scale="2" />

Madenci seçili bir coin'i seçilen alıcı için üretir. Kazılan coin otomatik USDT'ye satılmaz.

Her kopyalanan madenci kendi madencilik kimliğini alır. Kopyalanan ödenmemiş iş tekrar sayılmaz; donanım, aşınma ve ayarlar korunur. Normal blok taşıması, sunucu kaydıyla eşleşirse özgün tamamlanmamış dönemi korur.

## Ödeme ekranını oku

| Tutar | Anlam |
| --- | --- |
| Üretilen | Oluşturulan toplam coin |
| Ödenen | Alıcıya aktarılmış |
| Üretilen − ödenen | Hâlâ alacak bekleyen tutar |

## Bakiye değişmiyorsa

1. Makinede seçili coin ve alıcıyı kontrol edin. Dizüstünde Madencilik Ödemeleri'nde aynı coin'e bakın.
2. Tam madencilik penceresi bekleyin: 1.200 çalışan oyun tick'i 20 TPS'de yaklaşık bir dakikadır. Duraklatılmış veya yavaş dünya gerçek zamanda daha uzun sürer.
3. Üretilen ve ödeneni karşılaştırın, sonra USDT bakiyesini değil coin bakiyesini kontrol edin. USDT almak için coin'i Spot'ta satın.

**Üretilen**, **Ödenen**'den fazlaysa bazı coin'ler hâlâ açık madencilik penceresine ait olabilir. Tamamlanmış pencereyi alacak olarak kaydetme başarısız olursa madenci ödenmemiş krediyi 600 dünya tick'i (20 TPS'de yaklaşık 30 saniye) sonra başka deneme için kuyruğa alır. Kuyruktaki tutarı harcanabilir saymak yerine aynı alıcının [işlem geçmişini](exchange_history.md) kontrol edin.

## Sunucu madencilik ayarları

**Sunucu ayarları → Madencilik**'te ödeme çarpanı varsayılan 1× olup 0,1× ile 100× arasında olabilir. Tüm madencilerin yeni biriktirdiği coin'leri etkiler, enerji tüketimini, aşınmayı, hız veya verimlilik yükseltmelerini ve önceden birikmiş üretimi etkilemez. Madenciliği devre dışı bırakmak birikimi, FE kullanımını ve aşınmayı durdurur, yeni ekipman işlemleri ve araştırmalarını engeller. Yeniden etkinleştirme takılı parçaları, önceki araştırmaları ve bekleyen kredileri korur.

## Örnek: bir coin, bir saat

Varsayılan ayarlar ve sürekli enerjiyle 32 MH/s RTX 2060 Super saat başı nominal 0,01 BTC üretir. 96 MH/s ASIC üç kat nominal üretime sahiptir: 0,03 BTC. Gerçek üretim değişir.


## Madencilik başarımı

Yalnızca onaylanmış ödemeler madencilik başarımlarını ilerletir. USDT değeri ödeme anındaki fiyatla sabitlenir; sonraki borsa fiyatı değişiklikleri değeri değiştirmez. Fiyatı kaydedilmemiş eski ödemeler için tahmini USDT değeri verilmez. Bkz. [Başarımlar](achievements.md).

## İlgili okumalar

- [Kripto borsası](exchange.md)

[Madencilik ve ödemeler](category-mining.md)
