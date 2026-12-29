---
navigation:
  parent: "category-realty.md"
  title: "Nastavení umístění"
  icon: "minecraft:compass"
  position: 30
---

# Nastavení umístění

<ItemImage id="minecraft:compass" scale="2" />

Ovládacími prvky náhledu schéma přesouvejte, otáčejte či zrcadlete. Zvolte **Nastavení rychlosti** pro porovnání tempa umísťování a ceny práce nových zakázek. Staré zakázky zachovávají uložené sazby.

| Režim | Bloky/s | USDT za blok |
| --- | --- | --- |
| Pomalá | 4 | 5 |
| Normální | 10 | 15 |
| Rychlá | 50 | 35 |
| Velmi rychlá | 200 bloků/s při 20 TPS, v dávkách | 75 |
| Okamžitá | Začne bez úmyslného čekání; až 750 umístění za tik serveru podle časového rozpočtu dávky | 150 |

Použijte šipku umístění pro posun o jeden blok, nebo podržte **Shift** a klikněte pro deset. Pohybuje se schéma, nikoli hráč. Hranice umístění stále platí.

## Čtení náhledu před stavbou

Zavřením seznamu materiálů otevřeného z umístění se vrátíte ke stejnému náhledu umístění, nikoli do nabídky notebooku. Náhled opustíte tlačítkem **Zpět** přímo na obrazovce umístění.

| Počítadlo | Co se v buňce stane |
| --- | --- |
| Umístit | Do světa přibude nový blok. Zahrnuje nahrazení. |
| Odstranit | Starý blok se odstraní a buňka zůstane prázdná. |
| Nahradit | Starý blok se vymění za nový. Již je zahrnut v **Umístit**; nepřičítejte jej znovu. |

Podržte prostřední tlačítko myši pro rozhlížení a používejte běžné klávesy pohybu a skoku. Pohyb hráče nepřesouvá schéma. Pokud jste se takto pohnuli, **Zpět** zavře náhled místo opětovného otevření notebooku. Opuštění 500blokové oblasti náhledu jej rovněž zavře. Tím se nerozšiřuje povolený poloměr stavby.

## Režimy nahrazení

**Nahradit bloky** mění existující bloky jen tam, kde schéma něco umísťuje. **Úplné nahrazení** může také vyčistit buňky výslovně zaznamenané jako vzduch. Vynechaná buňka struktury `.nbt` není výslovný vzduch. Skrytý materiál se rovněž nezmění na vzduch. Ignorované bloky se také nezmění na vzduch.

Obě možnosti nahrazení mohou zničit bloky. Před potvrzením úplného nahrazení si přečtěte samostatnou kontrolu. Bloky s uloženými daty a chráněné polohy se stále ověřují. Obě možnosti dovolují odstranit obyčejnou prázdnou jednoduchou truhlu či sud jen poté, co server ověří nepřítomnost předmětů, tabulky kořisti, vlastního jména, zámku či jiných uložených dat. Neobsazené běžné postele lze odstranit, pokud jsou obě poloviny zahrnuty v potvrzeném plánu a server to povolí. Obyčejné očarovací stoly, nenastavené majáky, zvony a snímače denního světla také vyhovují, pokud nemají chráněná data a nejsou používány. Dvojité truhly a ostatní neschválené blokové entity zůstávají chráněny. Kontrola se před odstraněním opakuje; chráněné polohy zůstávají chráněny.

[Objednání stavby](realty.md) · [Obsah příručky](index.md)
