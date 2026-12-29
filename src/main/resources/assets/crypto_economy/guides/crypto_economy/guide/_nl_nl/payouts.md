---
navigation:
  parent: "category-mining.md"
  title: "Mininguitkeringen"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Mininguitkeringen

<ItemImage id="minecraft:gold_nugget" scale="2" />

Een miner produceert één geselecteerde munt voor de gekozen ontvanger. De geminede munt wordt niet automatisch verkocht voor USDT.

Elke gekopieerde miner krijgt zijn eigen miningidentiteit. Gekopieerd onbetaald werk telt niet opnieuw mee; hardware, slijtage en instellingen blijven behouden. Een normale blokverplaatsing behoudt de oorspronkelijke onvoltooide periode wanneer deze overeenkomt met het serverrecord.

## Het uitbetalingsscherm lezen

| Bedrag | Betekenis |
| --- | --- |
| Geproduceerd | Totaal geproduceerde munten |
| Uitbetaald | Al bijgeschreven bij de ontvanger |
| Geproduceerd − uitbetaald | Hoeveelheid die nog op bijschrijving wacht |

## Als het saldo niet verandert

1. Controleer op de machine de geselecteerde munt en ontvanger. Bekijk op de laptop diezelfde munt onder Mininguitbetalingen.
2. Wacht een volledig miningvenster af: 1.200 actieve speelticks duren ongeveer één minuut bij 20 TPS. Een gepauzeerde of trage wereld duurt in werkelijkheid langer.
3. Vergelijk geproduceerd en uitbetaald en controleer daarna het muntsaldo, niet het USDT-saldo. Verkoop de munt op Spot om USDT te verkrijgen.

Als **Geproduceerd** voorloopt op **Uitbetaald**, kunnen sommige munten nog bij een open miningvenster horen. Als het bijschrijven van een voltooid venster mislukt, zet de miner het onbetaalde tegoed in een wachtrij voor een nieuwe poging na 600 wereldticks (ongeveer 30 seconden bij 20 TPS). Controleer de [transactiegeschiedenis](exchange_history.md) van diezelfde ontvanger in plaats van een bedrag in de wachtrij als besteedbaar te tellen.

## Serverinstellingen voor mining

Onder **Serverinstellingen → Mining** is de uitbetalingsvermenigvuldiger standaard 1× en kan deze variëren van 0,1× tot 100×. Deze beïnvloedt nieuw opgebouwde munten van alle miners, niet stroomverbruik, slijtage, snelheids- of efficiëntie-upgrades of reeds opgebouwde productie. Mining uitschakelen stopt opbouw, FE-verbruik en slijtage en blokkeert nieuwe transacties en onderzoek van miningapparatuur. Opnieuw inschakelen behoudt geïnstalleerde onderdelen, eerder onderzoek en openstaande tegoeden.

## Voorbeeld: één munt, één uur

Bij standaardinstellingen en continue stroom heeft één RTX 2060 Super op 32 MH/s een nominale opbrengst van 0,01 BTC per uur. De ASIC op 96 MH/s levert nominaal drie keer zoveel: 0,03 BTC. Werkelijke productie varieert.


## Miningprestatie

Alleen bevestigde uitbetalingen bevorderen miningprestaties. De USDT-waarde wordt vastgelegd met de prijs op het tijdstip van uitbetaling; latere beursveranderingen herwaarderen deze niet. Oudere uitbetalingen zonder geregistreerde koers krijgen geen geschatte USDT-waarde. Zie [Prestaties](achievements.md).

## Verder lezen

- [Cryptobeurs](exchange.md)

[Mining & uitbetalingen](category-mining.md)
