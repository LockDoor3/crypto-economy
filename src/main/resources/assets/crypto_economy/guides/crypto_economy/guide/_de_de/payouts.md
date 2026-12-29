---
navigation:
  parent: "category-mining.md"
  title: "Mining-Auszahlungen"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Mining-Auszahlungen

<ItemImage id="minecraft:gold_nugget" scale="2" />

Ein Miner erzeugt einen gewählten Coin für seinen ausgewählten Empfänger. Der geminte Coin wird nicht automatisch gegen USDT verkauft.

Jeder kopierte Miner erhält eine eigene Mining-Identität. Kopierte unbezahlte Arbeit wird nicht erneut gezählt; Hardware, Verschleiß und Einstellungen bleiben erhalten. Ein normales Versetzen des Blocks behält das ursprüngliche unvollständige Intervall bei, wenn es dem Serverdatensatz entspricht.

## Die Auszahlungsanzeige lesen

| Betrag | Bedeutung |
| --- | --- |
| Erzeugt | Insgesamt erzeugte Coin-Menge |
| Ausgezahlt | Bereits dem Empfänger gutgeschrieben |
| Erzeugt − ausgezahlt | Noch ausstehende Gutschrift |

## Wenn sich das Guthaben nicht ändert

1. Prüfe an der Maschine den gewählten Coin und Empfänger. Suche auf dem Laptop denselben Coin unter Mining-Auszahlungen.
2. Warte ein vollständiges Mining-Intervall ab: 1.200 laufende Spielticks entsprechen ungefähr einer Minute bei 20 TPS. Eine pausierte oder langsame Welt braucht in Echtzeit länger.
3. Vergleiche erzeugte und ausgezahlte Mengen und prüfe dann den Coin-Bestand, nicht das USDT-Guthaben. Um USDT zu erhalten, verkaufe den Coin auf dem Spot-Markt.

Wenn **Erzeugt** größer als **Ausgezahlt** ist, können einige Coins noch zu einem laufenden Mining-Intervall gehören. Scheitert die Gutschrift eines abgeschlossenen Intervalls, reiht der Miner die unbezahlte Gutschrift für einen erneuten Versuch nach 600 Weltticks ein (etwa 30 Sekunden bei 20 TPS). Prüfe den [Transaktionsverlauf](exchange_history.md) desselben Empfängers, statt einen ausstehenden Betrag als verfügbar zu zählen.

## Server-Mining-Einstellungen

Unter **Servereinstellungen → Mining** beträgt der Auszahlungsmultiplikator standardmäßig 1× und reicht von 0,1× bis 100×. Er beeinflusst neu erzeugte Coins aller Miner, nicht Energieverbrauch, Verschleiß, Geschwindigkeits- oder Effizienz-Upgrades oder bereits erzeugte Mengen. Das Deaktivieren des Minings stoppt Ertrag, FE-Verbrauch und Verschleiß und blockiert neuen Handel und Forschung mit Mining-Geräten. Erneute Aktivierung behält installierte Komponenten, frühere Forschung und ausstehende Gutschriften bei.

## Beispiel: ein Coin, eine Stunde

Bei Standardeinstellungen mit durchgehender Stromversorgung hat eine RTX 2060 Super mit 32 MH/s einen nominellen Ertrag von 0,01 BTC pro Stunde. Der ASIC mit 96 MH/s hat den dreifachen nominellen Ertrag: 0,03 BTC. Der tatsächliche Ertrag variiert.


## Mining-Erfolg

Nur bestätigte Auszahlungen erhöhen den Mining-Erfolgsfortschritt. Der USDT-Wert wird anhand des Kurses zum Auszahlungszeitpunkt festgelegt; spätere Kursänderungen bewerten ihn nicht neu. Ältere Auszahlungen ohne gespeicherten Kurs erhalten keinen geschätzten USDT-Wert. Siehe [Erfolge](achievements.md).

## Weiterführende Informationen

- [Kryptohandel](exchange.md)

[Mining & Auszahlungen](category-mining.md)
