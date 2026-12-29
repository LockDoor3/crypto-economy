---
navigation:
  parent: "category-shop.md"
  title: "Výzkum, nákup a prodej"
  icon: "minecraft:emerald"
  position: 120
---

# Výzkum, nákup a prodej

<ItemImage id="minecraft:emerald" scale="2" />

Cena říká, kolik stojí jeden předmět. Značka výzkumu říká, zda jej můžete koupit. Jde o dvě samostatné kontroly.

Je-li Jade nainstalovaný na klientovi, při pohledu na blok se přímo pod názvem zobrazí jeho hodnota v obchodě a váš vlastní stav výzkumu (zelená fajfka nebo červený křížek). Bloky bez ceny nemají cenový řádek. V nastavení klienta lze ceny bloků v Jade zapnout či vypnout nezávisle na cenách mimo obchod.

Zůstatek USDT se zobrazuje celý s oddělením číslic až do jednoho bilionu USDT (10^12) včetně; zkracuje se pouze nad tímto prahem. Jde pouze o formát zobrazení.

## Od hledání k nákupu

1. Najděte předmět podle názvu či kategorie. Ověřte jednotkovou cenu a značku výzkumu.
2. Pokud je zamčený, otevřete podmínky výzkumu. Běžné předměty mohou přijímat celý stoh nebo jeden předmět s poplatkem. Speciální vybavení může mít vlastní poplatek a předpoklad.
3. Po odemčení vyberte množství a ověřte součet před zaplacením.

Před zahájením nákupu, výzkumu či prodeje v obchodě odložte vše z kurzoru do slotu. Předměty můžete mezi sloty stále přesouvat běžným způsobem.

Normální kliknutí na kartu prozkoumaného předmětu koupí **jeden předmět do hlavního inventáře**, nikoli na kurzor. Shift+klik kupuje až jeden stoh podle financí, místa a celých oceněných balíčků. Pro vlastní množství klikněte na kartu s Ctrl; použijte to, když jeden předmět nelze ocenit v celých centech.

## Proč tato cena?

Ocenění receptů srovnává cenu přísad na vyrobený předmět, nikoli pouze na jednu výrobu. Vítězí nejlevnější platná cesta, pokud se nepoužije pevná cena či cena přepsaná ve světě.

Pokud je odvozená jednotková cena pod jedním centem, pro výstup se automatická nabídka ani výzkum nezobrazí. Výslovná pevná cena či vlastní cena světa může nabídku přesto definovat. Obchod si pamatuje kategorii, řazení a filtr jen prozkoumaných položek.

## Prodej bez záměny zkratek

Vložte způsobilý prozkoumaný předmět do prodejního slotu pro ruční prodej. Shift + levé kliknutí na prodejný stoh inventáře je zkratka prodeje, nikoli způsob přesunu do úložiště.

**Co mohu prodat?** Ruční prodejní slot, rychlý i automatický prodej vyžadují nepoškozený předmět. GPU či těžební kazeta musí mít také plnou vnitřní odolnost. Například způsobilý očarovaný meč s plnou odolností se prodá přesně za katalogovou cenu meče: očarování nepřidává bonus. Předmět musí mít cenu a ostatní data jako vlastní jméno či uložený obsah musí stále odpovídat katalogovému vzorku. Výzkum používá existující pravidla.

## Když prodej čeká

Pokud by prodej překročil limit virtuálního zůstatku USDT, předměty zůstanou rezervovány, dokud se nevejde celá platba; obchod je nepřevezme podruhé. Přerušený prodej, který nelze ověřit, zůstane místo toho pozastaven. Další obchody v obchodě daného hráče čekají na čekající prodej; ostatní hráči a aplikace nejsou uzamčeny.

## Reset výzkumu

Hráč s povolenými cheaty ve hře pro jednoho hráče nebo oprávněním operátora úrovně 2 či vyšší na serveru může změnit vlastní výzkum. `/crypto_economy shop unlearn minecraft:stone` zapomene kámen; `/crypto_economy shop unlearn *` vymaže celý **váš** výzkum obchodu. Žádný příkaz neprodává předměty ani nevrací peníze. Ostatní hráči si výzkum ponechají.


## Úspěchy a viditelnost obchodu

Filtr Neprozkoumáno zobrazuje také předměty bez ceny. Hromadné Skrytí vedle Záložek v JEI je vratné a zachovává ručně skryté položky. Vypnutí těžby odstraní z obchodu GPU, kazety, sestavy, serverové těžaře a související vylepšení; historie výzkumu zůstane. Pro získanou netheritovou úroveň obchodu vyžaduje běžný výzkum stohu 64 kusů 16 předmětů a příplatek za jeden nestohovatelný předmět odpovídá jednomu místo čtyř kusů. Zvláštní výzkum a nákupní/prodejní ceny zůstávají beze změny. Viz [Úspěchy](achievements.md).

Vysušený ghast je v Minecraftu 26.3 záměrně bez ceny; jeho recept neobnovuje cenu obchodu.

Obyčejné ohňostrojové rakety s dobou letu 1, 2 a 3 mají samostatné ceny podle skutečných přísad receptu; výzkum sdílejí. Rakety s výbuchovými efekty či neodpovídajícími vlastními daty se neobchodují.

Otevři Historii a zobraz potvrzené transakce obchodu. Vše spojuje nákupy a prodeje; pro každý směr se uchovává až 100 skupin. Transakce se stejným ID předmětu a směrem během pevných 60 sekund od první transakce se sloučí s přesným množstvím a celkovou částkou. Platby se stále vypořádávají okamžitě. Starší nebo nedostupné údaje mohou způsobit neúplnost historie.

## Související články

- [Tržní rozhraní](market.md)

[Obchod a automatizace](category-shop.md)
