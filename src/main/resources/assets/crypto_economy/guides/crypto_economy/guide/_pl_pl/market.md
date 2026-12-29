---
navigation:
  parent: "category-shop.md"
  title: "Interfejsy rynku"
  icon: "crypto_economy:market_interface"
  position: 130
item_ids:
  - "crypto_economy:market_interface"
  - "crypto_economy:advanced_market_interface"
  - "crypto_economy:me_market_interface"
---

# Interfejsy rynku

Po zainstalowaniu opcjonalnego Jade wskazanie należącego do gracza interfejsu rynku, interfejsu ME, podstawowej koparki, koparki ASIC lub dowolnej połowy koparki serwerowej wyświetla faktycznego właściciela bloku na zielono. Nie jest to odbiorca wypłat z kopania. Mod działa także bez Jade.

<Row>
  <ItemImage id="crypto_economy:market_interface" scale="2" />

  <ItemImage id="crypto_economy:advanced_market_interface" scale="2" />

  <ItemImage id="crypto_economy:me_market_interface" scale="2" />
</Row>

Interfejs rynku kupuje zapas dla właściciela i sprzedaje dozwolone towary wejściowe. Próbka określa, co kupować; sama próbka nie jest zapasem sprzedażowym.

**Zwykły i zaawansowany interfejs rynku mogą kupować i sprzedawać przedmiot tylko wtedy, gdy właściciel bloku zbadał go w sklepie. Jeśli przedmiot nie jest zbadany, zakup ani sprzedaż nie zadziałają.**

Oba interfejsy korzystają z reguł sprzedaży sklepu: tylko nieuszkodzone towary, w tym pełna wewnętrzna trwałość kart GPU i kaset do kopania. Dozwolony zaklęty przedmiot daje podstawową cenę katalogową, bez premii. Przedmioty bez ceny oraz o niezgodnych własnych danych lub zawartości nadal są wykluczone; próbki zakupowe i badania nie zmieniają się.

## Kto jest właścicielem bloku?

Gracz, który postawił dowolny interfejs, jest jego właścicielem. Interfejs sprawdza jego badania w sklepie, przekazuje wpływy ze sprzedaży do jego portfela i finansuje zakupy z tego portfela. Tylko właściciel może zmienić próbkę lub ustawienia. Rozpoczęcie wydobywania bloku pokazuje nazwę właściciela nad paskiem szybkiego dostępu.

Inny gracz nie może wydobyć twojego interfejsu ręką ani narzędziem. Jako właściciel użyj kilofa, aby szybciej zebrać blok; goła ręka też działa. Zaawansowany interfejs ma twardość kamienia. Jeśli transakcja nadal oczekuje, poczekaj na jej zakończenie przed zniszczeniem bloku.

Wypadający przedmiot interfejsu wyświetla poprzedniego właściciela na zielono. Ponowne postawienie przypisuje nowego stawiającego jako właściciela; kosmetyczna nazwa nie przenosi starego portfela ani ustawień.

## Wybierz interfejs

| Blok | Wejście / wyjście | Docelowy zapas do |
| --- | --- | --- |
| Zwykły | 1 / 1 | 64 |
| Zaawansowany | 9 / 9 | 576 |
| ME | Katalog tylko do odczytu / pobieranie | Aktualnie dostępna do zakupu ilość |

## Skonfiguruj uzupełnianie

1. Umieść żądany przedmiot w polu próbki. Ustaw zapas docelowy stosowny do wyjścia i budżetu.
2. Sprawdź Kup po wybraniu lub zmianie próbki. Włącz go, gdy blok może wydawać USDT. Sprzedaj oddzielnie kontroluje towary wejściowe.
3. Jeśli uzupełnianie ustanie, sprawdź badanie, saldo, miejsce na wyjściu i aktualny zapas względem celu.

Jeśli blok nie potrafi uzgodnić przywróconego zakupu lub sprzedaży z potwierdzeniem portfela, wstrzymuje operację. Nie wydaje ponownie zakupu ani nie zwraca towarów sprzedaży na podstawie domysłu. Poproś administratora o sprawdzenie bloku; zniszczenie nie służy odzyskiwaniu.

## Powtórz konfigurację

Karta konfiguracji kopiuje próbkę, cel i przełączniki. Nie powiela przedmiotów na wyjściu ani pieniędzy w portfelu.

<RecipesFor id="crypto_economy:market_interface" fallbackText="" />

<RecipesFor id="crypto_economy:advanced_market_interface" fallbackText="" />

## Interfejs rynku ME

Zakupy są wyłączone przy każdym nowym postawieniu. Kliknij blok prawym przyciskiem z obiema pustymi rękami jako jego właściciel, aby włączyć lub wyłączyć zakupy. Przy wyłączeniu nie udostępnia się zapasu ani nie przyjmuje nowych zakupów. Przełącznik jest zapisywany w postawionym bloku, ale nie przechodzi do następnego właściciela przez wypadający przedmiot. Sieci magazynowe i rury nie przekazują tożsamości gracza do ogólnego interfejsu przedmiotów: chroń włączony blok i podłączoną sieć przed nieuprawnionym dostępem, ponieważ automatyzacja wydaje środki portfela gracza, który postawił blok.

Zwykła anulowana transakcja może usunąć tylko własny potwierdzony ostatni, niezatwierdzony wpis rezerwacji, gdy nic po nim nie następuje; nie usuwa się zakupu, historycznej transakcji ani niepewnej rezerwacji. Przeplatane anulowania zachowują trwałe wpisy zwolnienia. Limit bezpieczeństwa 250 000 zachowanych anulowań innych niż ostatnie wstrzymuje nowe rezerwacje ogólne, nie AE2 ani inne operacje portfela; istniejące rezerwacje nadal mogą być rozliczane. Limity zapisu na tick chronią responsywność serwera; bezpośrednie żądania AE2 pobierają co najwyżej ilość możliwą do reprezentacji w jednej operacji, nawet gdy wyświetlana ilość katalogowa jest większa. Jeśli potrzebne jest odzyskiwanie, poproś uprawnionego operatora o sprawdzenie wpisów, zamiast edytować dziennik.

Interfejs rynku ME to wirtualny katalog sklepu wyłącznie do pobierania. Podłącz magistralę magazynowania ME z AE2 albo inny zgodny system automatyzacji przedmiotów do dowolnej ściany. W AE2 używaj jednej magistrali magazynowania na wirtualny katalog właściciela w sieci: wiele podłączeń może sumować te same dostępne ilości, ale nie może dwukrotnie wydać środków wspólnego portfela. AE2 jest opcjonalne; zwykły interfejs przedmiotowy NeoForge jest dostępny bez niego. Podgląd przedmiotów Jade może go odczytywać bez kupowania.

Oferowane są wyłącznie aktualnie dozwolone zbadane przedmioty gracza, który postawił blok. Wyświetlana ilość to liczba możliwa do zakupu z dostępnych USDT właściciela po obecnej cenie sklepu; wszystkie przedmioty i interfejsy współdzielą portfel, więc tych oddzielnych ilości nie można kupić jednocześnie. Niepodzielne pakiety o ułamkowej cenie centa są sprzedawane tylko jako całe pakiety, bez zaokrąglania ceny. Wkładanie i sprzedaż są odrzucane. Nie ma fizycznego ekwipunku ani niezależnego salda do powielania.

Symulowane zapytania AE2 nie dokonują zakupu. Inni klienci transakcyjni przedmiotów rezerwują dokładną cenę przed próbnym pobraniem; zwykłe przerwanie ją zwalnia, a zakupem staje się jedynie zatwierdzone pobranie. Serwer ogranicza rzeczywiste i próbne żądania na tick dla ochrony wydajności. Po przerwaniu niepewny nieopłacony/niedostarczony transfer nie jest zgadywany na podstawie zewnętrznego magazynu: trwale zapisana nierozstrzygnięta rezerwa jest wstrzymywana do rozstrzygnięcia przez operatora. Żaden mod nie może zagwarantować, że oddzielny mod magazynowy samodzielnie zapisał przeniesiony przedmiot po awarii. Administrator może sprawdzić sporne rezerwy za pomocą `/crypto_economy me_market recovery list` i rozstrzygnąć potwierdzony wynik poleceniami pobrania/zwolnienia wymagającymi potwierdzenia.

Tylko właściciel może zniszczyć blok ręką; automatyzacja używa portfela tego właściciela. Wypadający blok pokazuje poprzedniego właściciela na zielono, tak jak zwykłe i zaawansowane interfejsy; nowy gracz stawiający blok zostaje jego właścicielem. Nowy blok można oddzielnie wyłączyć w konfiguracji serwera.

Wytwórz jeden interfejs rynku ME z czterech zaawansowanych interfejsów rynku (rogi), trzech sztabek netherytu, gwiazdy Netheru (środek) i płyty głównej laptopa (dolny środek). Jeśli kamień jest zbadany i kosztuje 0,01 USDT, saldo 0,64 USDT udostępnia 64 kamienie. Każdy dozwolony przedmiot działa według tej samej reguły.

<RecipesFor id="crypto_economy:me_market_interface" fallbackText="" />

## Powiązane artykuły

- [Badanie, kupno i sprzedaż](shop.md)
- [Karta konfiguracji](config_card.md)

[Sklep i automatyzacja](category-shop.md)
