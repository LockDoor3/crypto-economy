---
navigation:
  parent: "category-mining.md"
  title: "Základní těžební sestava"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Základní těžební sestava

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Začněte s jednou funkční GPU. Přidání dalších karet zvyšuje hashrate sestavy i energii potřebnou v každém tiku.

Násypky a kompatibilní potrubí mohou vkládat funkční GPU z libovolné strany i při zapnuté sestavě. Pro vyjmutí GPU sestavu vypněte.

## První spuštění

1. Přiveďte do sestavy FE a vložte funkční GPU do výpočetního slotu.
2. Zvolte minci a zkontrolujte příjemce výplaty před zapnutím stroje.
3. Kontrolujte současně produkci a energii. Pokud se sestava opakovaně zastavuje, ověřte přívod FE a režim redstonu.

## Dva příklady bez úprav

| Nainstalované GPU | MH/s | FE/t celkem |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1 458 | 4 520 |

## Dimenzování napájení

Součty již zahrnují příkon skříně 20 FE/t. Výchozí kapacita 35 000 FE ukládá energii; nejedná se o energii, kterou sestava produkuje nebo potřebuje v každém tiku.

## Jmenovitý hodinový výnos těžby

Jedna mince současně, nepřetržité napájení, výchozí nastavení, bez vylepšení a 20 tiků za sekundu. Příklady ukazují virtuální mince, nikoli USDT ani zaručené výplaty.

| Sestava | BTC / hodinu | ETH / hodinu |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Netheritová těžba:** způsobilá základní sestava původního vlastníka ve výchozím nastavení pojme až 96 karet rychlosti místo 64; karty 65–80 přidávají po 5 procentních bodech základního příkonu (oranžová), karty 81–96 po 10 (červená). Výchozí kapacita se úspěchy nemění. Viz [Úspěchy](achievements.md).

## Související články

- [Grafické karty](gpu.md)
- [Výplaty z těžby](payouts.md)

[Těžba a výplaty](category-mining.md)
