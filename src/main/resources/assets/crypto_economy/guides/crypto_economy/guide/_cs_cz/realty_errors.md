---
navigation:
  parent: "category-realty.md"
  title: "Chyby stavby"
  icon: "minecraft:barrier"
  position: 40
---

# Chyby stavby

<ItemImage id="minecraft:barrier" scale="2" />

**Soubor chybí nebo je nečitelný:** otevřete složku schémat aktuální instance, rozbalte soubor, ověřte formát a obnovte. Příliš velký soubor či schéma může být při čtení odmítnut.

**Zablokované místo:** přesuňte náhled do vygenerovaného, načteného terénu v povoleném okruhu a hranicích světa. Ustupte, pokud náhled protíná hráče. Mod před stavbou ověřuje obsazené polohy, chráněné bloky a úložiště.

**Materiály či finance:** neprozkoumané materiály obchodu se zobrazí jako chybějící, ale nebrání objednání. Prozkoumejte je pro pokračování jejich umístění. U způsobilých bloků bez ceny dodejte odpovídající předmět nebo materiál skryjte. Pokud se odhad změnil, znovu jej otevřete či obnovte a ověřte nový součet před potvrzením. Jiná aktivní zakázka také může blokovat novou.

**Limity velikosti:** výchozí limity jsou 5 000 000 změn bloků, 10 000 000 kontrolovaných buněk místa a 5 000 000 importovaných buněk včetně vzduchu. Nastavení serveru je může zvýšit na 250 000 000 / 500 000 000 / 50 000 000. Komprimovaný soubor a dekódované NBT mají výchozí limity 16 / 256 MiB a lze je zvýšit na 1 024 / 16 384 MiB. Skutečné limity závisí na haldě JVM. Dosah umístění od místa nákupu je stále nejvýše 500 bloků.

**Stavba čeká:** zkontrolujte **Moje stavby** kvůli ručnímu pozastavení, přítomnosti hráče a načteným chunkům. Klikněte na **Čeká se na materiály** nebo otevřete **Chybějící materiály** z aktivní zakázky. Použijte **Vzít z inventáře** s obyčejnými shodnými předměty pro naplnění množství rezervováno / potřeba, nebo výslovně pokračujte bez chybějícího množství. Pouhé nošení předmětů rezervu nedoplní a mod je automaticky nenakupuje.

**Zablokováno či čeká na zásobu:** neočekávaný blok pozastaví aktivní zakázku bez vratky či spotřeby pro dané umístění. Obnovte potvrzené místo pro pokračování nebo zakázku výslovně zrušte. Vlastník zakázky dostane soukromé oznámení v herním chatu, nikoli veřejnou zprávu. Úspěšné dokončení stále zobrazí název stavby a cenu se zvukem, bez zprávy o dokončení v chatu.

**Nutná obnova:** pokud nelze ověřit obnovený záznam materiálu či umístění, zakázka zůstane v jediném slotu aktivní stavby světa. Nebude pokračovat v umísťování bloků ani vydávat automatickou vratku. Nejde o ruční pozastavení: nezadávejte druhou zakázku ani nemažte první. Uchovejte zálohu světa pro správce.

**Zakázáno na serveru:** nedostupné tlačítko Realit odráží nastavení serveru, nikoli problém zůstatku. Operátor jej může zkontrolovat příkazem `/crypto_economy settings realty`; přidejte `on` nebo `off` pro změnu. Vypnutí přístupu neruší přijaté zakázky. Se shodnými JAR soubory klienta a serveru umožňuje povolení Realit místní import schémat s omezenou kanonickou geometrií; oprávnění a limity serveru stále platí.

## Čtení oznámení o pozastavení

Soukromá zpráva v chatu určuje skutečnou příčinu přesněji než obecný stav „blok překáží“. U živé překážející entity uvádí jméno/typ, skutečné souřadnice a souřadnice zamýšleného bloku; odsuňte entitu. Oznámení chybějícího podkladu určuje připevněný blok a požadovanou polohu podkladu. Pokud je podklad dalším plánovaným umístěním, stavba nejprve seřadí nezaplacené závislosti bez změn již zaplaceného začátku plánu. Pokud podklad chybí po dokončení jeho umístění, obnovte jej, dovoluje-li to plán, místo ničení nesouvisejících bloků. Cyklický či neprozkoumaný podklad zůstává pozastaven bez nových poplatků. Tekoucí voda/láva nevyžadují odstranění; skutečné zdroje, chráněný obsah a změněné potvrzené buňky zůstávají chráněny. Před výměnou sestavení modu zálohujte svět: aktivní zakázka může zaznamenat nový kontrolní bod pořadí závislostí, kterému starší sestavení nerozumí. Frekvence zprávy je omezená; pozastavená zakázka uchovává kontrolní bod a rezervované prostředky. Nikdy nevynucujte odstranění bloků ani nezahazujte kontrolní bod kvůli obejití ověření.

Pokud umístění zdroje vody ve starší zakázce blokuje magma či písek duší vedle lepivého pístu, mechanismus mohl posunout vlastní blok do budoucího sloupce vody. Blok slepě neodstraňujte: může jít o zaplacenou součást výtahu. Nové zakázky odkládají pohyb vlastních nově instalovaných pístů; zpětně nemění již přijatou starší zakázku. Neověřitelný žurnál umístění pístu novou zakázku pozastaví místo odhadování vlastnictví bloku.

[Objednání stavby](realty.md) · [Obsah příručky](index.md)
