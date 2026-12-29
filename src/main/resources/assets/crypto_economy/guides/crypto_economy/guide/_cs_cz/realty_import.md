---
navigation:
  parent: "category-realty.md"
  title: "Import schématu"
  icon: "minecraft:paper"
  position: 10
---

# Import schématu

<ItemImage id="minecraft:paper" scale="2" />

Otevřete **Reality** v notebooku ve hře pro jednoho hráče, LAN nebo na dedikovaném serveru se stejnou verzí modu. Volbou **Složka** otevřete `schematics/crypto_economy` ve svém klientu. Ve sdílených světech se odesílá pouze omezená kanonická geometrie bloků; server ověřuje přístup, místo a cenu. Vzdálené přenosy jsou omezeny na 32 MiB komprimovaných a 256 MiB dekódovaných dat, nejvýše 16 777 216 buněk podle paměťového limitu (nebo nižších limitů serveru/haldy).

Zkopírujte rozbalený soubor do složky a vyberte **Obnovit**. Podporované soubory: `.litematic`, `.schem` (Sponge), `.schematic` (starý Java MCEdit Alpha) a `.nbt` (struktura Java). Soubor ZIP se neimportuje.

Katalog zobrazuje rozpoznaný formát, rozměry a náhled. Soubory se stejným názvem mohou obsahovat různé bloky.

Importuje se pouze mřížka bloků. Entity, naplánované tiky a data blokových entit (NBT) se nekopírují. Například sud uložený ve schématu s předměty bude postaven prázdný. Původní soubor se nezmění. Některé květináče ze starých souborů `.schematic` mohou zůstat prázdné, pokud rostlina není rozpoznána. Moderní stav bloku `potted_*` rostlinu zachovává. Omezené stavy, jako hlavy pístů, pohybující se písty, podloží, bariéry a příkazové bloky, se vynechávají a nemění na buňky určené k čištění. Bublinkové sloupce se importují jako voda a existující bublinkové sloupce odpovídají běžným zdrojům vody. Nové plány vynechávají tekoucí a padající kapaliny bez změny jejich buněk na demolici; konstrukce předcházejí zdrojům kapalin a vodní rostliny se umísťují po zdrojích. Redstonový prach začíná se silou 0. Minecraft přepočítá aktuální stavy redstonu bez změny orientace, zpoždění či režimu.

Import zahodí původní posun umístění. Dolní střed schématu se nejprve objeví jeden blok nad notebookem; před stavbou jej můžete posunout či otočit. U více oblastí se vzájemné polohy oblastí zachovávají.

## Kapaliny, koleje a podklady

Podporuje se surové NBT a Litematic/NBT komprimované GZIP. Toto sestavení (26.3) kontroluje DataVersion Litematic podle spuštěné verze Minecraftu. Jiné formáty zachovávají vlastní hranice podpory; novější soubory nejsou automaticky kompatibilní.

Tekoucí a padající voda/láva se vylučují z nových plánů, seznamů materiálů a čištění. Suchá konstrukce předchází zdrojům a poté vodním rostlinám; bublinkové sloupce se počítají jako voda. Připevněné bloky a koleje respektují podklad a zamýšlenou orientaci; skutečně nepodepřené připevněné bloky nových zakázek se přeskočí bez spotřeby materiálu a účtování. Viz [Chyby stavby](realty_errors.md).

Běžný oheň a oheň duší lze importovat a umístit po jejich podpůrných blocích a kapalinách. Nejprve prozkoumejte křesadlo: každý plamen stojí přesně 0,01 USDT za materiály navíc k práci při umístění. Seznam materiálů zobrazuje ikonu křesadla; samotný nástroj se nespotřebuje. Existující neplatné podklady bezpečně pozastaví stavbu. Běžný oheň Minecraftu se může šířit či zhasnout podle pravidel světa; zapálení stavbou automaticky nevytvoří portál do Netheru. Dříve potvrzené zakázky zachovávají původní seznam bloků.

Neznámá ID bloků z chybějících modů v podporovaném schématu představují chráněné buňky: jsou uvedeny, ale nikdy se neumisťují, neúčtují ani nepoužívají jako cíle čištění, ani v úplném režimu. Tím se nerozšiřuje podporovaná DataVersion. Schémata bez umístitelných bloků se odmítnou a neznámá číselná ID starého MCEdit se nikdy neodhadují. U nástěnných pochodní a podobných připevněných bloků se plánované podklady umístí automaticky jako první; pokud žádný platný podklad neexistuje ani není plánován, nemožný připevněný blok se přeskočí bez poplatku či padlých předmětů a zbytek zakázky pokračuje.

U nových zakázek Reality zaznamenávají písty, které skutečně instalují, a odkládají jejich pohyb, dokud stavba neskončí či není zrušena. Zdroj vody tak lze umístit dřív, než nový píst zatlačí magma či písek duší do jeho sloupce. Dřívější nebo nesouvisející písty se nevypínají a odložené mechanismy se znovu kontrolují běžnými aktualizacemi napájení Minecraftu, když jsou okolní chunky načteny. Přijaté starší zakázky zachovávají původní plán a chování.

[Objednání stavby](realty.md) · [Obsah příručky](index.md)
