---
navigation:
  parent: "category-mining.md"
  title: "Serverový těžař"
  icon: "crypto_economy:server_mining_rig"
  position: 90
item_ids:
  - "crypto_economy:server_mining_rig"
---

# Serverový těžař

<ItemImage id="crypto_economy:server_mining_rig" scale="2" />

Každá ze šesti pozic serveru přijímá jednu kazetu 170HX. Začněte jednou pozicí; plný server potřebuje šestinásobný příkon výpočetních modulů plus stejnou režii skříně.

Násypky a kompatibilní potrubí mohou vkládat funkční kazety z libovolné strany kterékoli poloviny serveru i při zapnutí. Pro vyjmutí kazety server vypněte.

## Uvedení serveru do provozu

1. Při nákupu v obchodě prozkoumejte základní těžební sestavu před výzkumem serverového těžaře. Nákupní cena a poplatek za výzkum jsou oddělené.
2. Přiveďte FE, vložte funkční kazetu a zvolte minci a příjemce výplaty.
3. Začněte těžit. Pokud přidání další kazety zastaví produkci, zkontrolujte FE/t dostupné ze zdroje napájení.

## Výchozí zátěž bez vylepšení

| Používané pozice | MH/s | FE/t celkem |
| --- | --- | --- |
| 1 / 6 | 729 | 2 270 |
| 6 / 6 | 4 374 | 13 520 |

## Správné rozlišení jednotek

Výchozí kapacita energie je 150 000 FE nezávisle na vlastnictví úspěchů a vylepšeních. Hashrate měří rychlost těžby, nikoli příjem USDT: stroj produkuje zvolenou minci.

## Jmenovitý hodinový výnos těžby

Jedna mince současně, nepřetržité napájení, výchozí nastavení, bez vylepšení a 20 tiků za sekundu. Příklady ukazují virtuální mince, nikoli USDT ani zaručené výplaty.

| Sestava | BTC / hodinu | ETH / hodinu |
| --- | --- | --- |
| 1 × kazeta 170HX | 0,2278125 | 7,59375 |
| 6 × kazety 170HX | 1,366875 | 45,5625 |

<RecipesFor id="crypto_economy:server_mining_rig" fallbackText="" />


**Netheritová těžba:** serverový těžař původního vlastníka ve výchozím nastavení pojme až 128 karet rychlosti, místo 96; další karty nadále zvyšují spotřebu energie. Viz [Úspěchy](achievements.md).

## Související články

- [Serverové kazety](cassette.md)
- [Výplaty z těžby](payouts.md)

[Těžba a výplaty](category-mining.md)
