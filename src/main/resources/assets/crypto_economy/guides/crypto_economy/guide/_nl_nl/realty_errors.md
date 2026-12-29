---
navigation:
  parent: "category-realty.md"
  title: "Bouwfouten"
  icon: "minecraft:barrier"
  position: 40
---

# Bouwfouten

<ItemImage id="minecraft:barrier" scale="2" />

**Bestand ontbreekt of is onleesbaar:** open de schemamap van de huidige instantie, pak het bestand uit, controleer het formaat en vernieuw. Een te groot bestand of schema kan bij het lezen worden geweigerd.

**Terrein geblokkeerd:** verplaats het voorbeeld naar gegenereerd, geladen terrein binnen de toegestane radius en wereldgrens. Ga opzij als het voorbeeld je speler kruist. De mod controleert bezette posities, beschermde blokken en opslag vóór het bouwen.

**Materialen of middelen:** niet-onderzochte winkelmaterialen verschijnen als ontbrekend, maar verhinderen een bestelling niet. Onderzoek ze om de plaatsingen voort te zetten. Lever voor geschikte ongeprijsde blokken het overeenkomende voorwerp aan of verberg het materiaal. Als de raming is veranderd, open of vernieuw deze dan opnieuw en controleer het nieuwe totaal voordat je bevestigt. Een andere actieve taak kan ook een nieuwe blokkeren.

**Groottelimieten:** standaard zijn 5.000.000 blokwijzigingen, 10.000.000 gecontroleerde terreinvakjes en 5.000.000 geïmporteerde vakjes inclusief lucht toegestaan. Serverinstellingen kunnen deze verhogen tot 250.000.000 / 500.000.000 / 50.000.000. Gecomprimeerd bestand en gedecodeerde NBT zijn standaard 16 / 256 MiB en kunnen worden verhoogd tot 1.024 / 16.384 MiB. Effectieve limieten zijn afhankelijk van de JVM-heap. Het plaatsingsbereik vanaf het aankooppunt blijft maximaal 500 blokken.

**Bouw wacht:** controleer **Mijn bouwwerken** op een handmatige pauze, aanwezigheid van de speler en geladen chunks. Klik op **Wachten op materialen** of open **Ontbrekende materialen** vanuit de actieve bestelling. Gebruik **Uit inventaris halen** met gewone overeenkomende voorwerpen om gereserveerd / vereist aan te vullen, of ga uitdrukkelijk verder zonder de ontbrekende hoeveelheid. Alleen de voorwerpen dragen vult de reserve niet aan en de mod koopt ze niet automatisch.

**Geblokkeerd of wacht op voorraad:** Een onverwacht blok pauzeert de actieve bestelling zonder die plaatsing terug te betalen of te verbruiken. Herstel het bevestigde terrein om te hervatten, of annuleer uitdrukkelijk. De eigenaar van de bestelling krijgt een privébericht in de spelchat, geen algemeen bericht. Succesvolle voltooiing toont nog steeds de naam en kosten van het gebouw met het bijbehorende geluid, zonder voltooiingsbericht in de chat.

**Herstel vereist:** als een hersteld materiaal- of plaatsingsrecord niet kan worden geverifieerd, behoudt de bestelling haar plaats in het enige actieve bouwslot van de wereld. De bestelling gaat niet door met het plaatsen van blokken en geeft geen automatische terugbetaling. Dit is geen handmatige pauze: plaats geen tweede bestelling en verwijder de eerste niet. Bewaar de wereldback-up voor de beheerder.

**Uitgeschakeld op server:** de onbeschikbare Vastgoed-knop weerspiegelt de serverinstelling, geen saldoprobleem. Een operator kan `/crypto_economy settings realty` controleren; voeg `on` of `off` toe om deze te wijzigen. Toegang uitschakelen annuleert geen geaccepteerde bestellingen. Bij overeenkomende client- en server-JAR's staat Vastgoed lokale schema-import via begrensde canonieke geometrie toe; serverrechten en limieten blijven gelden.

## Lees het pauzebericht

Het privéchatbericht benoemt de werkelijke oorzaak nauwkeuriger dan de brede status 'blok in de weg'. Bij een levend obstakel worden naam/type, werkelijke coördinaten en beoogde blokcoördinaten aangegeven; verplaats de entiteit opzij. Een bericht over ontbrekende steun identificeert de bevestiging en vereiste steunpositie. Als de steun een andere geplande plaatsing is, rangschikt de bouw de onbetaalde afhankelijkheden eerst zonder het reeds betaalde voorvoegsel te wijzigen. Als de steun ontbreekt nadat de plaatsing is voltooid, herstel die indien toegestaan door het plan in plaats van ongerelateerde blokken te breken. Een cyclische of niet-onderzochte steun blijft gepauzeerd zonder nieuwe kosten. Stromend water en lava zelf hoeven niet te worden verwijderd; echte bronnen, beschermde inhoud en gewijzigde bevestigde vakjes blijven beschermd. Maak een wereldback-up voordat je een modversie vervangt: een actieve bestelling kan een nieuw controlepunt voor de afhankelijkheidsvolgorde vastleggen dat een vorige versie mogelijk niet begrijpt. De berichtfrequentie is begrensd; een gepauzeerde taak behoudt het controlepunt en gereserveerde middelen. Verwijder nooit gedwongen blokken of het controlepunt om verificatie te omzeilen.

Als een waterbronplaatsing in een oudere bestelling wordt geblokkeerd door magma of zielenzand naast een kleefzuiger, heeft het mechanisme mogelijk zijn eigen blok naar de toekomstige waterkolom verschoven. Verwijder het blok niet blindelings: het kan een betaald onderdeel van de lift zijn. Nieuwe bestellingen stellen hun eigen nieuw geplaatste zuigers uit; ze wijzigen een geaccepteerde oudere bestelling niet met terugwerkende kracht. Een onverifieerbaar zuigerplaatsingsjournaal pauzeert de nieuwe bestelling in plaats van blokeigendom te raden.

[Gebouw bestellen](realty.md) · [Handleidingindex](index.md)
