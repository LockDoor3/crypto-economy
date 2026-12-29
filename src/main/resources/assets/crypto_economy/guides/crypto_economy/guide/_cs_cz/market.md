---
navigation:
  parent: "category-shop.md"
  title: "Tržní rozhraní"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Tržní rozhraní

S volitelně nainstalovaným Jade se při zaměření na vlastněné tržní rozhraní, rozhraní ME, základní těžební sestavu, ASIC nebo kteroukoli polovinu serverového těžaře zobrazí skutečný vlastník bloku zeleně. Nejde o příjemce výplaty těžby. Mod funguje také bez Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Tržní rozhraní nakupuje zásoby pro vlastníka a prodává způsobilé vstupní zboží. Vzorek určuje, co nakoupit; samotný vzorek není prodejní zásoba.

**Běžné i pokročilé tržní rozhraní mohou předmět koupit a prodat pouze po jeho výzkumu vlastníkem bloku v obchodě. Pokud předmět není prozkoumán, nebude fungovat nákup ani prodej.**

Obě rozhraní používají pravidla prodeje obchodu: pouze nepoškozené zboží, včetně plné vnitřní odolnosti GPU a těžebních kazet. Způsobilý očarovaný předmět přinese základní katalogovou cenu bez příplatku. Předměty bez ceny a neodpovídající vlastní data či obsah jsou stále vyloučeny; nákupní vzorky a výzkum se nemění.

## Kdo vlastní blok?

Hráč, který rozhraní položí, jej vlastní. Rozhraní kontroluje jeho výzkum v obchodě a výnosy z prodeje i prostředky na nákup směruje do jeho peněženky či z ní. Pouze vlastník může změnit vzorek nebo nastavení. Zahájením těžby bloku zobrazíte jméno vlastníka nad lištou předmětů.

Jiný hráč nemůže vaše rozhraní vytěžit rukou ani nástrojem. Vlastník může použít krumpáč pro rychlejší těžbu; holá ruka také funguje. Pokročilé rozhraní má tvrdost kamene. Pokud obchod ještě čeká, vyčkejte na dokončení před rozbitím bloku.

Vypadlý předmět rozhraní zobrazuje předchozího vlastníka zeleně. Opětovné položení přiřadí vlastnictví novému hráči; kosmetické jméno nepřenáší starou peněženku ani nastavení.

## Výběr rozhraní

| Blok | Vstup / výstup | Cílová zásoba až |
| --- | --- | --- |
| Běžné | 1 / 1 | 64 |
| Pokročilé | 9 / 9 | 576 |
| ME | Katalog pouze ke čtení / výdej | Aktuální dostupné množství dle zůstatku |

## Nastavení doplňování

1. Vložte požadovaný předmět do slotu vzorku. Nastavte cílovou zásobu podle výstupu a rozpočtu.
2. Po výběru či výměně vzorku zkontrolujte Nákup. Zapněte jej, až může blok utrácet USDT. Prodej ovládá vstupní zboží samostatně.
3. Pokud se doplňování zastaví, zkontrolujte výzkum, zůstatek, výstupní prostor a aktuální zásobu vůči cíli.

Pokud blok nemůže sladit obnovený nákup či prodej s potvrzením peněženky, operaci pozastaví. Nevydá další nákup ani nevrátí prodejní zboží na základě odhadu. Požádejte správce o kontrolu bloku; jeho rozbití není krok obnovy.

## Opakování nastavení

Konfigurační karta kopíruje vzorek, cíl a přepínače. Neduplikuje předměty ve výstupu ani peníze v peněžence.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## Tržní rozhraní ME

Nákupy jsou při každém novém položení vypnuté. Vlastník zapíná či vypíná nákup pravým kliknutím na blok s oběma rukama prázdnýma. Při vypnutí se nezpřístupní žádná zásoba a nepřijme nový nákup. Přepínač se ukládá s položeným blokem, ale přes vypadlý předmět se nepřenáší na dalšího vlastníka. Úložné sítě a potrubí nepředávají obecnému rozhraní předmětů identitu hráče: chraňte povolený blok a připojenou síť před neoprávněným přístupem, protože automatizace utrácí z peněženky hráče, který jej položil.

Standardní API předmětů používá výslovnou simulaci: kontrola a simulace jsou pouze ke čtení; skutečný výdej ověřuje aktuální dostupný zůstatek a zaznamená přesný debet před vrácením předmětů. Standardní sloty mají celočíselný limit počtu a jeden skutečný výdej respektuje limit stohu předmětu. Nativní úložiště AE2 zpřístupňuje vyšší množství. Až 32 skutečných nákupních volání na tik globálně a 24 na vlastníka chrání odezvu serveru; simulace tento rozpočet nespotřebovává.

Tržní rozhraní ME je virtuální katalog obchodu pouze pro výdej. Připojte úložnou sběrnici ME AE2 či jiný kompatibilní systém automatizace předmětů k libovolné straně. V AE2 používejte jednu úložnou sběrnici na virtuální katalog vlastníka v síti: více připojení může sečíst stejná dostupná množství, ale nemůže utratit sdílenou peněženku dvakrát. AE2 je volitelné; běžná schopnost manipulace s předměty NeoForge je dostupná i bez něj. Náhled předmětů Jade může tuto schopnost číst bez nákupu.

Nabízejí se pouze aktuálně způsobilé prozkoumané předměty hráče, který blok položil. Zobrazené množství odpovídá počtu dostupnému z volných USDT vlastníka za aktuální cenu obchodu; všechny předměty a rozhraní sdílejí stejnou peněženku, proto nelze koupit všechna tato samostatná množství současně. Nedělitelné balíčky se zlomkovými centy se prodávají jen celé bez zaokrouhlení cen. Vkládání a prodej jsou odmítnuty. Neexistuje fyzický inventář ani nezávislý zůstatek k duplikování.

Simulované dotazy AE2 a obecného API předmětů neprovádějí nákup. Skutečný výdej se trvale odečte ze sdílené peněženky před vrácením předmětů. Žádný mod nemůže zaručit, že samostatný úložný mod po pádu nezávisle uložil přenesený předmět. Nikdy ručně neupravujte žurnál peněženky. U obnovené nejednoznačné rezervy může správce použít /crypto_economy me_market recovery list a příkazy vypořádání/uvolnění vyžadující potvrzení.

Blok může rukou rozbít pouze vlastník; automatizace používá jeho peněženku. Vypadlý blok zobrazuje předchozího vlastníka zeleně, stejně jako běžné a pokročilé rozhraní; hráč, který jej nově položí, se stává vlastníkem. Nový blok lze nezávisle zakázat v nastavení serveru.

Vyrobte jedno tržní rozhraní ME ze čtyř pokročilých tržních rozhraní (rohy), tří netheritových ingotů, netherové hvězdy (střed) a základní desky notebooku (dolní střed). Pokud je kámen prozkoumán a stojí 0,01 USDT, zůstatek 0,64 USDT zpřístupní 64 kamenů. Každý způsobilý předmět se řídí stejným pravidlem.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Související články

- [Výzkum, nákup a prodej](shop.md)
- [Konfigurační karta](config_card.md)

[Obchod a automatizace](category-shop.md)
