---
navigation:
  parent: "category-exchange.md"
  title: "Jednoduchá peněženka: nákup a prodej mincí"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Jednoduchá peněženka: nákup a prodej mincí

<ItemImage id="minecraft:gold_ingot" scale="2" />

Zůstatek USDT se zobrazuje celý s oddělením číslic pod 10 kvadrilionů USDT (10^25); od tohoto prahu se může zkrátit. Jde pouze o formát zobrazení.

## Váš první spotový obchod

1. Otevřete notebook a vyberte **Peněženka**. Stiskněte **Koupit** a vyberte libovolnou dostupnou minci. Výběrem řádku mince v peněžence místo toho otevřete graf; nevytvoříte příkaz.

2. Zadejte částku k utracení v herních USDT nebo množství zvolené mince, které chcete koupit. Druhé pole se aktualizuje podle aktuální kotace. Zkontrolujte obě hodnoty a stiskněte **Koupit**.

3. Pro prodej se vraťte do **Peněženka → Prodat** a vyberte minci. Zadejte množství a zkontrolujte celkovou částku USDT před stisknutím **Prodat**. Prodat lze pouze volný zůstatek. Obchody najdete v **Historie → Spot**.


## Čtení peněženky

**Celkové portfolio** zahrnuje herní USDT a ocenitelné držby. Chybí-li kotace, držba se vynechá z mezisoučtu, dokud se cena nevrátí; mince nezmizely. Součet se vždy zobrazuje celý s oddělením číslic, nikdy se zkrácenou jednotkou. Hodinová změna je samostatný údaj. Pomlčka znamená chybějící vhodné srovnání.

Připnuté mince zůstávají nahoře v peněžence a seznamu nákupu. Prodej zobrazuje pouze mince s kladným volným zůstatkem, i pokud je skrytá mince připnuta. Otevřete minci pro kontrolu jejího grafu (den, týden, měsíc či rok) nebo připnutí. **Odeslat** otevře převod jinému hráči, nikoli prodej.


Kliknutím na ikonu mince či její cenu v záhlaví grafu jednoduchého režimu otevřete stejný dialog informací o minci jako tlačítkem Informace v pokročilém zobrazení. Tím nezahájíte obchod ani nezměníte připnutí.

## Přepínání zobrazení

Zvolte **Nastavení → Pokročilé zobrazení** pro limitní příkazy a futures. Obě zobrazení používají stejnou herní peněženku a historii. Spotové nákupy páku nepoužívají.

Rozhraní si pamatuje navigaci, intervaly grafu a ovládání příkazů. Zadané částky a neodeslané transakce se automaticky neobnovují.


## Odměna za úspěch burzy

Získaná netheritová úroveň burzy ruší poplatek za převody vlastníka mezi hráči a zvyšuje osobní limit futures ze 125× na 150×. Běžné převody používají poplatek 2% (zaokrouhlený dolů podle přesnosti aktiva); odměna nemění obchodní ceny ani poplatky ostatních hráčů. Viz [Úspěchy](achievements.md).

Live Crypto je na serveru ve výchozím stavu povoleno. Krátký výpadek připojení zachovává potvrzené ceny nejvýše po nastavenou dobu čerstvosti (výchozí 10 sekund včetně hranice). Klidné spotové páry lze znovu potvrdit čerstvým oficiálním údajem se stejným ID posledního obchodu a cenou. Futures zachovávají skutečnou poslední obchodní cenu pomocí ověřeného snímku poskytovatele a stále vyžadují nezávisle čerstvou mark cenu. Původní čas transakce zůstává. Neúspěšná, zastaralá či rozporná odpověď nemůže obnovit potvrzení. Pozastavené páry a vypršelá potvrzení neopravňují k příkazům; poslední přijaté či přibalené referenční ceny pak slouží jen k zobrazení. Nový svět bez sítě používá přibalené referenční ceny do obnovení živých dat. Po dvou čerstvých potvrzeních spotového zdroje se čekající živé příkazy kontrolují i při nezměněné ceně. Zpožděné odpovědi nesmí přepsat novější přijaté ceny. Správce může výslovně vypnout Live Crypto pro běžné spotové nákupy/prodeje za pevné ceny; pokročilé spotové příkazy a futures zůstanou nedostupné.

Mod požaduje spotová metadata pouze pro svých 20 podporovaných mincí, komprimuje tržní odpovědi a omezuje čekací dobu sítě. Časový limit přenosu či reset spojení může vyvolat jedno přepnutí na jiný oficiální spotový server Binance; omezení poskytovatele, limity požadavků, neplatné odpovědi ani zrušené požadavky přepnutí nevyvolají. Úspěšná změna zachovává oficiální zdroj cen po aktuální relaci.

Při dočasně zamrzlém připojení zůstává již načtená svíčková historie viditelná ve stejné otevřené peněžence. Zvolená mince, trh, interval a pozice posunu historií se zachovají. Nové svíčky se nevymýšlejí; načítání další historie pokračuje po obnově. Výslovné vypnutí Live Crypto zachová existující chování pevných cen.

## Související články

- [Spot: obchodování mincí za tržní či limitní cenu](exchange_spot.md)
- [Futures: otevření a uzavření pozice](exchange_futures.md)
- [Portfolio: volné prostředky, rezervy a pozice](exchange_portfolio.md)
- [Historie: vyhledání transakce](exchange_history.md)
- [Výplaty z těžby](payouts.md)

[Příručka peněženky](category-exchange.md)
