---
navigation:
  parent: "category-realty.md"
  title: "Bouwschema importeren"
  icon: "minecraft:paper"
  position: 10
---

# Bouwschema importeren

<ItemImage id="minecraft:paper" scale="2" />

Open **Vastgoed** op de laptop in singleplayer, LAN of een dedicated server met dezelfde modversie. Selecteer **Map** om `schematics/crypto_economy` op je client te openen. Voor gedeelde werelden wordt alleen begrensde canonieke blokgeometrie verzonden; de server valideert je toegang, terrein en prijs. Externe overdrachten zijn beperkt tot 32 MiB gecomprimeerd en 256 MiB gedecodeerd, maximaal 16.777.216 vakjes na de geheugentoewijzing (of lagere server-/heaplimieten).

Kopieer het uitgepakte bestand naar die map en selecteer **Vernieuwen**. Ondersteunde bestanden: `.litematic`, `.schem` (Sponge), `.schematic` (oude Java MCEdit Alpha) en `.nbt` (Java-structuur). Een ZIP-bestand wordt niet geïmporteerd.

De catalogus toont het herkende formaat, afmetingen en een voorbeeld. Bestanden met dezelfde naam kunnen verschillende blokken bevatten.

Alleen het blokraster wordt geïmporteerd. Entiteiten, geplande ticks en blokentiteitsgegevens (NBT) worden niet gekopieerd. Een vat met voorwerpen in het schema wordt bijvoorbeeld leeg gebouwd. Het oorspronkelijke bestand wordt niet gewijzigd. Sommige bloempotten uit oude `.schematic`-bestanden kunnen leeg blijven als de plant niet wordt herkend. Een moderne `potted_*`-bloktoestand behoudt de plant. Beperkte toestanden zoals zuigerkoppen, bewegende zuigers, bodemsteen, barrières en opdrachtblokken worden weggelaten en worden geen opruimvakjes. Bellenkolommen worden geïmporteerd als water en bestaande bellenkolommen komen overeen met gewone waterbronnen. Nieuwe plannen laten stromende en vallende vloeistof weg zonder die vakjes in sloopwerk om te zetten; constructies gaan vooraf aan vloeistofbronnen en waterplanten worden na de bronnen geplaatst. Redstonestof begint op vermogen 0. Minecraft herberekent actieve redstonetoestanden zonder oriëntatie, vertraging of modus te wijzigen.

Import negeert de oorspronkelijke plaatsingsverschuiving. Het onderste midden van het schema verschijnt aanvankelijk één blok boven de laptop; je kunt het verplaatsen of draaien voordat je bouwt. Bij schema's met meerdere regio's behouden de regio's hun onderlinge posities.

## Vloeistoffen, rails en ondersteuningen

Ruwe NBT en GZIP-gecomprimeerde Litematic/NBT worden ondersteund. Deze versie (26.3) controleert Litematic DataVersion tegen de actieve Minecraft-versie. Andere formaten behouden hun eigen ondersteunde grenzen; nieuwere bestanden zijn niet automatisch compatibel.

Stromend en vallend water/lava worden uitgesloten van nieuwe plannen, materiaallijsten en opruimen. Droge constructie gaat vooraf aan bronnen, daarna volgen waterplanten; bellenkolommen tellen als water. Bevestigingen en rails respecteren steun en beoogde oriëntatie; werkelijk niet-ondersteunde bevestigingen in nieuwe bestellingen worden overgeslagen zonder materiaalverbruik of kosten. Zie [Bouwfouten](realty_errors.md).

Gewoon vuur en zielenvuur kunnen worden geïmporteerd en geplaatst na hun ondersteunende blokken en vloeistoffen. Onderzoek eerst een aansteker: elke vlam kost precies 0,01 USDT aan materialen, naast de plaatsingsarbeid. De materiaallijst toont het aanstekerpictogram; het gereedschap zelf wordt niet verbruikt. Bestaande ongeldige ondersteuningen pauzeren veilig. Vanilla-vuur kan zich verspreiden of doven volgens de wereldregels; ontsteking door bouw maakt niet automatisch een Netherportaal. Eerder bevestigde bestellingen behouden hun oorspronkelijke bloklijst.

Onbekende blok-ID's van ontbrekende mods in een ondersteund schema zijn beschermde vakjes: ze worden vermeld, maar nooit geplaatst, gefactureerd of als opruimdoel gebruikt, zelfs in Volledige modus. Dit breidt de ondersteunde DataVersion niet uit. Schema's zonder plaatsbare blokken worden geweigerd en onbekende numerieke MCEdit-ID's uit oude bestanden worden nooit geraden. Bij muurfakkels en vergelijkbare bevestigingen worden geplande ondersteuningen automatisch eerst geplaatst; als geen geldige steun bestaat of gepland is, wordt de onmogelijke bevestiging zonder kosten of gedropte voorwerpen overgeslagen en gaat de rest van de bestelling verder.

Voor nieuwe bestellingen registreert Vastgoed zuigers die het daadwerkelijk installeert en stelt hun beweging uit totdat de bouw klaar is of wordt geannuleerd. Hierdoor kan bronwater worden geplaatst voordat een nieuwe zuiger magma of zielenzand in zijn kolom duwt. Reeds bestaande of ongerelateerde zuigers worden niet uitgeschakeld; uitgestelde mechanismen worden opnieuw gecontroleerd via gewone Minecraft-stroomupdates wanneer omringende chunks zijn geladen. Geaccepteerde oudere bestellingen behouden hun oorspronkelijke plan en gedrag.

[Gebouw bestellen](realty.md) · [Handleidingindex](index.md)
