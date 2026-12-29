---
navigation:
  parent: "category-hardware.md"
  title: "Yükseltme kartları"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# Yükseltme kartları

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

Yükseltme kartları mevcut makineyi değiştirir. Cihazın üretim yapması için gereken GPU veya kasetin yerine geçmez.

## Soruna uygun yükseltmeyi seç

| Kart | Şu durumlarda seç… |
| --- | --- |
| Hız | Fazla enerjin var ve daha çok üretim istiyorsun |
| Verimlilik | Güç tüketimi kısıtlayıcı |
| Ses azaltma | Daha sessiz çalışma istiyorsun |

Varsayılan sunucu ayarlarında her Hız kartı taban hash hızına %2 ekler. Temel cihazlar ve ASIC'ler 64'e, sunucu madencisi 96'ya kadar alır. Üç makinede de 65–80 numaralı kartlar taban güç çarpanına 5'er yüzde puanı (turuncu), 81 ve üzerindeki kartlar 10'ar puan (kırmızı) ekler. Her kart yine aynı yapılandırılmış hash hızı artışını verir. En fazla 16 Verimlilik kartı tüketimi yapılandırılan adımlarla azaltır (varsayılan %2).

## Elle yığın tak

Kartları tutun ve temel cihaz, sunucu madencisi veya ASIC'e çalışırken bile Shift + sağ tıklayın. Yalnızca sığan miktar takılır; kalanı elinizde kalır.

## Daha fazla hız eklemeden önce

Önce kullanılabilir FE ve modül aşınmasını kontrol edin. Değişiklikten önce ve sonra makinenin gösterdiği talebi karşılaştırın; sürekli enerji kesiliyorsa yüksek hız az işe yarar.

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## Netherit kapasitesi

Varsayılan sınırlarda özgün sahibin kazandığı Netherit Madencilik, temel cihaz ve ASIC'in Hız kartı sayısını 64'ten 96'ya, sunucu madencisinin 96'dan 128'e çıkarır. Sahiplik makine ilk yerleştirildiğinde kaydedilir ve normal kaldırma/yeniden kurma veya aktarımdan sonra korunur. Sabit varsayılan piller Temel / ASIC / Sunucu için avantajdan bağımsız olarak 35.000 / 20.000 / 150.000 FE'dir. Bkz. [Başarımlar](achievements.md).

## İlgili okumalar

- [ASIC ROCK](asic.md)

[Donanım](category-hardware.md)
