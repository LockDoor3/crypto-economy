---
navigation:
  parent: "category-mining.md"
  title: "Basis-Mining-Rig"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Basis-Mining-Rig

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Beginne mit einer funktionsfähigen GPU. Zusätzliche Karten erhöhen sowohl die Hashrate als auch die pro Tick benötigte Energie des Rigs.

Trichter und kompatible Gegenstandsleitungen können funktionsfähige GPUs von jeder Seite einfügen, auch während das Rig läuft. Schalte das Rig aus, um eine GPU zu entnehmen.

## Erster Start

1. Versorge das Rig mit FE und setze eine funktionsfähige GPU in einen Rechenslot.
2. Wähle einen Coin und prüfe den Auszahlungsempfänger, bevor du die Maschine aktivierst.
3. Prüfe Ertrag und Energie gemeinsam. Falls das Rig wiederholt stoppt, prüfe die FE-Versorgung und den Redstone-Modus.

## Zwei unveränderte Beispiele

| Eingesetzte GPUs | MH/s | FE/t gesamt |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1.458 | 4.520 |

## Stromanschluss dimensionieren

Diese Gesamtwerte enthalten bereits den Gehäuseverbrauch von 20 FE/t. Der standardmäßige 35.000-FE-Speicher speichert Energie; er entspricht nicht der pro Tick erzeugten oder benötigten Energiemenge.

## Nomineller Mining-Ertrag pro Stunde

Jeweils ein Coin, durchgehende Stromversorgung, Standardeinstellungen, keine Upgrades und 20 Ticks pro Sekunde. Diese Beispiele zeigen virtuelle Coins, keine USDT oder garantierten Auszahlungen.

| Aufbau | BTC / Stunde | ETH / Stunde |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Netherit-Mining:** Das geeignete Basis-Rig des ursprünglichen Besitzers fasst mit Standardeinstellungen bis zu 96 statt 64 Geschwindigkeitskarten; Karten 65–80 erhöhen den Grundverbrauch um jeweils 5 Prozentpunkte (orange), Karten 81–96 um jeweils 10 (rot). Der Standardspeicher ändert sich durch Erfolge nicht. Siehe [Erfolge](achievements.md).

## Weiterführende Informationen

- [Grafikkarten](gpu.md)
- [Mining-Auszahlungen](payouts.md)

[Mining & Auszahlungen](category-mining.md)
