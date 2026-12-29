---
navigation:
  parent: "category-realty.md"
  title: "Błędy budowy"
  icon: "minecraft:barrier"
  position: 40
---

# Błędy budowy

<ItemImage id="minecraft:barrier" scale="2" />

**Brak pliku lub nie można go odczytać:** otwórz folder schematów aktualnej instancji, rozpakuj plik, sprawdź jego format i odśwież. Zbyt duży plik lub schemat może zostać odrzucony przy odczycie.

**Zablokowany teren:** przesuń podgląd na wygenerowany, załadowany obszar w dozwolonym promieniu i w granicach świata. Odsuń się, jeśli podgląd przecina twojego gracza. Mod sprawdza zajęte pozycje, chronione bloki i pojemniki przed budową.

**Materiały lub środki:** niezbadane materiały sklepu są oznaczane jako brakujące, ale nie uniemożliwiają zlecenia. Zbadaj je, aby kontynuować umieszczanie. W przypadku dozwolonych bloków bez ceny dostarcz pasujący przedmiot lub ukryj materiał. Jeśli kosztorys się zmienił, otwórz lub odśwież go i sprawdź nową sumę przed potwierdzeniem. Inne aktywne zlecenie może także blokować nowe.

**Limity rozmiaru:** domyślnie 5 000 000 zmian bloków, 10 000 000 sprawdzonych komórek terenu i 5 000 000 importowanych komórek z powietrzem. Ustawienia serwera mogą je podnieść do 250 000 000 / 500 000 000 / 50 000 000. Plik skompresowany i zdekodowany NBT domyślnie wynoszą 16 / 256 MiB i można je podnieść do 1 024 / 16 384 MiB. Rzeczywiste limity zależą od pamięci JVM. Zasięg położenia od punktu zakupu nadal wynosi maksymalnie 500 bloków.

**Oczekiwanie budowy:** sprawdź w **Moich budowach** ręczne wstrzymanie, obecność gracza i załadowane chunki. Kliknij **Oczekiwanie na materiały** lub otwórz **Brakujące materiały** z aktywnego zlecenia. Użyj **Pobierz z ekwipunku** ze zwykłymi pasującymi przedmiotami, aby uzupełnić ilość zarezerwowaną / wymaganą, lub jawnie kontynuuj bez brakującej ilości. Samo noszenie przedmiotów nie uzupełnia zapasu, a mod nie kupuje ich automatycznie.

**Blokada lub oczekiwanie na zapas:** niespodziewany blok wstrzymuje aktywne zlecenie bez zwrotu lub zużycia materiału za to umieszczenie. Przywróć zatwierdzony teren, aby wznowić, lub jawnie anuluj. Właściciel zlecenia otrzymuje prywatną wiadomość na czacie w grze, nie ogłoszenie. Udane zakończenie nadal pokazuje nazwę i koszt budowli wraz z dźwiękiem, bez komunikatu na czacie o zakończeniu.

**Wymagane odzyskanie:** jeśli nie da się zweryfikować przywróconego wpisu materiału lub umieszczenia, zlecenie utrzymuje miejsce w jedynym aktywnym slocie budowy świata. Nie kontynuuje umieszczania ani nie wydaje automatycznego zwrotu. To nie jest ręczne wstrzymanie: nie składaj drugiego zlecenia ani nie usuwaj pierwszego. Zachowaj kopię świata dla administratora.

**Wyłączono na serwerze:** niedostępny przycisk Nieruchomości odzwierciedla ustawienie serwera, nie problem z saldem. Operator może sprawdzić `/crypto_economy settings realty`; dodaj `on` lub `off`, aby je zmienić. Wyłączenie dostępu nie anuluje przyjętych zleceń. Przy zgodnych JAR klienta i serwera włączenie Nieruchomości pozwala na lokalny import schematu przez ograniczoną kanoniczną geometrię; uprawnienia i limity serwera nadal obowiązują.

## Odczytaj komunikat o wstrzymaniu

Prywatna wiadomość na czacie wskazuje faktyczną przyczynę precyzyjniej niż ogólny stan „blok przeszkadza”. Żywa przeszkoda obejmuje nazwę/typ, rzeczywiste współrzędne i współrzędne docelowego bloku; odsuń byt. Komunikat o braku podpory wskazuje element mocowany i wymaganą pozycję podpory. Jeśli podpora jest innym planowanym umieszczeniem, budowa najpierw porządkuje nieopłacone zależności bez zmiany już opłaconego początku planu. Jeśli podpora zniknęła po jej ukończeniu, przywróć ją, jeśli pozwala na to plan, zamiast niszczyć niepowiązane bloki. Podpora cykliczna lub niezbadana pozostaje wstrzymana bez nowych opłat. Płynąca woda/lawa nie wymaga czyszczenia; faktyczne źródła, chroniona zawartość i zmienione zatwierdzone komórki pozostają chronione. Utwórz kopię świata przed wymianą wersji moda: aktywne zlecenie może zapisać nowy punkt kontrolny kolejności zależności, którego starsza wersja nie rozumie. Komunikat ma ograniczoną częstotliwość; wstrzymane zlecenie zachowuje punkt kontrolny i zarezerwowane środki. Nigdy nie usuwaj bloków na siłę ani nie kasuj punktu kontrolnego, aby ominąć weryfikację.

Jeśli umieszczenie źródła wody w starszym zleceniu jest zablokowane przez magmę lub piasek dusz obok lepkiego tłoka, mechanizm mógł przesunąć własny blok do przyszłej kolumny wody. Nie usuwaj bloku na ślepo: może być opłaconą częścią windy. Nowe zlecenia odraczają własne nowo zainstalowane tłoki; nie zmieniają wstecz przyjętego starszego zamówienia. Dziennik umieszczenia tłoków, którego nie można zweryfikować, wstrzymuje nowe zlecenie zamiast zgadywać własność bloku.

[Zamawianie budowli](realty.md) · [Spis poradnika](index.md)
