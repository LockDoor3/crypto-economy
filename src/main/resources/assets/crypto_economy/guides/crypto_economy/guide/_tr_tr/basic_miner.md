---
navigation:
  parent: "category-mining.md"
  title: "Temel madencilik cihazı"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Temel madencilik cihazı

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Çalışan bir GPU ile başlayın. Daha fazla kart eklemek hem cihazın hash hızını hem her tick'te gereken gücü artırır.

Huniler ve uyumlu eşya boruları cihaz açıkken bile her yandan çalışan GPU yerleştirebilir. GPU çıkarmak için cihazı kapatın.

## İlk çalıştırma

1. Cihaza FE verin ve hesaplama yuvasına çalışan GPU yerleştirin.
2. Makineyi etkinleştirmeden önce coin seçip ödeme alıcısını kontrol edin.
3. Üretim ve enerjiyi birlikte kontrol edin. Cihaz durup duruyorsa FE beslemesini ve redstone modunu kontrol edin.

## Değiştirilmemiş iki örnek

| Takılı GPU'lar | MH/s | Toplam FE/t |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1.458 | 4.520 |

## Güç bağlantısını boyutlandırın

Bu toplamlara 20 FE/t kasa tüketimi zaten dahildir. Varsayılan 35.000 FE arabellek enerji depolar; cihazın ürettiği veya her tick'te ihtiyaç duyduğu enerji miktarı değildir.

## Saatlik nominal madencilik üretimi

Tek seferde bir coin, sürekli enerji, varsayılan ayarlar, yükseltme yok ve saniyede 20 tick. Örnekler USDT veya garantili ödeme değil, sanal coin gösterir.

| Kurulum | BTC / saat | ETH / saat |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Netherit Madencilik:** özgün sahibin uygun temel cihazı varsayılan ayarlarda 64 yerine 96 Hız kartına kadar tutar; 65–80 numaralı kartların her biri taban güce 5 yüzde puanı (turuncu), 81–96 numaralı kartlar 10'ar puan (kırmızı) ekler. Varsayılan arabellek başarımlarla değişmez. Bkz. [Başarımlar](achievements.md).

## İlgili okumalar

- [Ekran kartları](gpu.md)
- [Madencilik ödemeleri](payouts.md)

[Madencilik ve ödemeler](category-mining.md)
