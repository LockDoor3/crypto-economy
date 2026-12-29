---
navigation:
  parent: "category-realty.md"
  title: "Konfiguracja położenia"
  icon: "minecraft:compass"
  position: 30
---

# Konfiguracja położenia

<ItemImage id="minecraft:compass" scale="2" />

Użyj elementów sterowania podglądem do przesunięcia, obrócenia lub lustrzanego odbicia schematu. Wybierz **Ustawienia szybkości**, aby porównać tempo umieszczania i cenę robocizny nowych zleceń. Stare zlecenia zachowują zapisane stawki.

| Tryb | Bloki/s | USDT za blok |
| --- | --- | --- |
| Wolno | 4 | 5 |
| Normalnie | 10 | 15 |
| Szybko | 50 | 35 |
| Bardzo szybko | 200 bloków/s przy 20 TPS, partiami | 75 |
| Natychmiast | Zaczyna bez celowego oczekiwania; do 750 umieszczeń na tick serwera zależnie od budżetu czasu partii | 150 |

Użyj strzałki położenia dla jednego bloku lub przytrzymaj **Shift** i kliknij ją dla dziesięciu. Przesuwa to schemat, nie gracza. Granica położenia nadal obowiązuje.

## Odczytaj podgląd przed budowaniem

Zamknięcie listy materiałów otwartej z położenia wraca do tego samego podglądu położenia, nie do menu laptopa. Użyj **Wstecz** na samym ekranie położenia, aby go opuścić.

| Licznik | Co stanie się w tej komórce |
| --- | --- |
| Umieść | Nowy blok trafi do świata. Obejmuje także zastąpienia. |
| Usuń | Stary blok zostaje usunięty, a komórka pozostaje pusta. |
| Zastąp | Stary blok zostaje wymieniony na nowy. Jest już w **Umieść**; nie dodawaj go ponownie. |

Przytrzymaj środkowy przycisk myszy, by się rozglądać, i używaj zwykłych klawiszy ruchu oraz skoku. Przesuwanie gracza nie przesuwa schematu. Jeśli poruszałeś się w ten sposób, **Wstecz** zamyka podgląd zamiast ponownie otwierać laptopa. Opuszczenie obszaru podglądu o promieniu 500 bloków również go zamyka. Nie rozszerza to dozwolonego promienia budowy.

## Tryby zastępowania

**Zastąp bloki** zmienia istniejące bloki tylko w miejscach, w których schemat coś umieszcza. **Zastąp całkowicie** może też opróżnić komórki zapisane wprost jako powietrze. Komórka pominięta w strukturze `.nbt` nie jest jawnym powietrzem. Ukryty materiał także nie zamienia się w powietrze. Ignorowane bloki również nie stają się powietrzem.

Obie opcje zastępowania mogą niszczyć bloki. Przeczytaj oddzielne podsumowanie przed potwierdzeniem całkowitego zastąpienia. Bloki z zapisanymi danymi i chronione pozycje są nadal sprawdzane. Obie opcje zastępowania zezwalają na usunięcie zwykłej pustej pojedynczej skrzyni lub beczki dopiero po sprawdzeniu przez serwer, że nie ma w niej przedmiotów, tabeli łupów, nazwy własnej, blokady ani innych zapisanych danych. Niezajęte łóżka z podstawowej gry mogą zostać usunięte, gdy obie połówki są objęte potwierdzonym planem i dozwolone przez serwer. Zwykłe stoły do zaklęć, nieskonfigurowane magiczne latarnie, dzwony i czujniki światła dziennego także się kwalifikują, jeśli nie mają chronionych danych i nie są używane. Podwójne skrzynie i inne niezatwierdzone byty blokowe pozostają chronione. Kontrola jest powtarzana przed usunięciem; chronione pozycje pozostają chronione.

[Zamawianie budowli](realty.md) · [Spis poradnika](index.md)
