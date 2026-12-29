---
navigation:
  parent: "category-realty.md"
  title: "Plaatsing instellen"
  icon: "minecraft:compass"
  position: 30
---

# Plaatsing instellen

<ItemImage id="minecraft:compass" scale="2" />

Gebruik de voorbeeldbediening om het schema te verplaatsen, draaien of spiegelen. Kies **Snelheidsinstellingen** om plaatsingstempo en arbeidsprijs voor nieuwe bestellingen te vergelijken. Oude bestellingen behouden hun opgeslagen tarieven.

| Modus | Blokken/s | USDT per blok |
| --- | --- | --- |
| Langzaam | 4 | 5 |
| Normaal | 10 | 15 |
| Snel | 50 | 35 |
| Zeer snel | 200 blokken/s bij 20 TPS, in batches | 75 |
| Direct | Start zonder opzettelijke wachttijd; maximaal 750 plaatsingen per servertick afhankelijk van het tijdsbudget per batch | 150 |

Gebruik een plaatsingspijl voor één blok of houd **Shift** ingedrukt terwijl je klikt voor tien. Dit verplaatst het schema, niet de speler. De plaatsingsgrens blijft gelden.

## Lees het voorbeeld voordat je bouwt

Het sluiten van de materiaallijst die vanuit plaatsing is geopend keert terug naar hetzelfde plaatsingsvoorbeeld, niet naar het startmenu van de laptop. Gebruik **Terug** op het plaatsingsscherm zelf om dit te verlaten.

| Teller | Wat gebeurt er in dat vakje? |
| --- | --- |
| Plaatsen | Een nieuw blok komt in de wereld. Dit omvat vervangingen. |
| Verwijder | Het oude blok wordt verwijderd en het vakje blijft leeg. |
| Vervangen | Een oud blok wordt ingeruild voor een nieuw. Dit staat al onder **Plaatsen**; tel het niet opnieuw op. |

Houd de middelste muisknop ingedrukt om rond te kijken en gebruik je gebruikelijke bewegings- en springtoetsen. Het verplaatsen van de speler verplaatst het schema niet. Als je zo bent verplaatst, sluit **Terug** het voorbeeld in plaats van de laptop opnieuw te openen. Het verlaten van het voorbeeldgebied van 500 blokken sluit dit eveneens. Dit vergroot de toegestane bouwradius niet.

## Vervangingsmodi

**Blokken vervangen** verandert bestaande blokken alleen waar het schema iets plaatst. **Volledig vervangen** kan ook vakjes opruimen die uitdrukkelijk als lucht zijn vastgelegd. Een vakje dat uit een structuur `.nbt` is weggelaten, is geen expliciete lucht. Verborgen materiaal wordt ook geen lucht. Genegeerde blokken worden evenmin lucht.

Beide vervangingsopties kunnen blokken vernietigen. Lees de afzonderlijke beoordeling voordat je volledige vervanging bevestigt. Blokken met opgeslagen gegevens en beschermde posities worden nog steeds gecontroleerd. Beide vervangingsopties staan het verwijderen van een gewone lege enkele kist of vat alleen toe nadat de server heeft gecontroleerd dat er geen voorwerpen, buittabel, aangepaste naam, slot of andere opgeslagen gegevens zijn. Onbezette vanilla-bedden mogen worden verwijderd wanneer beide helften in het bevestigde plan zijn opgenomen en door de server zijn toegestaan. Gewone betoveringstafels, niet-geconfigureerde bakens, bellen en daglichtsensoren komen ook in aanmerking als ze geen beschermde gegevens bevatten en niet worden gebruikt. Dubbele kisten en andere niet-goedgekeurde blokentiteiten blijven beschermd. De controle wordt vóór verwijdering herhaald; beschermde posities blijven beschermd.

[Gebouw bestellen](realty.md) · [Handleidingindex](index.md)
