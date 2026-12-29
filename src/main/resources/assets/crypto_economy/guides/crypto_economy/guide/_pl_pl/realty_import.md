---
navigation:
  parent: "category-realty.md"
  title: "Import schematu"
  icon: "minecraft:paper"
  position: 10
---

# Import schematu

<ItemImage id="minecraft:paper" scale="2" />

Otwórz **Nieruchomości** na laptopie w grze jednoosobowej, LAN lub na serwerze dedykowanym z tą samą wersją moda. Wybierz **Folder**, aby otworzyć `schematics/crypto_economy` na kliencie. W światach współdzielonych wysyłana jest tylko ograniczona kanoniczna geometria bloków; serwer sprawdza dostęp, teren i cenę. Zdalne przesyłanie ma limit 32 MiB po kompresji i 256 MiB po dekodowaniu, maksymalnie 16 777 216 komórek w ramach dostępnej pamięci (lub niższe limity serwera/pamięci JVM).

Skopiuj rozpakowany plik do tego folderu i wybierz **Odśwież**. Obsługiwane pliki: `.litematic`, `.schem` (Sponge), `.schematic` (starszy Java MCEdit Alpha) i `.nbt` (struktura Java). Plik ZIP nie zostanie zaimportowany.

Katalog pokazuje wykryty format, wymiary i podgląd. Pliki z tą samą nazwą mogą zawierać różne bloki.

Importowana jest tylko siatka bloków. Byty, zaplanowane ticki i dane bytów blokowych (NBT) nie są kopiowane. Na przykład beczka zapisana w schemacie z przedmiotami zostanie zbudowana pusta. Oryginalny plik pozostaje bez zmian. Niektóre doniczki ze starszych plików `.schematic` mogą pozostać puste, jeśli roślina nie zostanie rozpoznana. Nowoczesny stan bloku `potted_*` zachowuje roślinę. Ograniczone stany, takie jak głowice tłoków, ruchome tłoki, skała macierzysta, bariery i bloki poleceń, są pomijane i nie stają się komórkami do czyszczenia. Kolumny bąbelków są importowane jako woda, a istniejące kolumny odpowiadają zwykłym źródłom wody. Nowe plany pomijają płynące i spadające ciecze bez zmiany tych komórek w prace rozbiórkowe; konstrukcje poprzedzają źródła cieczy, a rośliny wodne są umieszczane po źródłach. Przewód redstone zaczyna z mocą 0. Minecraft przelicza bieżący stan redstone bez zmiany orientacji, opóźnienia lub trybu.

Import odrzuca oryginalne przesunięcie położenia. Dolny środek schematu pojawia się początkowo jeden blok nad laptopem; można go przesunąć lub obrócić przed budowaniem. W schematach wieloregionowych regiony zachowują swoje względne położenia.

## Ciecze, tory i podpory

Obsługiwane są surowe NBT i Litematic/NBT skompresowane GZIP. Ta wersja (1.21.1) ogranicza DataVersion Litematic do 3955. Inne formaty zachowują własne granice obsługi; schematy z nowszych wersji Minecrafta nie stają się automatycznie zgodne.

Płynąca i spadająca woda/lawa są wykluczone z nowych planów, list materiałów i czyszczenia. Najpierw sucha konstrukcja, potem źródła i rośliny wodne; kolumny bąbelków liczą się jako woda. Elementy mocowane i tory uwzględniają podporę i zamierzoną orientację; rzeczywiście niepodparte elementy w nowych zleceniach są pomijane bez zużycia materiału i opłat. Zobacz [Błędy budowy](realty_errors.md).

Zwykły ogień i ogień dusz można importować i umieszczać po ich podporach i cieczach. Najpierw zbadaj krzesiwo: każdy płomień kosztuje dokładnie 0,01 USDT materiałów, oprócz robocizny. Lista materiałów pokazuje ikonę krzesiwa; samo narzędzie nie jest zużywane. Istniejące nieprawidłowe podpory powodują bezpieczne wstrzymanie. Ogień z podstawowej gry może się rozprzestrzeniać lub gasnąć zgodnie z regułami świata; zapłon podczas budowy nie tworzy automatycznie portalu do Netheru. Wcześniej potwierdzone zlecenia zachowują pierwotną listę bloków.

Nieznane identyfikatory bloków brakujących modów w obsługiwanym schemacie są chronionymi komórkami: są wymienione, lecz nigdy nie są umieszczane, opłacane ani używane jako cele czyszczenia, nawet w trybie Całkowitym. Nie rozszerza to obsługiwanej DataVersion. Schematy bez możliwych do umieszczenia bloków są odrzucane, a nieznane starsze numeryczne identyfikatory MCEdit nigdy nie są zgadywane. W przypadku pochodni ściennych i podobnych elementów planowane podpory są automatycznie umieszczane najpierw; gdy nie ma ani nie zaplanowano prawidłowej podpory, niemożliwy element jest pomijany bez opłaty ani upuszczania przedmiotu, a reszta zlecenia trwa.

Dla nowych zleceń Nieruchomości zapisują w dzienniku faktycznie zainstalowane tłoki i odraczają ich ruch do ukończenia lub anulowania budowy. Pozwala to umieścić źródła wody przed wypchnięciem przez nowy tłok magmy lub piasku dusz do kolumny. Istniejące i niepowiązane tłoki nie są wyłączane, a odroczone mechanizmy są ponownie sprawdzane zwykłymi aktualizacjami zasilania Minecrafta, gdy załadowane są sąsiednie chunki. Przyjęte starsze zlecenia zachowują pierwotny plan i działanie.

[Zamawianie budowli](realty.md) · [Spis poradnika](index.md)
