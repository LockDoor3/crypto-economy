---
navigation:
  parent: "category-hardware.md"
  title: "Karty vylepšení"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# Karty vylepšení

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

Karty vylepšení mění existující stroj. Nenahrazují GPU či kazetu, kterou sestava potřebuje pro produkci.

## Výběr vylepšení podle problému

| Karta | Zvolte, když… |
| --- | --- |
| Rychlost | Máte rezervu energie a chcete vyšší produkci |
| Účinnost | Omezuje vás spotřeba energie |
| Tlumení | Chcete tišší provoz |

Při výchozím nastavení serveru přidává každá karta rychlosti 2% základního hashrate. Základní sestavy a ASIC přijímají až 64; serverový těžař až 96. U všech tří strojů přidávají karty 65–80 každá 5 procentních bodů k základnímu násobiteli příkonu (oranžová) a karty 81 a vyšší každá 10 bodů (červená). Každá karta stále poskytuje stejné nastavené zvýšení hashrate. Až 16 karet účinnosti snižuje spotřebu po nastavených krocích (výchozí 2%).

## Ruční instalace stohu

Držte karty a použijte Shift + pravé kliknutí na základní sestavu, serverového těžaře či ASIC, i za chodu. Vloží se pouze počet, který se vejde; zbytek zůstává v ruce.

## Před přidáním další rychlosti

Nejprve zkontrolujte dostupné FE a opotřebení modulu. Porovnejte zobrazený příkon stroje před změnou a po ní; vyšší rychlost je málo užitečná při opakovaném výpadku napájení.

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## Netheritová kapacita

Při výchozích limitech zvyšuje získaná netheritová úroveň těžby původního vlastníka limit základní sestavy a ASIC ze 64 na 96 karet rychlosti, serverového těžaře z 96 na 128. Vlastnictví se ukládá při prvním položení stroje a zachovává se při běžném odebrání/opětovné instalaci či převodu. Pevné výchozí kapacity baterií jsou 35 000 / 20 000 / 150 000 FE pro základní sestavu / ASIC / server nezávisle na výhodě. Viz [Úspěchy](achievements.md).

## Související články

- [ASIC ROCK](asic.md)

[Hardware](category-hardware.md)
