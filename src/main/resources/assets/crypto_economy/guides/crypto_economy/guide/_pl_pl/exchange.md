---
navigation:
  parent: "category-exchange.md"
  title: "Prosty portfel: kupno i sprzedaż monet"
  icon: "minecraft:gold_ingot"
  position: 140
---

# Prosty portfel: kupno i sprzedaż monet

<ItemImage id="minecraft:gold_ingot" scale="2" />

Saldo USDT jest wyświetlane w pełni z grupowaniem cyfr poniżej 10^25 USDT; na tym progu lub powyżej może być skracane. Dotyczy to wyłącznie formatu wyświetlania.

## Pierwsza transakcja spot

1. Otwórz laptopa i wybierz **Portfel**. Naciśnij **Kup** i wybierz dowolną monetę dostępną do zakupu. Wybranie wiersza monety w portfelu zamiast tego otwiera wykres; nie składa zlecenia.

2. Wpisz kwotę do wydania w USDT w grze lub ilość wybranej monety do zakupu. Drugie pole aktualizuje się według bieżącej ceny. Sprawdź obie liczby, a następnie naciśnij **Kup**.

3. Aby sprzedać, wróć do **Portfel → Sprzedaj** i wybierz monetę. Wpisz ilość do sprzedaży i sprawdź sumę USDT przed naciśnięciem **Sprzedaj**. Sprzedać można tylko wolne saldo. Znajdź transakcje w **Historia → Spot**.


## Odczytywanie portfela

**Cały portfel** obejmuje USDT w grze i aktywa, które można wycenić. Jeśli brakuje notowania, dane aktywo jest pomijane w sumie częściowej do czasu powrotu ceny; monety nie zniknęły. Suma jest zawsze wyświetlana w całości z grupowaniem cyfr, nigdy z jednostką skróconą. Zmiana godzinowa to oddzielna liczba. Kreska oznacza brak odpowiedniego porównania.

Przypięte monety pozostają u góry portfela i listy Kup. Sprzedaj pokazuje wyłącznie monety z dodatnim wolnym saldem, nawet gdy ukryta moneta jest przypięta. Otwórz monetę, aby sprawdzić jej wykres (dzień, tydzień, miesiąc lub rok) albo ją przypiąć. **Wyślij** otwiera przelew do innego gracza, nie sprzedaż.


Kliknij ikonę monety lub cenę w nagłówku wykresu w trybie prostym, aby otworzyć to samo okno informacji, co przyciskiem Informacje w trybie zaawansowanym. Nie rozpoczyna to transakcji ani nie zmienia przypięcia.

## Przełączanie widoków

Wybierz **Ustawienia → Widok zaawansowany**, aby korzystać ze zleceń z limitem i kontraktów. Oba widoki używają tego samego portfela i historii w grze. Zakupy spot nie używają dźwigni.

Interfejs zapamiętuje nawigację, okresy wykresu i ustawienia zleceń. Wpisane kwoty ani nieprzesłane transakcje nie są automatycznie wznawiane.


## Nagroda za osiągnięcie giełdy

Zdobyty poziom Netherytu w Giełdzie usuwa opłatę za przelewy między graczami właściciela i podnosi jego osobisty limit kontraktów ze 125× do 150×. Zwykłe przelewy mają opłatę 2% (zaokrąglaną w dół zgodnie z precyzją aktywa); nagroda nie zmienia cen handlowych ani opłat innych graczy. Zobacz [Osiągnięcia](achievements.md).

Live Crypto jest domyślnie włączone na serwerze. Krótka awaria połączenia zachowuje już potwierdzone ceny najwyżej przez skonfigurowane okno aktualności (domyślnie 10 sekund, łącznie z granicą). Pary spot o małej aktywności można ponownie potwierdzić świeżą obserwacją oficjalną z tym samym identyfikatorem i ceną ostatniej transakcji. Kontrakty zachowują faktyczną cenę ostatniej transakcji na podstawie sprawdzonego obrazu dostawcy i nadal wymagają niezależnie aktualnej ceny mark. Pierwotny czas transakcji pozostaje zachowany. Nieudana, przestarzała lub sprzeczna odpowiedź nie może odnowić potwierdzenia. Wstrzymane pary i wygasłe potwierdzenia nie autoryzują zleceń; ostatnie zaakceptowane lub dołączone ceny referencyjne służą wtedy wyłącznie do wyświetlania. Nowy świat bez sieci używa dołączonych cen referencyjnych do powrotu bieżących danych. Po dwóch świeżych potwierdzeniach strumienia spot oczekujące zlecenia są sprawdzane nawet przy niezmienionej cenie. Opóźnione odpowiedzi nie mogą nadpisać nowszych zaakceptowanych cen. Administrator może jawnie wyłączyć Live Crypto dla zwykłego kupna/sprzedaży spot po stałych cenach; zaawansowane zlecenia spot i kontrakty pozostają niedostępne.

Mod pobiera metadane spot tylko dla 20 obsługiwanych monet, kompresuje odpowiedzi rynku i ogranicza czas oczekiwania na sieć. Przekroczenie czasu połączenia lub jego zerwanie może spowodować jednokrotne przełączenie na inny oficjalny host Binance Spot; ograniczenia dostawcy, limity zapytań, nieprawidłowe odpowiedzi i anulowane żądania nigdy nie wywołują przełączenia. Udane przełączenia zachowują oficjalne źródło cen na bieżącą sesję.

Przy chwilowym zamrożeniu połączenia wczytana historia świec pozostaje widoczna w tym samym otwartym portfelu. Zachowywane są wybrana moneta, rynek, interwał i pozycja przewijania historii. Nowe świece nie są wymyślane; wczytywanie dalszej historii wraca po odzyskaniu połączenia. Jawne wyłączenie Live Crypto zachowuje dotychczasowe działanie stałych cen.

## Powiązane artykuły

- [Spot: handel monetami po cenie rynkowej lub z limitem](exchange_spot.md)
- [Kontrakty: otwieranie i zamykanie pozycji](exchange_futures.md)
- [Portfel: wolne środki, rezerwy i pozycje](exchange_portfolio.md)
- [Historia: znajdź transakcję](exchange_history.md)
- [Wypłaty z kopania](payouts.md)

[Poradnik portfela](category-exchange.md)
