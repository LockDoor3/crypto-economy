---
navigation:
  parent: "category-shop.md"
  title: "Marktinterfaces"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Marktinterfaces

Met de optionele Jade-mod geïnstalleerd zie je bij het aanwijzen van een Market Interface, ME Interface, Basic Mining Rig, ASIC Miner of een van de twee helften van een Server Miner de werkelijke blokeigenaar in groen. Dit is niet de ontvanger van mininguitbetalingen. De mod werkt ook zonder Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Een marktinterface koopt voorraad voor de eigenaar en verkoopt geschikte ingevoerde goederen. Het voorbeeld bepaalt wat gekocht wordt; het voorbeeld zelf is geen verkoopvoorraad.

**Zowel de gewone als geavanceerde marktinterface kunnen een voorwerp alleen kopen en verkopen nadat de blokeigenaar het in de winkel heeft onderzocht. Als het voorwerp niet is onderzocht, werkt kopen noch verkopen.**

Beide interfaces gebruiken de verkoopregels van de winkel: alleen onbeschadigde goederen, inclusief volledige interne duurzaamheid van GPU's en miningcassettes. Een geschikt betoverd voorwerp levert de basiscatalogusprijs op, geen meerprijs. Ongeprijsde voorwerpen, afwijkende aangepaste gegevens of inhoud blijven uitgesloten; aankoopvoorbeelden en onderzoek veranderen niet.

## Wie bezit het blok?

De speler die een van de interfaces plaatst, bezit deze. De interface controleert het winkelonderzoek van die speler, betaalt verkoopopbrengsten aan diens wallet en financiert aankopen daaruit. Alleen de eigenaar kan het voorbeeld of instellingen wijzigen. Wanneer je het blok begint te mijnen, verschijnt de naam van de eigenaar boven de snelbalk.

Een andere speler kan je interface niet met de hand of gereedschap mijnen. Gebruik als eigenaar een houweel om sneller te mijnen; een blote hand werkt ook. De geavanceerde interface heeft de hardheid van steen. Als een transactie nog loopt, wacht dan tot deze klaar is voordat je het blok breekt.

Het gevallen interfacevoorwerp toont de vorige eigenaar in groen. Bij opnieuw plaatsen wordt de nieuwe plaatser eigenaar; deze cosmetische naam draagt de oude wallet of instellingen niet over.

## Kies een interface

| Blok | Invoer / uitvoer | Voorraaddoel tot |
| --- | --- | --- |
| Gewoon | 1 / 1 | 64 |
| Geavanceerd | 9 / 9 | 576 |
| ME | Alleen-lezen catalogus / uitvoer | Huidige betaalbare hoeveelheid |

## Aanvulling instellen

1. Plaats het gewenste voorwerp in het voorbeeldvak. Stel een voorraaddoel in dat past bij je uitvoer en budget.
2. Controleer Kopen na het kiezen of vervangen van een voorbeeld. Schakel dit in als het blok USDT mag besteden. Verkopen regelt ingevoerde goederen apart.
3. Als aanvullen stopt, controleer dan onderzoek, saldo, uitvoerruimte en huidige voorraad ten opzichte van het doel.

Als het blok een herstelde aankoop of verkoop niet kan afstemmen op het walletbewijs, houdt het die handeling vast. Het geeft niet op goed geluk een extra aankoop uit en geeft geen verkoopvoorraad terug. Vraag de beheerder het blok te controleren; het breken is geen herstelstap.

## Een opstelling herhalen

Een configuratiekaart kopieert het voorbeeld, doel en schakelaars. Hij dupliceert geen voorwerpen in de uitvoer of geld in de wallet.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## ME-marktinterface

Bij elke nieuwe plaatsing zijn aankopen uitgeschakeld. Klik als eigenaar met beide handen leeg met de rechtermuisknop op het blok om aankopen in of uit te schakelen. Wanneer uitgeschakeld, wordt geen beschikbare voorraad getoond en worden geen nieuwe aankopen geaccepteerd. De schakelaar wordt opgeslagen met het geplaatste blok maar wordt niet via het gevallen voorwerp overgedragen aan een volgende eigenaar. Opslagnetwerken en leidingen leveren geen spelersidentiteit aan de algemene voorwerpinterface: bescherm het ingeschakelde blok en aangesloten netwerk tegen onbevoegde toegang, omdat aangesloten automatisering uit de wallet van de plaatser betaalt.

Een gewone geannuleerde transactie mag alleen zijn eigen bewezen laatste, niet vastgelegde reserveringsrecord verwijderen als er niets op volgt; geen aankoop, historische transactie of onzekere reservering wordt verwijderd. Tussengevoegde annuleringen behouden hun duurzame vrijgaverecords. Een veiligheidsgrens van 250.000 bewaarde annuleringen buiten het einde pauzeert nieuwe algemene reserveringen, niet AE2 of andere wallethandelingen; bestaande reserveringen kunnen nog worden afgerekend. Schrijflimieten per tick beschermen de reactiesnelheid van de server; directe AE2-verzoeken voeren maximaal de representeerbare hoeveelheid per handeling uit, ook wanneer de weergegeven catalogushoeveelheid groter is. Als herstel nodig is, vraag een bevoegde operator om de records te controleren in plaats van het journaal te bewerken.

De ME Market Interface is een virtuele winkelcatalogus die uitsluitend uitvoer toestaat. Sluit een AE2 ME Storage Bus of ander compatibel voorwerpautomatiseringssysteem aan op een willekeurige zijde. Gebruik in AE2 één opslagbus per virtuele eigenaarscatalogus in een netwerk: meerdere aansluitingen kunnen dezelfde beschikbare hoeveelheden optellen, maar kunnen de gedeelde wallet niet dubbel besteden. AE2 is optioneel; de gewone NeoForge-voorwerpcapability is ook zonder beschikbaar. Het voorwerpvoorbeeld van Jade kan die capability lezen zonder iets te kopen.

Alleen momenteel geschikte, onderzochte voorwerpen van de speler die het blok heeft geplaatst worden aangeboden. De weergegeven hoeveelheid is het aantal dat uit de beschikbare USDT van de eigenaar tegen de huidige winkelprijs kan worden betaald; alle voorwerpen en interfaces delen dezelfde wallet, dus deze afzonderlijke aantallen kunnen niet allemaal tegelijk worden gekocht. Ondeelbare bundels met een centfractie worden alleen als hele bundels verkocht, zonder prijsafronding. Invoer en verkoop worden geweigerd. Er is geen fysieke inventaris of onafhankelijk saldo om te dupliceren.

Gesimuleerde AE2-verzoeken doen geen aankoop. Andere transactionele voorwerpclients reserveren de exacte prijs vóór voorlopige uitvoer; een normale annulering geeft deze vrij en alleen een vastgelegde uitvoer wordt een aankoop. De server beperkt echte en voorlopige verzoeken per tick om prestaties te beschermen. Bij onderbreking wordt een onzekere onbetaalde/niet geleverde overdracht nooit gegokt aan de hand van externe opslag: een opgeslagen onopgeloste reservering blijft vastgehouden totdat een operator deze oplost. Geen mod kan garanderen dat een afzonderlijke opslagmod een overgedragen voorwerp zelfstandig na een crash heeft opgeslagen. Een beheerder kan betwiste reserveringen inspecteren met `/crypto_economy me_market recovery list` en een bewezen uitkomst oplossen met de bevestigingsplichtige afschrijvings-/vrijgaveopdrachten.

Alleen de eigenaar kan het blok met de hand breken; automatisering gebruikt diens wallet. Een gevallen blok toont zijn vorige eigenaar in groen, net als de gewone en geavanceerde interfaces; een nieuwe speler die het plaatst, wordt eigenaar. Het nieuwe blok kan apart worden uitgeschakeld in de serverconfiguratie.

Maak één ME Market Interface met vier Advanced Market Interfaces (hoeken), drie Netheriet-staven, een Netherster (midden) en een laptopmoederbord (onder midden). Als steen is onderzocht en 0,01 USDT kost, toont een saldo van 0,64 USDT 64 steen. Elk geschikt voorwerp volgt dezelfde regel.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Verder lezen

- [Onderzoeken, kopen & verkopen](shop.md)
- [Configuratiekaart](config_card.md)

[Shop & automatisering](category-shop.md)
