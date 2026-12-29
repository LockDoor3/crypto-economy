---
navigation:
  parent: "category-mining.md"
  title: "Basisminingrig"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Basisminingrig

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Begin met één werkende GPU. Meer kaarten verhogen zowel de hashrate als de stroombehoefte per tick van de rig.

Trechters en compatibele voorwerpleidingen kunnen werkende GPU's vanaf elke zijde invoeren, ook als de rig aanstaat. Schakel de rig uit om een GPU te verwijderen.

## Eerste start

1. Voorzie de rig van FE en plaats een werkende GPU in een rekenslot.
2. Kies een munt en controleer de ontvanger van de uitbetaling voordat je de machine inschakelt.
3. Controleer productie en energie samen. Als de rig steeds stopt, controleer dan de FE-voorziening en redstonemodus.

## Twee voorbeelden zonder aanpassingen

| Geïnstalleerde GPU's | MH/s | Totaal FE/t |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1,458 | 4,520 |

## Dimensioneer de stroomaansluiting

Deze totalen bevatten al het chassisverbruik van 20 FE/t. De standaardbuffer van 35.000 FE slaat energie op; het is niet de hoeveelheid energie die de rig per tick produceert of nodig heeft.

## Nominale miningopbrengst per uur

Eén munt tegelijk, continue stroom, standaardinstellingen, geen upgrades en 20 ticks per seconde. Deze voorbeelden tonen virtuele munten, geen USDT of gegarandeerde uitbetalingen.

| Opstelling | BTC / uur | ETH / uur |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0.01 | ⅓ |
| 6 × CMP 170HX | 0.455625 | 15.1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Netheriet Mining:** de geschikte basisrig van de oorspronkelijke eigenaar bevat bij standaardinstellingen maximaal 96 snelheidskaarten in plaats van 64; kaarten 65–80 voegen elk 5 procentpunten toe aan het basisverbruik (oranje) en kaarten 81–96 elk 10 (rood). De standaardbuffer verandert niet door prestaties. Zie [Prestaties](achievements.md).

## Verder lezen

- [Grafische kaarten](gpu.md)
- [Mininguitkeringen](payouts.md)

[Mining & uitbetalingen](category-mining.md)
