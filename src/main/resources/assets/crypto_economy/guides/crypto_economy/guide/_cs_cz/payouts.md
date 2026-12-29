---
navigation:
  parent: "category-mining.md"
  title: "Výplaty z těžby"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Výplaty z těžby

<ItemImage id="minecraft:gold_nugget" scale="2" />

Těžař produkuje jednu zvolenou minci pro vybraného příjemce. Vytěžená mince se automaticky neprodává za USDT.

Každý zkopírovaný těžař dostává vlastní identitu těžby. Zkopírovaná nevyplacená práce se nezapočítává znovu; hardware, opotřebení a nastavení se zachovávají. Běžné přemístění bloku uchová původní nedokončené období, pokud odpovídá záznamu serveru.

## Čtení obrazovky výplat

| Množství | Význam |
| --- | --- |
| Vyprodukováno | Celkové množství vytvořené mince |
| Vyplaceno | Již připsáno příjemci |
| Vyprodukováno − vyplaceno | Množství stále čekající na připsání |

## Když se zůstatek nemění

1. Na stroji zkontrolujte zvolenou minci a příjemce. V notebooku se podívejte na stejnou minci ve Výplatách z těžby.
2. Vyčkejte celé období těžby: 1 200 běžících herních tiků je přibližně jedna minuta při 20 TPS. Pozastavený nebo pomalý svět trvá v reálném čase déle.
3. Porovnejte vyprodukováno a vyplaceno, pak ověřte zůstatek mince, nikoli USDT. Pro získání USDT prodejte minci na spotu.

Pokud **Vyprodukováno** převyšuje **Vyplaceno**, některé mince mohou stále patřit do otevřeného období těžby. Pokud připsání dokončeného období selže, těžař zařadí nevyplacený kredit k dalšímu pokusu po 600 ticích světa (přibližně 30 sekund při 20 TPS). Ověřte [historii transakcí](exchange_history.md) stejného příjemce místo počítání čekající částky jako utratitelné.

## Nastavení těžby serveru

V **Nastavení serveru → Těžba** je výchozí násobitel výplaty 1× a rozsah 0,1× až 100×. Ovlivňuje nově získané mince všech těžařů, nikoli spotřebu, opotřebení, vylepšení rychlosti či účinnosti ani dříve získanou produkci. Vypnutí těžby zastaví získávání mincí, spotřebu FE a opotřebení a zablokuje nové obchody a výzkum těžebního vybavení. Opětovné povolení zachová nainstalované součásti, předchozí výzkum a čekající výplaty.

## Příklad: jedna mince, jedna hodina

Při výchozím nastavení, nepřetržitém napájení má jedna RTX 2060 Super při 32 MH/s jmenovitý výnos 0,01 BTC za hodinu. ASIC při 96 MH/s má trojnásobný jmenovitý výnos: 0,03 BTC. Skutečná produkce se liší.


## Úspěchy těžby

Postup těžebních úspěchů přidávají pouze potvrzené výplaty. Hodnota USDT se zafixuje cenou v době výplaty; pozdější změny burzy ji nepřecení. Starším výplatám bez zaznamenané kotace se nepřiřazuje odhadovaná hodnota USDT. Viz [Úspěchy](achievements.md).

## Související články

- [Kryptoburza](exchange.md)

[Těžba a výplaty](category-mining.md)
