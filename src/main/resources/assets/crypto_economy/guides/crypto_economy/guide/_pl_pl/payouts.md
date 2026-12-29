---
navigation:
  parent: "category-mining.md"
  title: "Wypłaty z kopania"
  icon: "minecraft:gold_nugget"
  position: 110
---

# Wypłaty z kopania

<ItemImage id="minecraft:gold_nugget" scale="2" />

Koparka produkuje jedną wybraną monetę dla wskazanego odbiorcy. Wydobyta moneta nie jest automatycznie sprzedawana za USDT.

Każda skopiowana koparka otrzymuje własną tożsamość kopania. Skopiowana nieopłacona praca nie jest liczona ponownie; zachowywany jest sprzęt, zużycie i ustawienia. Zwykłe przeniesienie bloku zachowuje pierwotny niedokończony okres, jeśli odpowiada zapisowi serwera.

## Odczytaj ekran wypłat

| Kwota | Znaczenie |
| --- | --- |
| Wyprodukowano | Cała wygenerowana ilość monety |
| Wypłacono | Już zaksięgowano odbiorcy |
| Wyprodukowano − wypłacono | Kwota wciąż oczekująca na zaksięgowanie |

## Gdy saldo się nie zmienia

1. W urządzeniu sprawdź wybraną monetę i odbiorcę. Na laptopie znajdź tę samą monetę w Wypłatach z kopania.
2. Odczekaj pełne okno kopania: 1 200 działających ticków gry to około minuta przy 20 TPS. Wstrzymany lub wolny świat wymaga więcej czasu rzeczywistego.
3. Porównaj produkcję i wypłaty, następnie sprawdź saldo monety, nie saldo USDT. Aby uzyskać USDT, sprzedaj monetę na Spot.

Jeśli **Wyprodukowano** wyprzedza **Wypłacono**, niektóre monety nadal mogą należeć do otwartego okna kopania. Jeśli zaksięgowanie zakończonego okna się nie powiedzie, koparka kolejkuje niezaksięgowaną kwotę do następnej próby po 600 tickach świata (około 30 sekund przy 20 TPS). Sprawdź [historię transakcji](exchange_history.md) tego samego odbiorcy, zamiast traktować oczekującą kwotę jako dostępną do wydania.

## Ustawienia kopania serwera

W **Ustawienia serwera → Kopanie** mnożnik wypłat domyślnie wynosi 1× i może mieć wartość od 0,1× do 100×. Wpływa na nowo naliczane monety ze wszystkich koparek, nie na pobór energii, zużycie, ulepszenia szybkości lub efektywności ani już naliczoną produkcję. Wyłączenie kopania zatrzymuje naliczanie, pobór FE i zużycie, a także blokuje nowy handel i badanie sprzętu kopania. Ponowne włączenie zachowuje zainstalowane komponenty, wcześniejsze badania i oczekujące wpływy.

## Przykład: jedna moneta, jedna godzina

Domyślnie przy ciągłym zasilaniu jeden RTX 2060 Super o mocy 32 MH/s daje nominalną produkcję 0,01 BTC na godzinę. ASIC o mocy 96 MH/s ma trzykrotnie większą nominalną produkcję: 0,03 BTC. Rzeczywista produkcja może się różnić.


## Osiągnięcie kopania

Tylko potwierdzone wypłaty zwiększają postęp osiągnięć kopania. Wartość USDT ustala się według ceny w momencie wypłaty; późniejsze zmiany kursu jej nie zmieniają. Starsze wypłaty bez zapisanego kursu nie otrzymują szacowanej wartości USDT. Zobacz [Osiągnięcia](achievements.md).

## Powiązane artykuły

- [Giełda kryptowalut](exchange.md)

[Kopanie i wypłaty](category-mining.md)
