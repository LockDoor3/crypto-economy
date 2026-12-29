---
navigation:
  parent: "category-exchange.md"
  title: "Eenvoudige wallet: munten kopen en verkopen"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Eenvoudige wallet: munten kopen en verkopen

<ItemImage id="minecraft:gold_ingot" scale="2" />

Het USDT-saldo wordt volledig weergegeven met cijfergroepering onder 10 quadriljoen USDT (10^25); vanaf die drempel kan het worden afgekort. Dit betreft uitsluitend de weergave.

## Je eerste spottransactie

1. Open de laptop en kies **Wallet**. Druk op **Kopen** en selecteer een beschikbare munt. Een muntrij in de wallet selecteren opent in plaats daarvan de grafiek; er wordt geen order geplaatst.

2. Voer het te besteden bedrag in USDT in het spel in, of voer in hoeveel van de geselecteerde munt je wilt kopen. Het andere veld wordt bijgewerkt tegen de huidige koers. Controleer beide getallen en druk op **Kopen**.

3. Ga voor verkopen terug naar **Wallet → Verkopen** en selecteer de munt. Voer de hoeveelheid in en controleer het USDT-totaal voordat je op **Verkopen** drukt. Alleen het vrije saldo kan worden verkocht. Je transacties staan onder **Geschiedenis → Spot**.


## De wallet lezen

**Totale portefeuille** omvat USDT in het spel en bezit waarvan de waarde kan worden bepaald. Als één koers ontbreekt, telt dat bezit niet mee in het subtotaal totdat de prijs terugkeert; de munten zijn niet verdwenen. Het totaal wordt altijd volledig weergegeven met cijfergroepering, nooit met een afgekorte eenheid. De verandering over één uur is een apart getal. Een streepje daar betekent dat er geen geschikte vergelijking is.

Vastgezette munten blijven bovenaan in de wallet en de kooplijst. Verkopen toont alleen munten met een positief vrij saldo, ook als een verborgen munt is vastgezet. Open een munt om de grafiek (dag, week, maand of jaar) te bekijken of vast te zetten. **Verzenden** opent een overboeking naar een andere speler, geen verkoop.


Klik op het muntpictogram of de prijstekst in de kop van de eenvoudige grafiek om hetzelfde muntinformatievenster te openen als de geavanceerde Info-knop. Dit start geen transactie en wijzigt de vastzetting niet.

## Wisselen tussen weergaven

Kies **Instellingen → Geavanceerde weergave** voor limietorders en futures. Beide weergaven gebruiken dezelfde wallet en geschiedenis in het spel. Spotaankopen gebruiken geen hefboom.

De interface onthoudt navigatie, grafiekperioden en orderbediening. Ingevoerde bedragen en niet-verzonden transacties worden niet automatisch hervat.


## Beloning voor Beurs-prestatie

Behaald Netheriet Beurs verwijdert de kosten van overboekingen tussen spelers voor de eigenaar en verhoogt de persoonlijke futureslimiet van 125× naar 150×. Normale overboekingen hebben 2% kosten (naar beneden afgerond op de precisie van het activum); de beloning wijzigt geen handelsprijzen of kosten voor andere spelers. Zie [Prestaties](achievements.md).

Live Crypto is standaard ingeschakeld op de server. Bij een korte netwerkstoring blijven bevestigde prijzen maximaal binnen het ingestelde versheidsvenster behouden (standaard 10 seconden, inclusief de grens). Rustige spotparen kunnen opnieuw worden bevestigd door een verse officiële waarneming met hetzelfde laatste transactie-ID en dezelfde prijs. Futures behouden de werkelijke laatste handelsprijs via een gecontroleerde momentopname van de aanbieder, en vereisen bovendien een onafhankelijk verse markprijs. De oorspronkelijke transactietijd blijft behouden. Een mislukte, verouderde of tegenstrijdige respons kan geen bevestiging vernieuwen. Gepauzeerde paren en verlopen bevestigingen kunnen geen orders autoriseren; de laatst geaccepteerde prijzen of meegeleverde referentieprijzen zijn dan uitsluitend voor weergave. Een nieuwe wereld zonder netwerk gebruikt de meegeleverde referentieprijzen totdat livegegevens terugkeren. Na twee verse bevestigingen van de spotfeed worden wachtende liveorders gecontroleerd, ook als de prijs gelijk blijft. Vertraagde antwoorden kunnen nieuwere geaccepteerde prijzen niet overschrijven. Een beheerder kan Live Crypto uitdrukkelijk uitschakelen voor gewone spotaankopen en -verkopen tegen vaste prijzen; geavanceerde spotorders en futures blijven dan onbeschikbaar.

De mod vraagt spotmetadata alleen op voor zijn 20 ondersteunde munten, comprimeert marktantwoorden en beperkt de wachttijd van netwerkverzoeken. Bij een netwerktime-out of verbroken verbinding kan één keer naar een andere officiële Binance-spothost worden overgeschakeld; beperkingen van de aanbieder, verzoeklimieten, ongeldige antwoorden en geannuleerde verzoeken leiden nooit tot die omschakeling. Bij een geslaagde omschakeling blijft de officiële prijsbron tijdens de huidige sessie behouden.

Bij een tijdelijk bevroren verbinding blijft de reeds geladen candlestickgeschiedenis zichtbaar in dezelfde geopende wallet. De geselecteerde munt, markt, interval en historische scrollpositie blijven behouden. Er worden geen nieuwe candles verzonnen; het laden van meer geschiedenis wordt hervat na herstel. Live Crypto uitdrukkelijk uitschakelen behoudt het bestaande gedrag met vaste prijzen.

## Verder lezen

- [Spot: munten verhandelen tegen markt- of limietprijs](exchange_spot.md)
- [Futures: een positie openen en sluiten](exchange_futures.md)
- [Portefeuille: vrije middelen, reserves en posities](exchange_portfolio.md)
- [Geschiedenis: een transactie zoeken](exchange_history.md)
- [Mininguitkeringen](payouts.md)

[Wallet-handleiding](category-exchange.md)
