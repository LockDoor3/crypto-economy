---
navigation:
  parent: "category-mining.md"
  title: "Podstawowa koparka"
  icon: "crypto_economy:basic_mining_rig"
  position: 80
item_ids:
  - "crypto_economy:basic_mining_rig"
---

# Podstawowa koparka

<ItemImage id="crypto_economy:basic_mining_rig" scale="2" />

Zacznij od jednej sprawnej karty graficznej. Dodanie kart zwiększa moc obliczeniową i zapotrzebowanie koparki na energię w każdym ticku.

Leje i zgodne rury przedmiotowe mogą wkładać sprawne karty graficzne z dowolnej strony, nawet przy włączonej koparce. Wyłącz koparkę, aby wyjąć kartę.

## Pierwsze uruchomienie

1. Dostarcz FE do koparki i umieść sprawną kartę graficzną w gnieździe obliczeniowym.
2. Wybierz monetę i sprawdź odbiorcę wypłaty przed włączeniem urządzenia.
3. Sprawdzaj produkcję razem z energią. Jeśli koparka ciągle się zatrzymuje, sprawdź zasilanie FE i tryb redstone.

## Dwa przykłady bez modyfikacji

| Zainstalowane karty graficzne | MH/s | Łączne FE/t |
| --- | --- | --- |
| 1 × RTX 2060 Super | 32 | 120 |
| 6 × CMP 170HX | 1 458 | 4 520 |

## Dobierz przyłącze zasilania

Te sumy obejmują już pobór obudowy 20 FE/t. Domyślny bufor 35 000 FE magazynuje energię; nie jest to ilość energii produkowanej lub potrzebnej koparce w każdym ticku.

## Nominalna godzinowa produkcja kopania

Jedna moneta naraz, ciągłe zasilanie, ustawienia domyślne, bez ulepszeń i 20 ticków na sekundę. Przykłady pokazują wirtualne monety, nie USDT ani gwarantowane wypłaty.

| Konfiguracja | BTC / godz. | ETH / godz. |
| --- | --- | --- |
| 1 × RTX 2060 Super | 0,01 | ⅓ |
| 6 × CMP 170HX | 0,455625 | 15,1875 |

<RecipesFor id="crypto_economy:basic_mining_rig" fallbackText="" />


**Netheryt w kopaniu:** uprawniona podstawowa koparka pierwotnego właściciela mieści do 96 kart szybkości zamiast 64 przy ustawieniach domyślnych; karty 65–80 dodają po 5 punktów procentowych do podstawowego poboru energii (pomarańczowy), a 81–96 po 10 (czerwony). Domyślny bufor nie zmienia się z osiągnięciami. Zobacz [Osiągnięcia](achievements.md).

## Powiązane artykuły

- [Karty graficzne](gpu.md)
- [Wypłaty z kopania](payouts.md)

[Kopanie i wypłaty](category-mining.md)
