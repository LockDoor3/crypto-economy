---
navigation:
  parent: "category-shop.md"
  title: "Badanie, kupno i sprzedaż"
  icon: "minecraft:emerald"
  position: 120
---

# Badanie, kupno i sprzedaż

<ItemImage id="minecraft:emerald" scale="2" />

Cena mówi, ile kosztuje jedna sztuka. Znacznik badania informuje, czy możesz ją kupić. To dwa oddzielne warunki.

Jeśli Jade jest zainstalowany na kliencie, spojrzenie na blok pokaże tuż pod jego nazwą wartość w sklepie i twój stan badań (zielony ptaszek lub czerwony krzyżyk). Bloki bez ceny nie mają wiersza z ceną. W ustawieniach klienta możesz włączyć lub wyłączyć ceny bloków w Jade niezależnie od cen poza sklepem.

Saldo USDT jest wyświetlane w całości z grupowaniem cyfr do jednego biliona USDT (10^12) włącznie; skracane jest dopiero powyżej tego progu. Dotyczy to wyłącznie formatu wyświetlania.

## Od wyszukiwania do zakupu

1. Znajdź przedmiot według nazwy lub kategorii. Sprawdź cenę jednostkową i znacznik badania.
2. Jeśli jest zablokowany, otwórz warunki badania. Zwykłe przedmioty mogą wymagać pełnego stosu lub jednej sztuki z opłatą. Sprzęt specjalny może mieć własną opłatę i wymóg wstępny.
3. Po odblokowaniu wybierz ilość i sprawdź sumę przed zapłatą.

Odłóż wszystko z kursora do pola przed rozpoczęciem zakupu, badania lub sprzedaży w sklepie. Nadal możesz przenosić przedmioty między polami jak zwykle.

Zwykłe kliknięcie karty zbadanego przedmiotu kupuje **jedną sztukę do głównego ekwipunku**, nie na kursor. Kliknięcie z wciśniętym Shift kupuje do jednego stosu, w granicach środków, miejsca i pełnych wycenionych pakietów. Aby wybrać ilość, kliknij kartę z wciśniętym Ctrl; użyj tego, gdy jednej sztuki nie można wycenić w pełnych centach.

## Skąd ta cena?

Wycena receptur porównuje koszt składników w przeliczeniu na wyprodukowany przedmiot, nie tylko na wytworzenie. Wygrywa najtańsza prawidłowa droga, chyba że obowiązuje stała cena lub cena ustawiona w świecie.

Jeśli wyliczona cena jednostkowa jest mniejsza niż jeden cent, dla wyniku nie wyświetla się automatyczna oferta ani badanie. Jawna stała cena lub nadpisanie w świecie nadal mogą określić ofertę. Sklep zapamiętuje kategorię, sortowanie i filtr wyłącznie zbadanych.

## Sprzedawaj bez mylenia skrótów

Umieść dozwolony zbadany przedmiot w polu sprzedaży ręcznej. Shift + lewy przycisk na stosie dostępnym do sprzedaży w ekwipunku jest skrótem sprzedaży, nie sposobem przeniesienia do magazynu.

**Co mogę sprzedać?** Pole sprzedaży ręcznej, szybka sprzedaż i sprzedaż automatyczna wymagają nieuszkodzonego przedmiotu. Karta graficzna lub kaseta do kopania musi mieć także pełną wewnętrzną trwałość. Na przykład dozwolony zaklęty miecz o pełnej trwałości sprzedaje się dokładnie za cenę katalogową miecza: zaklęcia nie dodają premii. Przedmiot musi mieć już cenę, a inne dane, np. nazwa własna lub zapisana zawartość, nadal muszą odpowiadać próbce katalogu. Badanie korzysta z istniejących reguł.

## Jeśli sprzedaż oczekuje

Jeśli sprzedaż przekroczyłaby limit wirtualnego salda USDT, jej przedmioty pozostają zarezerwowane do chwili, gdy zmieści się pełna płatność; sklep nie pobiera ich drugi raz. Przerwana sprzedaż, której nie można zweryfikować, pozostaje wstrzymana. Dalsze transakcje w sklepie tego gracza czekają na oczekującą sprzedaż; inni gracze i aplikacje nie są blokowani.

## Resetowanie badań

Gracz z włączonymi kodami w grze jednoosobowej lub uprawnieniami operatora na poziomie 2 lub wyższym na serwerze może zmienić własne badania. `/crypto_economy shop unlearn minecraft:stone` zapomina kamień; `/crypto_economy shop unlearn *` czyści wszystkie **twoje** badania sklepu. Żadne z tych poleceń nie sprzedaje przedmiotów ani nie wydaje zwrotu. Inni gracze zachowują swoje badania.


## Osiągnięcie sklepu i widoczność

Filtr Niezbadane pokazuje również przedmioty bez ceny. W JEI masowe Ukryj obok Zakładki jest odwracalne i zachowuje ręcznie ukryte przedmioty. Wyłączenie kopania usuwa ze sklepu GPU, kasety, koparki, koparki serwerowe i powiązane ulepszenia; historia badań pozostaje. Po zdobyciu Netherytu w Sklepie zwykłe badanie stosu 64 wymaga 16 sztuk, a dopłata za pojedynczą sztukę wynosi równowartość jednego przedmiotu zamiast czterech. Specjalne badania i ceny kupna/sprzedaży pozostają bez zmian. Zobacz [Osiągnięcia](achievements.md).

Wysuszony ghast celowo nie ma ceny w Minecraft 26.3; jego receptura nie dodaje ponownie ceny sklepowej.

Zwykłe rakiety fajerwerkowe o czasie lotu 1, 2 i 3 mają oddzielne ceny oparte na faktycznych składnikach receptury; ich badanie jest wspólne. Rakiety z efektami wybuchu lub niezgodnymi własnymi danymi nie są przedmiotem handlu.

Otwórz Historię, aby zobaczyć potwierdzone transakcje sklepu. Wszystkie łączy zakupy i sprzedaże; dla każdego kierunku zachowywanych jest do 100 grup. Transakcje z tym samym identyfikatorem przedmiotu i kierunkiem w ciągu stałych 60 sekund od pierwszej transakcji są grupowane z dokładną liczbą przedmiotów i łączną kwotą. Płatności nadal są rozliczane natychmiast. Starsze lub niedostępne dane mogą sprawić, że historia będzie niepełna.

## Powiązane artykuły

- [Interfejsy rynku](market.md)

[Sklep i automatyzacja](category-shop.md)
