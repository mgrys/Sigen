# Changelog

Format wg [Keep a Changelog](https://keepachangelog.com/pl/1.1.0/), wersje wg [SemVer](https://semver.org/lang/pl/).

## [1.38.0] - 2026-12-18

### Dodano
- **Dostęp z telefonu spoza domu bez VPN / tunelu – przez chmurę MQTT.** Program łączy się z brokerem MQTT w chmurze
  (np. EMQX Serverless – darmowy plan; HiveMQ Cloud Serverless kończy działanie 31.12.2026) i przekazuje przez niego
  zapytania strony – na telefonie działa cała strona, a komputer nie musi być widoczny z internetu (połączenie tylko
  wychodzące, TLS 8883). Ustawienia: `config.ini`, sekcja `[chmura]` (host, port, użytkownik, hasło, temat).
- Aplikacja Android: **Zmień adres → Chmura…** (te same dane i temat). Najpierw próbuje komputer w sieci domowej,
  gdy nie odpowiada – łączy się przez chmurę (znaczek „przez chmurę”). Widżet też działa poza domem.
- Przez chmurę domyślnie tylko podgląd; zmiany po `[chmura] sterowanie = tak` i wyłącznie po PIN-ie
  (zapytania z chmury są traktowane jak z innego urządzenia). Stan połączenia: `/api/cloud`.

## [1.37.8] - 2026-12-17

### Poprawiono
- **Przepływy energii odwrotnie w trybie „PV do magazynu, dom z sieci”.** Schemat „Teraz”, Sankey i pochodzenie energii
  w magazynie liczyły PV najpierw do domu, więc wychodziło „PV → dom, sieć → magazyn”. Magazyn jest po stronie DC
  falownika – PV ładuje go bezpośrednio, a do domu idzie reszta; sieć ładuje magazyn tylko przy ładowaniu większym niż PV.
- **Tryb ręczny nie dawał się zmienić** (błąd „moc kW 0.5–8”): ukryte pole mocy z poprzedniego trybu było większe niż
  domyślna moc falownika przed odczytem mocy znamionowej. Moc jest sprawdzana tylko w trybach, które jej używają,
  i obcinana do mocy falownika.

### Dodano
- Tryb ręczny: czas 6 h, własny czas w godzinach (np. 1,5 h).

## [1.37.7] - 2026-12-17

### Poprawiono
- **Zużycie własne – kreski zamiast średniej po instalacji.** „Średnio na dobę” i „Szacunek na cały miesiąc” pokazywały
  się dopiero po 12 h danych z zakończonych dni. Teraz, dopóki z zakończonych dni jest mniej niż doba danych, wartości
  są liczone wstępnie z dzisiejszych godzin (od 1 h pracy programu) i oznaczone jako „wstępnie”.

## [1.37.6] - 2026-12-17

### Poprawiono
- **Zużycie własne – zawyżona strata baterii, gdy komputer nie działa całą dobę.** Liczniki ładowania z falownika
  liczą od północy, a zmiana stanu naładowania (SOC) była brana od pierwszego odczytu programu. Przy ładowaniu
  magazynu w nocy (np. G12/G12e) i komputerze włączanym rano całe nocne ładowanie liczyło się jako strata (np. 29 kWh
  w pół miesiąca). Teraz strata baterii jest liczona tylko z godzin, gdy program działał (przyrost liczników i SOC
  z tych samych chwil); dni przeliczają się same. Kafel „Średnio na dobę” przy zbyt małej liczbie godzin pokazuje,
  ile godzin danych jest, a tabela dni – godziny pracy programu w dniach niepełnych.
- **Pstryk – historia nie dociągała się po instalacji od zera.** Uzupełnianie historii było „wszystko albo nic”: gdy
  API po pierwszej paczce odpowiedziało błędem lub limitem zapytań, starsze dni już były w bazie i reszta (np. cały
  bieżący miesiąc do dnia instalacji) nigdy się nie pobierała – faktura i koszty miesiąca liczyły się od dnia instalacji.
  Teraz program pobiera brakujące dni z ostatnich 35 (przy starcie, po błędzie przy kolejnej synchronizacji i raz na dobę).

## [1.37.5] - 2026-12-16

### Poprawiono
- **Pasek „nowa wersja” w aplikacji na Androida** prowadził do instalatora Windows (telefon pobierał plik .exe, którego
  nie da się zainstalować). Teraz w aplikacji Android pasek porównuje wersję aplikacji telefonu z najnowszym wydaniem
  i daje link do pliku APK; o programie na komputerze tylko informuje (aktualizacja na komputerze). W przeglądarce
  na telefonie – bez linku do instalatora Windows.

## [1.37.4] - 2026-12-16

### Poprawiono
- **Aktualizacja: „Błąd podczas usuwania pliku … kod 5 (Odmowa dostępu)”** – instalator czekał za krótko albo zatrzymywał
  aplikację działającą jako usługa Windows przez stronę (usługa uruchamiała ją ponownie po 10 s i plik znów był zajęty).
  Teraz: usługa jest zatrzymywana przez menedżera usług (z prośbą o zgodę administratora) i instalator czeka, aż faktycznie
  się zatrzyma; aplikacja bez usługi – zamknięcie przez stronę, potem wymuszone; instalator sprawdza, czy proces się
  zakończył (do 20 s). Gdy się nie da, zamiast kodu 5 pokazuje, co zrobić (zatrzymać usługę / zamknąć aplikację).
- Polskie znaki w instalatorze (plik skryptu zapisany jako UTF-8 z BOM).

## [1.37.3] - 2026-12-16

### Poprawiono
- **Zużycie własne – „Średnio na dobę” zawyżone kilkakrotnie** (np. 25 kWh): godziny pracy falownika liczone były z liczby
  próbek × 5 s, więc przy dłuższym odstępie odczytu (Ustawienia → falownik, „odczyt co … s”) albo wolniejszym Modbusie
  wychodziło ich za mało. Teraz z rzeczywistych odstępów między próbkami; dni przeliczają się same.

## [1.37.2] - 2026-12-16

### Poprawiono
- **Zużycie własne falownika i magazynu – zawyżone straty baterii** (np. 99 kWh w pół miesiąca): gdy program nie znał
  pojemności magazynu (krótko po uruchomieniu, przed odczytem rejestrów, albo falownik jej nie podaje), zmiana zapasu
  energii w magazynie liczyła się jako 0 i całe ładowanie wychodziło jako strata. Takie dni zapisywały się w pamięci
  podręcznej i zostawały błędne. Teraz: pojemność z Ustawień, z falownika albo ostatnia znana (zapamiętywana); bez niej
  strata baterii nie jest liczona (kafel podpowiada, jak ją wpisać), a dni policzone wcześniej bez pojemności liczą się
  od nowa.
- **Średnio na dobę** liczone z godzin pracy falownika (dni, w których program lub falownik działał tylko część doby,
  nie zawyżają ani nie zaniżają średniej); „pełne dni” = co najmniej 23 h danych.

## [1.37.1] - 2026-12-11

### Poprawiono
- **Stawka jakościowa od 1 lutego 2026 r. = 0,0332 zł/kWh netto** (zbiór taryf URE miał jeszcze 0,0331 ze stycznia) –
  dla wszystkich operatorów.
- **Podgląd taryfy w Ustawieniach jak w cenniku dystrybutora:** opłata sieciowa zmienna każdej strefy netto (np. PGE G12e:
  szczyt 0,3851, pozaszczyt 0,0349 zł/kWh), obok suma z opłatami i VAT; osobno opłaty zmienne netto (jakościowa,
  kogeneracyjna, OZE) i stałe netto (sieciowa, mocowa wg zużycia rocznego). Wcześniej pokazywana była tylko suma
  z opłatami i VAT, przez co stawki wyglądały na inne niż w cenniku.

## [1.37.0] - 2026-12-10

### Dodano
- **Taryfy dystrybucyjne pozostałych operatorów** (dotąd liczone stawkami TAURON G13):
  - **Energa-Operator:** G11, G12 (noc 13–15 i 22–6), G12w (plus soboty, niedziele i święta), G12r „Ekonomiczna Dolina”
    (pozaszczyt 13–16 i 22–7), G12as,
  - **Enea Operator:** G11, G12 (13–15 i 22–6 – typowo; dokładne godziny ustala operator), G12w (pn–pt 21–6 plus weekendy
    i święta), G12as, G12sezON (zalecany pobór IV–IX 4–6 i 9–17, X–III 22–6 i 11–13), G13active (trzy strefy, godziny
    zmieniane co miesiąc),
  - **Stoen Operator (Warszawa):** G11, G12, G12w (pn–pt 22–6 plus weekendy i święta), G12as, G12eko (od 1.10.2026).
  Stawki 2026 z taryf operatorów, wbudowane w program. Lista grup w Ustawieniach → Ceny energii zależy od operatora.

## [1.36.1] - 2026-12-10

### Poprawiono
- **Wybór taryfy w Ustawieniach nie działał:** po wybraniu operatora PGE i np. G12e pole „Taryfa” było puste albo
  zapisywało się jako „G12e – elastyczna (prosumenci)”, a program liczył dalej TAURON G13. Lista grup zapisuje teraz
  sam kod grupy (G12e), a program rozpoznaje też taryfę zapisaną przez 1.36.0 w pełnej nazwie – wystarczy aktualizacja,
  bez ponownego wybierania. Przy TAURON na liście była widoczna tylko G11 – teraz wszystkie grupy operatora.

## [1.36.0] - 2026-12-09

### Dodano
- **Wszystkie taryfy dystrybucyjne grup G dla TAURON i PGE** (Ustawienia → Ceny energii → Operator / Taryfa):
  - TAURON: G11, G12, G12w, G12as, G13, G13s (stawki ze zbioru taryf URE, jak dotąd),
  - PGE (dotąd „brak danych – stawki TAURON”): G11, G12 (tańsze okno w dzień zimą 13–15, latem 15–17), G12w, G12n
    (noc 1–5, niedziele i święta cała doba), G12as i **G12e – taryfa elastyczna dla prosumentów**: strefa pozaszczytowa
    w dni robocze 22–6 oraz I, II, XI, XII 13–15; III, X 11–15; IV, IX 10–17; V–VIII 9–17, w soboty, niedziele i święta
    cała doba (godziny ze strony PGE Dystrybucja dla oddziałów Białystok, Lublin, Łódź, Rzeszów, Skarżysko-Kamienna,
    Warszawa, Zamość). Stawki PGE 2026 (tekst jednolity od 1.02.2026) wbudowane w program.
  Lista taryf zmienia się z operatorem; podgląd pokazuje strefy na 24 h dla dnia roboczego, soboty i niedzieli
  w bieżącym miesiącu, dystrybucję każdej strefy z opłatami i VAT oraz opłatę sieciową stałą.
- G12as: wybór stawki nocnej – w ramach zużycia nocnego z tego samego okresu roku poprzedniego albo ponad nie
  (`[ceny] g12as_noc = within | above`).

### Poprawiono
- G13s (TAURON): stawki zależne od pory roku i rodzaju dnia liczone poprawnie (wcześniej strefy tej taryfy nie miały stawek).
- Strefy liczone regułami taryfy: soboty w G12n są zwykłym dniem, a dni wolne w G12 / G12as nie zmieniają strefy.

Strefy i stawki wpływają na ceny zakupu z PSE, cenę z Tarczą (plan ładuje w najtańszej strefie) i porównanie ze
sprzedawcą taryfowym. Dla PGE ceny sprzedawcy do porównania trzeba wpisać w `[porownanie]` (klucze stref w config.example.ini).

## [1.35.0] - 2026-12-08

### Dodano
- **Pasek na dole strony, gdy jest nowsza wersja:** aplikacja co 6 h sprawdza najnowsze wydanie na GitHubie
  (github.com/mgrys/Sigen/releases) i pokazuje „Dostępna nowa wersja X – masz Y” z linkiem do instalatora (Windows),
  do strony wydania („Co nowego”) albo podpowiedzią dla dodatku Home Assistant. „Ukryj” chowa pasek dla tej wersji.
  Wyłączenie: Ustawienia → Strona → „Sprawdzaj nowe wersje” (`[serwer] sprawdzaj_aktualizacje`). Wysyłane jest tylko
  zwykłe zapytanie o najnowsze wydanie (bez danych instalacji). API: `GET /api/update`.

### Poprawiono
- **Aktualizacja przy działającej aplikacji:** instalator zgłaszał „Wystąpił błąd podczas próby zamiany istniejącego pliku
  … SigenPVMonitor.exe – Odmowa dostępu (DeleteFile, kod 5)”, gdy aplikacja pracowała w tle (autostart, bez usługi).
  Teraz instalator przed podmianą plików sam ją zamyka: najpierw zwykłym zamknięciem przez stronę (jak „Zamknij
  aplikację”), a gdy to nie zadziała – wymuszonym zakończeniem procesu. Po instalacji aplikacja uruchamia się jak zwykle.
- **„Zamknij aplikację” (Ustawienia) oddaje sterowanie falownikowi** (Remote EMS = wyłączone) przed zamknięciem,
  jeśli aplikacja nim sterowała – falownik wraca do trybu z aplikacji mySigen.

## [1.34.0] - 2026-12-07

### Zmieniono
- **Sterowanie falownikiem oszczędza pamięć falownika (EEPROM / Flash).** Dokumentacja Sigenergy nie podaje, czy rejestry
  Remote EMS (40029, 40031, 40032, 40034) trafiają do pamięci nieulotnej o ograniczonej liczbie zapisów, więc:
  - rejestr jest zapisywany tylko, gdy jego odczytana wartość różni się od polecenia – zmiana trybu nie przepisuje
    niezmienionych limitów mocy,
  - koniec przepisywania polecenia co 10 min – zostaje odczyt kontrolny co minutę; ponowny zapis tylko przy rozbieżności
    (np. tryb ustawiony w mySigen) i najwyżej co 10 min, z wpisem w dzienniku,
  - licznik zapisów rejestrów na dobę w karcie Strategia („zapisy rejestrów dziś: N”, `writes` w `/api/inverter/ctl`).
  W praktyce kilka–kilkanaście zapisów na dobę (zmiany planu) zamiast ok. 150–600.

## [1.33.0] - 2026-12-03

### Dodano
- **Awaryjne przyciski, gdy sterowanie falownikiem utknęło** (np. nieznany błąd planu, falownik nie wraca do planu):
  - karta Strategia → Sterowanie falownikiem: **Reset sterowania** (koniec trybu ręcznego i pauzy, wyczyszczony stan
    automatu, nowe połączenie z falownikiem – strategia przejmuje sterowanie w ok. 30 s, bez restartu aplikacji),
    **Tryb bezpieczny** (dodatkowo sterowanie wg strategii wyłączone – falownik pracuje w trybie z aplikacji mySigen)
    i **Uruchom aplikację ponownie**;
  - Ustawienia: **Uruchom ponownie** (bez zapisu formularza) i **Tryb bezpieczny** (sterowanie wyłączone + ponowne
    uruchomienie). Z innych urządzeń w sieci – po PIN-ie. API: `POST /api/inverter/ctl {"reset": "normal" | "safe"}`.
- **Samonaprawa sterowania:** trzy błędy planu z rzędu (ok. 1,5 min) czyszczą stan automatu same (wpis w dzienniku) –
  wcześniej taki błąd trwał do ponownego uruchomienia aplikacji.

## [1.32.2] - 2026-12-03

### Poprawiono
- **Sterowanie falownikiem po trybie ręcznym:** po zakończeniu sterowania ręcznego strategia przestawała wydawać polecenia
  („błąd planu: TypeError: '<' not supported between instances of 'str' and 'float'”) i oddawała sterowanie falownikowi
  aż do ponownego uruchomienia aplikacji.
- **Standby zamiast ładowania / sprzedaży po przeliczeniu planu:** gdy w danej godzinie osiągnięto cel SOC, a plan
  przeliczył się (np. nowe ceny) na wyższy cel ładowania lub niższy cel sprzedaży, falownik zostawał w standby do końca
  godziny („osiągnięty SOC z planu 64 %” przy 47 %). Teraz wraca do ładowania / sprzedaży; w opisie także bieżący SOC.

## [1.32.1] - 2026-12-03

### Poprawiono
- **Android: widżet pokazywał „Nie można wczytać widżetu”** – w układzie widżetu był widok, którego Android nie
  dopuszcza w widżetach (pole dotyku odświeżania). Teraz widżet się wyświetla.

## [1.32.0] - 2026-12-03

### Dodano
- **Android: widżet na ekran główny „Sigen – przepływy energii”** – bieżący stan jak schemat „Teraz”: PV u góry,
  magazyn na dole (moc, SOC jako pierścień wokół ikony, ładuje / oddaje), sieć z lewej (z sieci / do sieci), dom z prawej;
  linie w kolorach serii, grubość wg mocy, strzałki kierunku przepływu. Dane z `/api/live` z adresu podanego w aplikacji.
  Odświeżanie co ok. 1 min, tylko gdy telefon jest wybudzony (bez zużycia baterii przy wyłączonym ekranie), ↻ w prawym
  górnym rogu – od razu, dotknięcie widżetu otwiera aplikację. Bez połączenia: ostatnie dane z napisem „brak połączenia”.
  Rozmiar zmienny (domyślnie 4×2), jasny / ciemny wg motywu telefonu. Dodanie: przytrzymaj ekran główny → Widżety → Sigen PV.

## [1.31.2] - 2026-11-24

### Zmieniono
- **Tarcza Pstryk od 1.01.2027:** limit 0,50 zł/kWh netto (0,615 zł z VAT) dotyczy samej energii, a opłata za obsługę
  (0,08 zł/kWh netto) jest doliczana ponad limit (regulamin „Tarcza Pstryk 2027” i komunikat Pstryka). Do końca 2026
  bez zmian – limit obejmuje też opłatę za obsługę. Od 2027: cena zakupu przy Tarczy w strategii = limit + opłata za
  obsługę + dystrybucja + akcyza, średnia do Tarczy i zniżka na szacunku faktury liczone bez opłaty za obsługę.
  Pole „limit Tarczy” w Strategii zmienia limit bieżącego roku (`[strategia] tarcza_2027_limit_zl_kwh`, domyślnie 0,615).

## [1.31.1] - 2026-11-21

### Poprawiono
- **Błąd `CERTIFICATE_VERIFY_FAILED` (self-signed certificate in certificate chain)** – ceny, Pstryk i prognoza nie działały,
  gdy połączenia HTTPS przechwytuje antywirus (skanowanie HTTPS: ESET, Avast, Kaspersky, Bitdefender…), firmowa zapora albo
  filtr w routerze. Aplikacja korzysta teraz z certyfikatów zaufanych przez system (pakiet `truststore`: magazyn Windows,
  pęk kluczy macOS, certyfikaty Linuksa) – certyfikat antywirusa dopisany do Windows działa bez wyłączania skanowania.
  Dla dodatku Home Assistant / Linuksa: Ustawienia → Sieć → plik certyfikatów (PEM) programu lub proxy (`[siec]
  plik_certyfikatow`). Sprawdzanie certyfikatów nie jest wyłączane. Komunikat błędu po polsku z podpowiedzią.
- **Pstryk: klucz działa od razu po „Zapisz”** (wcześniej dopiero po ponownym uruchomieniu – wyglądało na brak reakcji).
  Pod polem klucza stan połączenia (ostatnia synchronizacja albo błąd Pstryka) i przycisk **„Sprawdź klucz”** – od razu
  zapytanie do API Pstryka (`POST /api/pstryk/test`, `GET /api/pstryk/status`). Nowy klucz – historia pobierana od nowa.
- Ustawienia: opisy pól Pradcast i Pstryk w jednym bloku tekstu (wcześniej rozbijane na kolumny).
- Formularz uwag do autora („Wyślij e-mailem”) – nowy adres autora.

## [1.31.0] - 2026-11-20

### Dodano
- **Porównanie z poprzednim okresem** w Aktualnych pomiarach: strzałka ↑↓ przy wartości kafla (zielona – lepiej, czerwona –
  gorzej). Dzień – wczoraj (dziś do tej samej godziny) i ten sam dzień tydzień temu; tydzień / miesiąc / rok – poprzedni
  okres do tego samego dnia. Szczegóły w dymku kafla; `/api/period` zwraca `cmp`.
- **Oszczędność strategii zrealizowana** (karta Strategia: dziś / miesiąc / rok): rzeczywisty koszt każdej godziny vs
  symulacja samej autokonsumpcji z tym samym PV i zużyciem domu (ceny jak w strategii, Tarcza wg strefy, zużycie baterii,
  różnica energii w magazynie na koniec doby). `/api/strategy/realized`, zamknięte dni w `realized_daily.json`.
- Zwijanie każdej karty (▾ przy tytule, stan zapamiętany w przeglądarce).
- Telefon: wąski pasek SOC / PV / dom / sieć przyklejony u góry, gdy schemat „Teraz” jest poza ekranem.
- Linia „teraz” na słupkach dnia w Aktualnych pomiarach.

### Zmieniono
- Kolejność kart zakładki PV: Teraz → Aktualne pomiary → Strategia → Ceny → Prognoza → Połacie → Pstryk → Sprawność →
  Ustawienia.
- Liczby z przecinkiem dziesiętnym (kafle, dymki, osie); kafle: kWh 2 miejsca w dniu / 1 w okresach, zł 2, % i °C 1, W 0.
- Jeden styl tabel (nagłówek na tle, podświetlenie wiersza, w przewijanych tabelach przyklejona pierwsza kolumna) i nagłówków
  kart (tytuł · ustawienia · status · przełącznik okresu); objaśnienia „Jak to działa / jak liczone” w dymku ⓘ przy tytule.
- Wspólny kod strony i kart Home Assistant: `web/static/ha/sigen-common.js` (kolory serii, liczby, kafle, schemat, pasek SOC,
  przepływ energii, porównania) – strona wczytuje go w `<head>`, `/ha/sigen-cards.js` podawany razem z nim.
- Karty Home Assistant jak strona: „Sigen – teraz” – „Obecny tryb”, gałęzie przepływu z kropkami, pasek SOC wg pochodzenia
  energii; „Aktualne pomiary” – Dzień / Tydzień / Miesiąc / Rok z ‹ data ›, przepływ energii (opcja `sankey: false`),
  strzałki porównania.

## [1.30.0] - 2026-11-19

### Dodano
- **Przepływ energii (diagram Sankeya)** w karcie Aktualne pomiary: Słońce / Magazyn / Sieć → Dom / Magazyn / Sieć /
  Straty, bloki z kWh i % w środku, płynące kropki. Podział: PV najpierw do domu, potem do magazynu, reszta do sieci;
  dom z magazynu, potem z sieci; ładowanie ponad PV – z sieci, rozładowanie ponad dom – do sieci.
- **Wybór okresu Dzień / Tydzień / Miesiąc / Rok ze strzałkami ‹ data › i „Teraz”** – Aktualne pomiary (tydzień = dni
  pn–nd, miesiąc = dni, rok = miesiące), Połacie (dzień / tydzień / miesiąc), Sprawność falownika (także „Całość”, zamiast
  listy rozwijanej), Pstryk (dzień). Wspólne `period_range()`; `/api/period`, `/api/pv_strings`, `/api/efficiency`
  przyjmują `okres` i `date`.
- Schemat „Teraz”: gałęzie przepływu (PV → dom / magazyn / sieć, sieć → dom / magazyn, magazyn → dom / sieć), kropki
  z grubością i prędkością zależną od mocy.
- **Pasek SOC z 10 segmentów** – kolor wg pochodzenia energii w magazynie (z PV / z sieci / wcześniej), znaczniki granic
  SOC; `/api/bat_origin` (pule z 7 dni, rozładowanie proporcjonalnie).
- **Kafel „Obecny tryb”** nad schematem: tryb, kto steruje (Zdalny tryb EMS wg strategii / ręcznie / pauza / falownik),
  czas do najbliższej zmiany; czerwony przy niezgodności falownika lub błędzie zapisu.
- Strategia: limit „sprzedaż tylko energii z PV” może być liczony z **puli PV w magazynie** (`limit_pv_podstawa = pula`
  w [strategia]) zamiast bilansu z N dni – ściślej: pula rośnie o ładowanie nadwyżką PV z prognozy, maleje o sprzedaż
  i proporcjonalnie o rozładowanie na dom. Domyślnie bez zmian (bilans z N dni).

### Zmieniono
- Karta „Ceny energii – dziś i jutro” domyślnie zwinięta (stan zapamiętany w przeglądarce).
- Animacja przepływów działa też przy włączonym „ogranicz animacje” w telefonie.

### Poprawiono
- **Część stylów strony nie działała** (niezamknięty blok `@media` w CSS) – m.in. dymki objaśnień były widoczne na stałe,
  kafle strategii z opisami i okno PIN-u bez stylów.

## [1.29.1] - 2026-11-19

### Poprawiono
- **Dodatek Home Assistant nie dawał się zainstalować** (`/bin/ash: apt-get: not found`, exit 127): Supervisor odrzucał
  `build.yaml` (skrócona nazwa obrazu) i budował na swoim obrazie Alpine, nadpisując `BUILD_FROM` z Dockerfile.
  Obraz bazowy (`docker.io/library/python:3.12-slim-bookworm`) jest teraz wpisany na stałe w Dockerfile, `build.yaml`
  usunięty (przestarzały w HA). Dziękuję za zgłoszenie z diagnozą.

## [1.29.0] - 2026-11-13

### Dodano
- **Dodatek Home Assistant** (`sigen_pv_monitor/`, repozytorium dodatków `repository.yaml`): instalacja z HA
  (Ustawienia → Dodatki → Repozytoria → `https://github.com/mgrys/Sigen`), aplikacja w pasku bocznym HA (Ingress),
  opcje: PIN, adres i port falownika, karty panelu. Przy pierwszym starcie współrzędne i strefa czasowa z ustawień HA;
  plik startowy kart w `/config/www/sigen/` i zasób panelu dodawane automatycznie. Opis: `sigen_pv_monitor/DOCS.md`.
- Strona działa pod adresem Ingress HA (przedrostek z nagłówka `X-Ingress-Path`); w dodatku panel HA nie wymaga PIN-u
  (użytkownik zalogowany w HA), telefon i karty – jak dotąd po PIN-ie.

## [1.28.0] - 2026-11-13

### Zmieniono
- Strategia: przy słońcu (średnia PV w godzinie ≥ 0,5 kW) i niepełnym magazynie plan wybiera **samozużycie bez
  rozładowania** zamiast standby – także bez nadwyżki w godzinie; sterowanie przełącza standby na ten tryb, gdy PV ≥ 0,5 kW
  przez 2 min (albo nadwyżka ≥ 0,3 kW), powrót przy PV < 0,3 kW bez nadwyżki przez 10 min. Chwilowe nadwyżki (chmury,
  wyłączony odbiornik) trafiają do magazynu, a nie do sieci.
- Połacie PV: same kafle (bez wykresu mocy) z przełącznikiem **Dziś / Tydzień / Miesiąc**, obok produkcja w miesiącach.
- Sprawność falownika: kafle magazynu (round-trip, czuwanie z ogniw, pobór z sieci) i **jedna tabela** – przedziały mocy
  × sprawność całości / ładowania / rozładowania; opisy na komputerze, na telefonie same procenty.
- Granice SOC: **pasek 0–100 %** z zakresem pracy, rezerwą i bieżącym SOC; na telefonie trzy wartości w jednym rzędzie.
- Telefon: bez stałych opisów i rozwijanych wyjaśnień (mniej przewijania).

## [1.27.0] - 2026-11-13

### Dodano
- **Karty Home Assistant** (`web/static/ha/`): 9 kart panelu HA z danymi zakładki „Instalacja PV” – teraz, strategia
  (z ustawieniami i sterowaniem po PIN-ie), aktualne pomiary, ceny, prognoza PV, połacie, sprawność, licznik Pstryk,
  ustawienia falownika. Motyw HA (jasny / ciemny), układ na telefon. Instrukcja: `docs/HOME_ASSISTANT.md`.
- API: zgoda CORS dla stron HA (port 8123 albo `config.ini` `[ha] origins`), pliki kart `/ha/<plik>.js`,
  `/api/pv_strings?okres=week|month`, `/api/battery_eff` (sprawność magazynu round-trip i czuwanie).

## [1.26.0] - 2026-11-12

### Dodano
- Instalacja PV: karta **„Aktualne pomiary”** z przełącznikiem **Dziś / Tydzień / Miesiąc** – kafle za wybrany okres i wykres
  słupkowy: produkcja PV, zużycie domu, autokonsumpcja i samowystarczalność (godziny dziś, tygodnie miesiąca, miesiące roku);
  podsumowania zamkniętych dni w pamięci podręcznej (`period_daily.json`). Zastępuje nieczynną nawigację po datach.
- Sterowanie falownikiem: gdy plan mówi standby, a PV daje nadwyżkę ponad prognozę (≥ 0,3 kW przez 2 min), falownik
  przechodzi w samozużycie bez rozładowania – nadwyżka do magazynu zamiast do sieci (powrót przy < 0,1 kW przez 10 min).
- Strategia: checkbox **„Limit z PV bez prognozy”** (do limitu arbitrażu tylko PV już wyprodukowane) i kafel
  **„Sprzedaż – bez dużych odbiorników”** z najbliższymi godzinami sprzedaży z magazynu.
- Plan godzinowy domyślnie rozwinięty, od bieżącej godziny do jutra 12:00; przełączniki „Archiwalne” i „Po 12:00 jutro”.
- Pradcast: `/api/pradcast/eval_detail` – zapamiętane prognozy i ceny rzeczywiste do oceny trafności.

### Zmieniono
- Strategia: prognozowana nadwyżka PV w standby zawsze do magazynu (wcześniej tylko, gdy kWh w magazynie była warta
  więcej niż bieżąca sprzedaż).

## [1.25.0] - 2026-11-12

### Dodano
- **macOS**: `start_mac.command` (dwuklik – przy pierwszym uruchomieniu tworzy `.venv` i instaluje biblioteki),
  autostart przez launchd (`packaging/macos/pl.sigen.pvmonitor.plist`), sekcja macOS w README (nietestowane).
- Taryfy: **kopia zbioru taryf URE dołączona do programu** (`tariffs/`) – poprawne strefy i stawki wybranej taryfy także bez
  sieci (wcześniej zawsze Tauron G13, nawet przy G11).
- Porównanie ze sprzedawcą taryfowym: puste ceny = cena sprzedawcy z urzędu ze zbioru taryf dla wybranej taryfy
  (TAURON 2026: G11, G12, G12w, G13).

### Poprawiono
- Operator bez danych w zbiorze taryf (dziś: PGE, Enea, Energa, Stoen) jest wyraźnie oznaczony w Ustawieniach
  („brak danych – stawki Tauron”), a podgląd taryfy ostrzega, że ceny są przybliżone.

## [1.24.0] - 2026-11-10

### Dodano
- Strategia: **Tarcza wg stref taryfy** – cena zakupu z Tarczą w każdej godzinie = limit + dystrybucja zmienna strefy
  wybranej taryfy (Pstryk refakturuje dystrybucję operatora) + akcyza; przy taryfie strefowej (np. G13) plan ładuje z sieci
  w najtańszej strefie (noc, weekend, 13–16), przy G11 bez zmian. Kafel Tarczy pokazuje ceny w strefach.
- Strategia: **łagodne ładowanie z sieci** – gdy jest kilka godzin o podobnej cenie, plan rozkłada ładowanie na dłużej
  mniejszą mocą (ok. 0,2 C); gdy czasu brak (np. sprzedaż za godzinę) – nadal ładuje pełną mocą.
- Strategia: checkbox **„Niezgodny z prawem arbitraż”** – odznaczony (domyślnie) limit sprzedaży energii z PV działa zawsze
  (puste dni = 7); na wykresie planu **żółte słupki** – sprzedaż, którą plan by wykonał, gdyby nie limit („Przekroczony arbitraż o X kWh”).
- Pstryk: **porównanie ze sprzedawcą z ceną taryfową** miesiąc po miesiącu – ten sam pobór i sprzedaż, strefy i dystrybucja
  z wybranej taryfy, ceny energii sprzedawcy wg stref do wpisania (domyślnie TAURON 2026 dla G11 / G13); u sprzedawcy
  taryfowego depozyt pokrywa tylko koszt energii.
- Ustawienia → Ceny energii: podgląd używanej taryfy (strefy, godziny, dystrybucja zmienna brutto).
- Sprawność falownika: tabela **rozładowania magazynu wg mocy rozładowania** – z niej strategia bierze sprawność przy małej mocy.
- Telefon: tabele bez mniej ważnych kolumn (plan godzinowy: godzina, cena sprzedaży, plan, SOC), przypisy pod tabelą.

### Poprawiono
- Sprawność falownika: świt / zmierzch z samym słabym PV (< 0,25 kW) w osobnym wierszu – zawyżał przedział 0–0,25 kW
  (stałe zużycie falownika niewidoczne w pomiarach); poniżej najniższego zmierzonego przedziału plan nie przyjmuje 95 %.
- Autokonsumpcja i samowystarczalność bez arbitrażu (sprzedaż z magazynu i ładowanie z sieci dawały wartości ujemne).
- Strategia: przy Tarczy pułap „ładuj z sieci do” nie blokuje ładowania pod sprzedaż (cena z Tarczą waha się o grosze).

## [1.23.0] - 2026-11-09

### Poprawiono
- Sterowanie falownikiem: **ładowanie z sieci nie obcina już PV** – zamiast trybu 3 („najpierw sieć”) tryb 4 („najpierw
  PV”): magazyn bierze najpierw produkcję PV, brakującą część z sieci (bez słońca działa jak dotąd).
- Strategia: limit „sprzedaż tylko energii z PV” przydzielany **najdroższym godzinom** – gdy limitu brakuje, ograniczana
  jest najtańsza sprzedaż (wcześniej wcześniejsza, tańsza godzina zjadała limit droższej).
- Tarcza Pstryk: średnia ceny liczona razem z opłatą za obsługę (jak na fakturze), a cena zakupu z Tarczą = limit +
  dystrybucja zmienna + akcyza (opłata za obsługę mieści się w limicie; wcześniej była doliczana drugi raz).
- Maks. moc ładowania / sprzedaży („puste = maks.”) = moc znamionowa falownika z rejestru 30540 (było na sztywno).
- Komunikat „błąd planu” z miejscem błędu (plik:linia).

### Dodano
- Strategia: **tryb cen „auto – zysk po kosztach”** – plan sprzedaje i kupuje, gdy po wszystkich kosztach (sprawność,
  zużycie baterii, wartość energii w magazynie) zysk na kWh oddanej z magazynu ≥ „min. zysk”; pułapy jako bezpieczniki,
  rezerwa Tarczy wyceniana rynkiem (80 % ceny z najdroższych 25 % godzin ostatnich 14 dni).
- Strategia: **profil zużycia** – prosty (14 dni), dni tygodnia (roboczy / sobota / niedziela-święto) albo dni tygodnia +
  korekta wg prognozy temperatury (`load_model.py`); kafle „Horyzont planu” i „Profil zużycia”.
- Strategia: **ochrona baterii** – plan unika długiego trzymania magazynu powyżej 90 % i poniżej 15 % (dobija do 100 %
  tuż przed sprzedażą, gdy ceny zakupu są równe).
- Strategia: w godzinie ze słońcem, gdy energia w magazynie jest warta więcej niż sprzedaż, zamiast standby –
  samozużycie bez rozładowania (zaniżona prognoza PV nie wysyła nadwyżki do sieci); bieżąca godzina bez zmian.
- Pstryk: ceny na jutro od 13:30 sprawdzane co 3 min, plan przeliczany od razu po ich pojawieniu się.
- Pstryk: **szacunek faktury** – koszt − zniżka z Tarczy − depozyt prosumencki zarobiony w poprzednim miesiącu (z
  przeniesieniem niewykorzystanej reszty); depozyt można poprawić wartością z aplikacji Pstryka.
- Instalacja PV: **zużycie własne falownika i magazynu w miesiącu** (konwersja, czuwanie, bateria; średnio W, kWh, koszt).
- Prognoza: źródła **ECMWF ENS** (Open-Meteo Ensemble API) – mediana, P10, P90 – do porównania w tabeli trafności.
- Rekuperacja: nastawa nawiewu zimą **wg temperatury zewnętrznej** (krzywa uczona z historii zmian i pracy nagrzewnicy,
  albo ręczna – 2 punkty), krok w mrozie ustawiany (domyślnie co 30 min).
- Rekuperacja: **prędkość zimowa** – przy chłodzie prędkość „W domu” obniżana o 1 % co 30 min do zadanego przepływu;
  sterowanie CO₂ / wilgotnością Vallox zostaje, a częste podbicia albo wilgotność ≥ progu podnoszą prędkość.
- Rekuperacja: **odszranianie wymiennika** – podgląd i zmiana sposobu (obejście z dogrzewaniem nawiewu / zatrzymanie
  wentylatora nawiewu) i temperatury nawiewu przy odszranianiu, statystyka pracy nagrzewnicy podczas odszraniania.
- Rekuperacja: **bilans wzorcowy** – zapis ustawienia nawiew / wywiew jako wzorca i codzienne porównanie obrotów przy
  tej samej prędkości (odchyłka > 5 % przez 3 dni – komunikat, np. zabrudzone filtry), tabela parametrów pracy ustawień.

### Usunięto
- Prognoza Météo-France (największe zawyżanie produkcji w porównaniu trafności).

## [1.22.0] - 2026-11-05

### Zmieniono
- Strategia – **nowy wykres**: oś cen lustrzana (zero na środku, sprzedaż w górę, zakup w dół), linie = potencjalna cena
  w każdej godzinie, słupki od zera do linii ceny tylko przy realnej transakcji: ciemnozielony – sprzedaż PV,
  jaskrawozielony – sprzedaż z magazynu, czerwony – rzeczywisty pobór (godziny przeszłe), ciemnoczerwony – celowy zakup
  w planie (ładowanie z sieci), bladoczerwony – zwykły pobór domu w planie; jasność słupka wg ilości kWh; podpowiedź
  kWh × cena = kwota. Przerywana linia progu sprzedaży z magazynu. Godziny przeszłe liczone po cenie realnie płaconej
  (z Tarczą – stała cena), więc linia zakupu nie skacze na „teraz”.
- Strategia: kafle jednakowej, niższej wysokości (opisy w ⓘ), „Teraz wg planu” – sama nazwa trybu; kafel **„Do sprzedaży
  teraz”** = mniejsze z: limit z PV (produkcja − oddane, N dni) i energia w magazynie ponad minimum (po stratach);
  ustawienia w ramkach („Pułapy i limity”, „Sterowanie falownikiem”, „Ręcznie”), bieżący tryb falownika w osobnej,
  wyróżnionej ramce.
- Przyciski w całej aplikacji wyglądają jak przyciski, pola i listy wyboru jak pola.
- Instalacja PV: większe wartości i opisy na schemacie przepływu; prognoza – zwarte kafle z opisami w ⓘ, wyróżnione
  prognozy na dziś i jutro; ceny energii i temperatury ogniw – objaśnienia (wzór, źródła cen i taryf) w dymku przy tytule.
- Ustawienia falownika: granice SOC jako jeden podłużny kafel z trzema wartościami; grupy „Limity mocy na przyłączu”
  i „Zdalne sterowanie (Remote EMS)” oraz karta „Odczyty falownika” ukryte – do włączenia w Ustawienia → Widoczność kart.
- Rekuperacja: obok sprawności 4 kafle tej samej wielkości (stan wymiennika, przepływ, CO₂, wilgotność); na schemacie
  mniejsza grafika, większe temperatury.
- Prognoza PV z Open-Meteo na 3 dni (było 2) – plan strategii na pojutrze nie liczy PV = 0.

## [1.21.0] - 2026-11-04

### Dodano
- Strategia i sterowanie ręczne: tryb **samozużycie bez rozładowania** (Remote EMS 2 + limit rozładowania 0 kW) – PV
  najpierw do domu, nadwyżka do magazynu, brak z sieci; przy Tarczy zastępuje zwykłe samozużycie (magazyn zostaje
  na sprzedaż) i przy równych kosztach wygrywa ze standby (nadwyżka PV nie ucieka tanio do sieci).
- Sterowanie ręczne: **PV do magazynu (dom z sieci)** – limit ładowania = bieżące PV, opcjonalnie maks. moc, do SOC.
- Strategia: **sprzedaż tylko energii z PV** (arbitraż zgodny z prawem) – do sieci nie więcej niż produkcja PV
  z ostatnich N dni (domyślnie 7) minus energia już oddana; limit rośnie o prognozę PV, sprzedaż ponad limit
  przycinana. config.ini [strategia] sprzedaz_tylko_z_pv_dni (0 = bez limitu), kafel „Limit sprzedaży (z PV)”.

### Poprawiono
- Strategia: **tryb ustalony na całą godzinę** – wybrany na początku godziny obowiązuje do jej końca (plan zmienia
  kolejne godziny); tryb falownika brany z planu, a nie z wysłanego kodu (PV do magazynu przy chwilowo małym PV nie
  przeskakuje już na standby).
- Samozużycie (plan i ręczne) przywraca limity ładowania 40032 i rozładowania 40034 na pełną moc – po „PV do
  magazynu” zostawał np. limit 0,5 kW i nadwyżka PV szła do sieci.
- „Strategia – teraz”: nazwa trybu ręcznego (np. „Samozużycie bez rozładowania”).

## [1.20.0] - 2026-11-03

### Dodano
- Strategia: **Tarcza Pstryk** (tylko z Pstrykiem; limit, tryb auto / zawsze / wyłączona) – w miesiącu, w którym
  Tarcza działa, zakup liczony po stałej cenie (limit + marża + dystrybucja i akcyza); magazyn nie jest rozładowywany
  do domu, tylko trzymany na sprzedaż.
- Strategia: tryb **PV do magazynu, dom z sieci** (Remote EMS 4, limit = bieżąca moc PV) – w godzinach z Tarczą całe PV
  idzie do magazynu pod sprzedaż; poniżej progu mocy standby.
- Strategia: **rezerwa pod sprzedaż** przy Tarczy (domyślnie 60 % pojemności, wyceniana na 80 % pułapu sprzedaży).
- Sprawność: tabela **ładowania magazynu wg mocy ładowania** i wiersz **czuwania** (falownik nic nie przetwarza);
  strategia liczy ładowanie przy małej mocy ze zmierzoną sprawnością, próg PV do magazynu z pomiarów (sprawność ≥ 80 %,
  min. 0,5 kW).
- Sterowanie falownikiem: **wykrywanie niezgodności** – falownik robi co innego niż polecenie (np. tryb z aplikacji
  mySigen ma pierwszeństwo przed Remote EMS); po 5 min czerwone ostrzeżenie w karcie Strategia i wpis w dzienniku.

### Usunięto
- Prognozy UK Met Office i GFS (Open-Meteo) – w praktyce wyraźnie mniej trafne; zostają ECMWF, ICON-EU, Météo-France
  i automatyczny wybór Open-Meteo.

## [1.19.1] - 2026-11-02

### Poprawiono
- Budowanie w GitHub Actions (test pyflakes): nieużywany import w `inverter_ctl.py` – wydanie 1.19.0 nie powstało.

## [1.19.0] - 2026-11-02

### Dodano
- **Sterowanie falownikiem wg strategii osobistej (Remote EMS po Modbus) – po instalacji WYŁĄCZONE.** Karta
  strategii: *wyłączone* (symulacja) / *próbnie* (dziennik bez zapisu) / *włączone* (z potwierdzeniem). Plan →
  Remote EMS: autokonsumpcja 2, standby 1, ładowanie z sieci 3 (moc 40032), sprzedaż z magazynu 6 (moc 40034; przy
  PV ≥ 0,5 kW tryb 5). Moc rozkładana na resztę godziny (≤ limit), koniec ładowania / sprzedaży na SOC z planu,
  potem standby. Odczyt kontrolny po zapisie, ponowienie co 10 min; brak planu / brak świeżego SOC / wyłączenie /
  zamknięcie aplikacji = oddanie sterowania falownikowi. Po starcie aplikacja czeka na pierwszy odczyt (bez
  zbędnego oddawania). Awaryjnie `tools/inverter_release.py`. Pliki stanu w folderze danych (`inverter_ctl.*`).
- **Sterowanie ręczne**: Standby / Samozużycie / Ładowanie z sieci / Rozładowanie ze stałą mocą na 15 min – 2 h,
  własny czas lub do anulowania; licznik czasu, „Anuluj”; priorytet ręczne > pauza > strategia; granice SOC
  i limit przyłącza (domyślnie 22 kW); stan przetrwa restart.
- **Pauza sterowania** (do końca godziny / 1 h / 3 h / do północy / do jutra 6:00) – potem automat sam wraca.
- **Dziennik tylko zmian trybu** (czas, poprzedni → nowy, źródło, SOC, szczegóły) i czas w trybach (24 h / 7 dni).
- Strategia: **maks. moc ładowania z sieci i sprzedaży** (oszczędzanie baterii; plan rozkłada ładowanie na więcej
  tanich godzin), **straty falownika przy małej mocy** ze zmierzonej sprawności (do 1 kW, 30 dni) i opcjonalny
  próg „standby, gdy dom pobiera < … W” – config.ini `[strategia] moc_ladowania_z_sieci_maks_kw`,
  `moc_sprzedazy_maks_kw`, `standby_ponizej_w` (też na stronie). Plan zaczyna od bieżącego trybu falownika
  (mniej przełączeń).
- Strona główna: **„Strategia – teraz”** obok schematu przepływów – bieżący tryb dużą czcionką (kolorem), źródło,
  powód i następna zmiana planu.
- Prognoza – **Trafność prognoz**: wiersz „Średnie odchylenie” (kWh/dzień i % produkcji, zawyżanie / zaniżanie
  w podpowiedzi) z kolorami rankingu, komórki dni podbarwione wg błędu dnia.

### Zmieniono
- Usunięta rozwijana historia zaników sieci ze strony głównej (zostaje „Ostatni zanik sieci”; historia w
  `/api/grid_events`).

### Poprawiono
- Komórki tabel z opisem rozpychały pierwszą kolumnę (tabela trafności, plan strategii).

## [1.18.0] - 2026-10-29

### Dodano
- Strategia osobista (symulacja): tryb **sprzedaż z magazynu** – rozładowanie do sieci w drogich godzinach (Remote EMS
  tryb 5); **pułapy cenowe** na karcie strategii: „sprzedawaj z magazynu od X zł/kWh” (bez pułapu brak sprzedaży z
  magazynu) i „ładuj z sieci do Y zł/kWh” (config.ini `[strategia] sprzedaz_z_magazynu_od`, `ladowanie_z_sieci_do`,
  zmiana bez restartu). Tabela planu z ceną sprzedaży, w kaflach – ile kWh sprzedaż z magazynu.
- Licznik operatora (Pstryk): Bilans dnia / miesiąca w kolorze wyniku (czerwony: koszt > sprzedaż, zielony: sprzedaż >
  koszt, wyróżnione kafle), kafel **Tarcza Pstryk** (średni koszt energii w miesiącu, limit 0,61 zł/kWh, szacowany rabat),
  w tabeli godzinowej osobno cena zakupu i cena sprzedaży + wiersz Razem.
- Ustawienia → **„Co masz”**: instalacja PV Sigen i/lub rekuperator Vallox (`[moduly] pv`, `vallox` = tak / nie / auto).
  **Tylko rekuperator:** aplikacja nie łączy się z falownikiem, nie pobiera prognoz PV i nie pokazuje komunikatów
  o falowniku (brak połączenia, alarmy, zaniki sieci) – zakładka Instalacja PV jest ukryta, strona otwiera się na
  zakładce Rekuperacja. **Tylko PV** – jak dotąd. Odznaczenie modułu wyłącza go; zebrane dane zostają w bazie.
- Istniejące instalacje bez zmian („auto”): PV włączone, chyba że wpisano tylko adres rekuperatora (adres falownika
  domyślny); rekuperator włączony, gdy wpisano jego adres IP.
- Ustawienia → Rekuperacja: przycisk **„Znajdź rekuperator”** – wyszukuje Vallox MV w sieci domowej (urządzenia
  z portem 80, potwierdzenie odczytem przez MyVallox), pokazuje model i numer seryjny; jeden znaleziony – adres wpisuje
  się sam. Nie trzeba znać adresu IP rekuperatora.
- Numer seryjny rekuperatora zapamiętywany automatycznie (`[rekuperacja] vallox_serial`). Gdy router zmieni adres IP
  (DHCP), po 10 min bez połączenia aplikacja sama znajduje rekuperator po numerze seryjnym i poprawia adres w config.ini.
- Ustawienia → Rekuperacja: przycisk **„Szukaj mierników”** – wspólna lista mierników poboru: urządzenia **Shelly**
  znalezione w sieci domowej (nazwa, model, IP, pobór teraz) i gniazdka z podłączonego konta **SmartLife**; przy każdym
  „To jest rekuperator” – rodzaj i adres / gniazdko ustawiają się same, bez wpisywania IP.

- **Pradcast – prognoza cen** (opcjonalnie, klucz w Ustawieniach): strategia planuje do pojutrza; godziny bez
  opublikowanych cen biorą prognozę rynku RDN przeliczoną na ceny zakupu i sprzedaży (dopasowanie z 7 dni, bez danych –
  taryfa). Aplikacja zapamiętuje prognozy i pokazuje ich **trafność** (średni błąd D+1 / D+2) na karcie strategii.
- Rekuperacja: **efektywność dnia** (ważona energią – z odszranianiem, jak „roczna efektywność” Vallox) obok sprawności
  chwilowej, **minimalna temperatura wyrzutu**, czas wyrzutu poniżej 0 °C i odszraniania; tabela „Efektywność
  sezonowa – dzień po dniu” (30 dni – rok) z sumą za okres.
- „Szukaj mierników”: oznaczenie „pasuje” (pobór 8–200 W) i test **„Sprawdź, który to rekuperator”** – Boost na 2 min
  (rekuperator sam wraca do profilu), wskazuje miernik, któremu wzrósł pobór (po potwierdzeniu).

### Poprawiono
- Strategia z Pstrykiem: cena sprzedaży = cena prosumencka Pstryka (depozyt pokrywa cały rachunek), a nie RCE z PSE.
- Telefon / aplikacja Android: po powrocie do aplikacji po ponad 3 min (wcześniej 10 min) strona się przeładowuje,
  a przy krótszej przerwie sama odświeża dane; czas odczytu w nagłówku na czerwono, gdy dane są starsze niż 2 min.
  Strona przeglądarki odświeża się tak samo po powrocie na kartę.
- `pyproject.toml`: Python od 3.11 (wcześniej 3.13), opis projektu; `uv run sigen-pv-monitor` uruchamia aplikację
  (wcześniej szablon „Hello”).

## [1.17.0] - 2026-10-24

### Dodano
- **Integracja SmartLife (Tuya)** jako źródło miernika poboru prądu rekuperatora (`smartlife.py`) – ta sama droga
  co integracja Tuya w Home Assistant, bez adresu IP gniazdka i bez konta deweloperskiego na iot.tuya.com:
  - logowanie: User Code z aplikacji SmartLife (Ja → zębatka → Konto i bezpieczeństwo) i skan kodu QR w Ustawieniach,
  - wybór gniazdka z listy urządzeń konta; token zapisany w bazie (tabela `smartlife_session`) i odświeżany w miejscu,
    klucz lokalny urządzenia nie jest zapisywany,
  - odczyt co 60 s (moc chwilowa, licznik energii); tylko odczyt – żadnych komend na gniazdko, stan przekaźnika bez zmian,
  - endpointy `/api/smartlife`, `/api/smartlife/connect`, `/api/smartlife/device` oraz sekcja w Ustawieniach,
  - skrypt diagnostyczny `tools/tuya_smartlife_probe.py` (QR, lista urządzeń, odczyt mocy / prądu / napięcia / energii).
- Projekt `uv` (`pyproject.toml`, `uv.lock`, pakiet `sigen-pv-monitor`), nowe zależności: `tuya-device-sharing-sdk`, `qrcode`.

### Poprawiono
- Rekuperacja, automat korekty przepływów: wstrzymywał się z komunikatem „włączone obejście wymiennika (bypass)”,
  gdy tylko przełącznik obejścia był zezwolony, mimo że wymiennik pracował w trybie „Odzysk ciepła”. Teraz o wstrzymaniu
  decyduje rzeczywisty stan wymiennika (bypass, odszranianie, odzysk chłodu); przełączniki służą tylko jako zapas,
  gdy rekuperator nie podaje stanu.

### Inne
- `.gitignore`: dodane pliki stanu automatów rekuperatora, klucze i pliki środowiskowe.

## [1.16.1] - 2026-10-24

### Poprawiono
- Automat temperatury nawiewu: poza miesiącami letnimi zawsze ustawia nastawę normalną (22 °C). Wcześniej nastawa
  letnia 17 °C mogła zostać na jesień i zimę, gdy temperatura wywiewu była w histerezie 21–22 °C – automat nic nie zmieniał.

### Dodano
- Automat temperatury nawiewu: lista **Ostatnie zmiany automatu** (10 ostatnich) – data i godzina, zmiana nastawy,
  powód oraz temperatura zewnętrzna i wywiewu w chwili decyzji; nieudane zapisy z treścią błędu.

## [1.16.0] - 2026-10-24

### Dodano
- Rekuperacja: **automatyczne rozpoznanie modelu Vallox** z rekuperatora (A_CYC_MACHINE_MODEL) – wystarczy wpisać adres IP.
  Na tej podstawie dobierany jest maks. przepływ (096 / 110 / 145 / 245 MV, także odpowiedniki DV… Adroit);
  dla modelu spoza listy – przepływ do wpisania w Ustawieniach. Ustawienie `model = auto` (domyślne dla nowych instalacji);
  ręczny wybór modelu dalej możliwy.
- Wykryty model na grafice rekuperatora i w nagłówku karty; wiersz „Model” ze źródłem (odczytany / wybrany / wpisany).

### Dokumentacja
- README: osobna sekcja Rekuperacja (wymagania, ustawienia, szacunek przepływu, sterowanie, szczegółowo automaty,
  planowane czujniki CO₂ SONOFF SAWF-08P, miernik poboru) ze zrzutami ekranu.

## [1.15.1] - 2026-10-23

### Poprawiono
- Rekuperacja: **wybór modelu Vallox** trafia do wydania (1.15.0 liczyło przepływ zawsze jak dla 110 MV, 385 m³/h przy
  3300 obr/min). Przepływ = maks. przepływ modelu (osobno nawiew i wywiew) × obroty ÷ obroty przy 100 %;
  obroty przy 100 % zapamiętywane same przy pracy na ≥ 98 % (np. 145 MV: ok. 2300 / 2560 obr/min).
- Model „inny”: osobny maks. przepływ nawiewu i wywiewu.

## [1.15.0] - 2026-10-23

### Dodano
- **Rekuperacja (opcjonalnie): rekuperator Vallox seria MV** (MyVallox, lokalny websocket). Zakładka pojawia się
  po wpisaniu adresu IP w Ustawieniach → Rekuperacja; bez tego aplikacja wygląda jak dotąd.
  - Na żywo: temperatury (zewn., nawiew, wywiew, wyrzut), sprawność odzysku, profil, stan wymiennika, CO₂,
    wilgotność, filtr, nagrzewnica, przepływ m³/h i moc odzyskana.
  - **Wybór modelu** (096 / 110 / 145 / 245 MV albo inny z ręcznie wpisanym przepływem): przepływ szacowany
    z obrotów wentylatorów i maks. przepływu modelu osobno dla nawiewu i wywiewu (dane Vallox przy 100 Pa);
    obroty przy 100 % zapamiętywane automatycznie przy pracy na ≥ 98 % (np. Boost 100 %) albo wpisane w Ustawieniach.
  - Balans przepływów nawiew / wywiew z temperatur wymiennika; ręczna zmiana wentylatorów trybu Dom
    (zakres 10–80 %, maks. ±10 % na raz) i **automat korekty** (1 % co godzinę, z zabezpieczeniem).
  - Obejście wymiennika (bypass, częściowe, chłodzenie) ręcznie albo **automat komfortu** (letnie chłodzenie).
  - Nastawa temperatury nawiewu we wszystkich profilach i **automat nastawy** (lato / zima / mróz).
  - Wykresy dnia (CO₂, sprawność, wilgotność, temperatury, pobór mocy, moc odzyskana), energia odzyskana
    w dniu i miesiącu; luki uzupełniane z wewnętrznego dziennika rekuperatora; historia zmian.
  - Każda zmiana z innego urządzenia w sieci wymaga PIN-u; automaty działają też przy zamkniętej stronie.
- **Miernik poboru prądu rekuperatora** (`meter.py`, opcjonalnie): gniazdka Shelly Gen1 i Gen2/Plus
  (rozpoznawane automatycznie) – pobór teraz, zużycie i koszt dnia / miesiąca, wykrywanie pracy nagrzewnicy.
  Inny miernik (np. Tuya, Tasmota) – opis i przykład w nagłówku `meter.py`. Bez miernika automat nastawy
  w mrozie korzysta z sygnału nagrzewnicy z rekuperatora.

## [1.14.0] - 2026-10-23

### Dodano
- **Zaniki sieci (praca wyspowa / off-grid):** rejestr 30009 instalacji (0 praca z siecią, 1 off-grid – zanik
  sieci, 2 off-grid włączony ręcznie) czytany co 5 s razem z mocami.
  - Podczas zaniku: czerwony pasek „Brak sieci – praca wyspowa” (od kiedy, ile trwa, SOC), czerwonawe tło strony,
    w schemacie „Sieć: brak”.
  - Historia zaników w `grid_events.json` (folder danych) i na stronie: „Ostatni zanik sieci” w karcie na żywo
    oraz rozwijana lista; `GET /api/grid_events`, a `/api/live` ma pola `grid_mode`, `offgrid`, `offgrid_since`,
    `last_outage`.
  - Wykrywanie działa, gdy komputer z aplikacją i router mają w tym czasie zasilanie (np. z obwodów rezerwowych).
- `.gitignore`: `grid_events.json` i `access_sessions.json` (przy uruchomieniu ze źródeł nie trafią do repozytorium).

### Poprawiono
- Aplikacja Android: **czarny ekran** po chwilowym braku połączenia (np. restart aplikacji na komputerze, telefon
  poza Wi-Fi). Wcześniej po błędzie okno zostawało puste, a Android potrafił je takim przywrócić. Teraz:
  - strona błędu z przyciskami „Ponów” i „Zmień adres” oraz automatycznym ponawianiem co 10 s,
  - po powrocie do aplikacji (po błędzie albo po ponad 10 min w tle) dashboard ładuje się od nowa,
  - awaria procesu strony (np. brak pamięci) tworzy nowe okno zamiast czarnego ekranu,
  - zmiana trybu ciemnego / rozmiaru czcionki nie przeładowuje okna,
  - strona zawsze pobierana z komputera (bez starej kopii w pamięci telefonu).
- README: nowe zrzuty ekranu.

## [1.13.0] - 2026-10-23

### Dodano
- Instalator: opcja **„Uruchamiaj w tle jako usługę Windows”** (domyślnie wyłączona, wymaga zgody administratora) –
  start z systemem także bez logowania, automatyczny restart po awarii (WinSW 2.12, licencja MIT). Dane i ustawienia
  zostają w folderze użytkownika (`%LOCALAPPDATA%\SigenPVMonitor`). Odinstalowanie programu usuwa też usługę.

### Zmieniono
- Przy pracy jako usługa: restart z zakładki Ustawienia ponownie uruchamia usługę, a przycisk „Zamknij aplikację”
  podpowiada, jak zatrzymać usługę.

## [1.12.1] - 2026-10-23

### Poprawiono
- Budowanie aplikacji Android w GitHub Actions (w 1.12.0 plik APK nie trafił do wydania).

## [1.12.0] - 2026-10-23

### Dodano
- **Aplikacja Android** (`SigenPV-android-x.y.z.apk` w wydaniu): dashboard na pełnym ekranie telefonu, adres komputera
  podawany przy pierwszym uruchomieniu, okno błędu połączenia z ponowieniem i zmianą adresu.
- **PIN do zmian z innych urządzeń** w sieci (Ustawienia → Strona). Podgląd bez hasła; zapis ustawień, restart i
  wyszukiwanie falownika z telefonu dopiero po PIN-ie (urządzenie zapamiętywane na rok). 5 błędnych prób = 5 min blokady.
  Na komputerze z aplikacją bez zmian.

## [1.11.1] - 2026-10-23

### Dodano
- Sprawność falownika: pole „ukryj przedziały z * (< 15 min danych)”, domyślnie wyłączone.

## [1.11.0] - 2026-10-22

### Zmieniono
- Prognoza PV: **wybór prognoz do wykresu** (można zaznaczyć kilka, np. ECMWF i Open-Meteo).
  - Dla każdej wybranej prognozy są dwie linie: dziś (kreskowana) i jutro (kropkowana), w stałym kolorze źródła.
  - Na wykresie zostaje też rzeczywista produkcja i rozrzut modeli (można go wyłączyć).
  - Wybór jest zapamiętywany w przeglądarce.
- Realna produkcja PV – połacie: oś czasu wykresu dnia obejmuje okres od pierwszej do ostatniej minuty z produkcją, a nie od wschodu do zachodu słońca.
- Licznik operatora (Pstryk), tabela godzinowa: godziny, w których koszt jest większy od sprzedaży, mają czerwone tło, a te, w których sprzedaż przewyższa koszt, zielone.

## [1.10.3] - 2026-10-22

### Poprawiono
- Strategia osobista: siatka stanu magazynu jest 3× gęstsza i zaokrąglana do najbliższej wartości. Wcześniejsze zaokrąglanie w dół gubiło do 0,2 kWh na godzinę, więc plan zaniżał opłacalność magazynu.

## [1.10.2] - 2026-10-22

### Zmieniono
- Czytelniejsze kafle prognozy:
  - przy głównej prognozie dopisek „(główna) · cały dzień”, a inne źródła jako „dla porównania”,
  - „Realizacja prognozy” podaje „wyprodukowano X z Y kWh przewidzianych do HH:MM”, z jakiej prognozy i kiedy pobranej,
  - przy prognozie bieżącej podana jest godzina pobrania.
  Główne źródło wybierasz w zakładce Ustawienia → Prognoza.

## [1.10.1] - 2026-10-22

### Poprawiono
- Linie włączone lub wyłączone w legendzie wykresu temperatur nie resetują się już przy odświeżeniu.

## [1.10.0] - 2026-10-22

### Zmieniono
- Wykres temperatur jest **dobowy, od północy do północy**, z wyborem dnia (‹ › / kalendarz / Dziś) i linią „teraz”.
  Widoki 7 i 30 dni kończą się na wybranej dobie. API: `/api/bat_temps?date=RRRR-MM-DD&days=1`.

## [1.9.0] - 2026-10-22

### Dodano
- Na dole strony:
  - **formularz uwag do autora**: rodzaj zgłoszenia, wiadomość i opcjonalny kontakt; wysyłka e-mailem przez program pocztowy albo jako zgłoszenie (issue) na GitHubie,
  - opcjonalnie dołączana wersja aplikacji i przeglądarki (bez adresów IP i kluczy),
  - stopka z autorem (Marek Grys), linkiem do repozytorium i licencją.

## [1.8.2] - 2026-10-22

### Zmieniono
- Temperatura ogniw i falownika na **jednym wykresie**: linie ogniw (średnio, maks., min.) i falownika (PCS),
  zielone pole zakresu korzystnego dla ogniw, linia 40 °C (falownik: możliwe ograniczanie mocy).
  - Sześć kafli w jednym rzędzie: ogniwa teraz, w okresie, % w zakresie; falownik teraz, maks. w okresie, różnica falownik − ogniwa.

## [1.8.1] - 2026-10-22

### Dodano
- Ustawienia falownika: osobny wykres **Temperatura falownika (PCS)** pod temperaturą ogniw:
  - temperatura wewnętrzna części mocy falownika,
  - progi Sigen dla temperatury otoczenia: zalecana 10–35 °C, ograniczanie mocy powyżej 40 °C, maksimum pracy 60 °C (TP2),
  - kafle: temperatura teraz, maksimum w okresie, różnica falownik − ogniwa.

### Zmieniono
- Opis temperatury ogniw: poniżej 0 °C bateria SigenStor najpierw się grzeje (do ok. 2 h), dopiero potem się ładuje (wg instrukcji Sigen).

## [1.8.0] - 2026-10-22

### Dodano
- Ustawienia falownika: zamiast grupy „Zadawanie mocy (nie ruszać)” jest wykres **Temperatura ogniw magazynu**:
  - średnia, maksymalna i minimalna temperatura ogniw, a do włączenia temperatura falownika (PCS),
  - zakres 24 h, 7 lub 30 dni,
  - zielone pole z zakresem korzystnym dla ogniw LFP (15–35 °C),
  - kafle: temperatura teraz, zakres w okresie, procent czasu w zakresie korzystnym, temperatura falownika.
  - Zapis co 60 s w tabeli `bat_temps`. Nowe rejestry: maks. i min. temperatura baterii (30620, 30621).
  - API: `/api/bat_temps?days=1|7|30`.

### Usunięto
- Grupa „Zadawanie mocy” w ustawieniach falownika: rejestry 40001–40007, 40030, 41500 nie są już odczytywane.

## [1.7.0] - 2026-10-22

### Dodano
- Realna produkcja PV – połacie: obok wykresu dnia (teraz na pół szerokości) kafel **Produkcja w miesiącach**.
  - Prosty wykres słupkowy z sumaryczną produkcją PV w każdym miesiącu (ostatnie 12 miesięcy).
  - Wartości z licznika narastającego produkcji falownika, tego samego co „Produkcja PV (instalacja)”.
  - Energia sprzed pierwszego odczytu (od uruchomienia instalacji) jest doliczana do pierwszego miesiąca.
  - API: `/api/pv_monthly`.

## [1.6.1] - 2026-10-22

### Zmieniono
- Strategia osobista (nowe parametry w `[strategia]`: `wartosc_sprzedazy`, `koszt_zuzycia_zl_kwh`):
  - okno zawsze od dziś 00:00 do jutra 24:00; minione godziny pokazują rzeczywiste odczyty, a pionowa linia oznacza „teraz”,
  - słupki pokazują zakup (w dół, na czerwono) i sprzedaż (w górę, na zielono) w zł na godzinę; dodano linię ceny sprzedaży,
  - oszczędność uwzględnia różnicę stanu magazynu na koniec okresu; kafel „Razem dziś + jutro”,
  - koszt zużycia baterii za każdą kWh oddaną z magazynu (domyślnie 0,10 zł/kWh) – plan nie cykluje magazynu dla grosza zysku,
  - wartość sprzedaży = RCE × współczynnik (domyślnie 1,0); bez cen na jutro cena sprzedaży liczona ostrożniej (× 0,9),
  - opis „standby – PV na sprzedaż”, gdy w trybie standby nadwyżka PV trafia do sieci.

## [1.6.0] - 2026-10-22

### Dodano
- **Strategia osobista – symulacja** (karta pod cenami energii). **Nic nie jest wysyłane do falownika.**
  - Godzinowy plan pracy magazynu od bieżącej godziny do końca jutra, z trzema trybami:
    - autokonsumpcja,
    - standby: magazyn czeka, a dom bierze prąd z sieci, np. w tanie noce zimą,
    - ładowanie z sieci w najtańszych godzinach.
  - Plan wybiera najtańszy wariant (programowanie dynamiczne). Uwzględnia:
    - prognozę PV,
    - typowe zużycie domu w każdej godzinie (średnia z 14 dni),
    - ceny godzinowe (z Pstryka, jeśli jest klucz, w przeciwnym razie z PSE i taryfy),
    - sprawność ładowania i rozładowania,
    - granice SOC z falownika.
  - Plan ogranicza liczbę przełączeń trybu.
  - Kafle: tryb teraz, następna zmiana, oszczędność na resztę dnia i na jutro względem samej autokonsumpcji.
  - Wykres SOC (plan i bez strategii), ceny i poboru z sieci; tabela godzinowa i opis metody.
  - API: `/api/strategy`. Parametry w `config.ini`, sekcja `[strategia]`: pojemność (puste = z falownika),
    moc ładowania oraz sprawność ładowania i rozładowania.

### Zmieniono
- Kafle Pstryka w kolorach: pobór i koszt na czerwono, oddanie i sprzedaż na zielono, bilans na niebiesko.

## [1.5.0] - 2026-10-21

### Dodano
- **Pstryk (opcjonalnie):** integracja z oficjalnym API Pstryka (tylko odczyt), włączana kluczem API
  w zakładce Ustawienia (pole maskowane, klucz zostaje w `config.ini`). Bez klucza dashboard działa jak dotąd.
  - Karta **Licznik operatora – Pstryk** (pokazywana tylko z kluczem), dla wybranego dnia:
    - pobór i oddanie z licznika operatora, z porównaniem do liczników Sigena,
    - koszt, sprzedaż i bilans dnia,
    - podsumowanie miesiąca, rozbicie kosztów (energia, dystrybucja, opłaty stałe, akcyza, VAT) i tabela godzinowa.
  - Ceny energii: linia **Pstryk (brutto)** na wykresie, kafel z bieżącą ceną Pstryka; najtańsze godziny według cen Pstryka.
  - Historia godzinowa w tabeli `pstryk_hour` : synchronizacja co 15 min,
    przy pierwszym uruchomieniu uzupełniane jest 35 dni wstecz.

## [1.4.0] - 2026-10-21

### Dodano
- Ustawienia falownika: duży kafel **Alarmy instalacji i falownika** (tylko odczyt, co 30 s).
  - Na zielono „Brak alarmów”, a przy alarmie jego nazwa na czerwono, z oznaczeniem źródła (falownik / instalacja).
  - Czytane rejestry: 30605/30606 (falownik) i 30027/30028 (instalacja).
  - **AFCI** – wykrycie łuku elektrycznego po stronie DC (Alarm1 bit 8) i usterka układu samotestu AFCI
    (Alarm2 bit 3) są wyróżnione.
  - Każda zmiana stanu alarmów trafia do historii („Historia zmian ustawień i alarmów”).

### Zmieniono
- W tabelach ustawień i odczytów falownika nie są już pokazywane numery rejestrów.

## [1.3.0] - 2026-10-21

### Zmieniono
- Prognoza na dziś to teraz **prognoza z dnia poprzedniego**, czyli ostatnia pobrana przed północą.
  Wykres, „Prognoza do teraz” i „Realizacja prognozy” porównują produkcję właśnie z nią.
  - Przebieg prognozy jest zamrażany o północy (tabela `forecast_src_da`).
  - Bieżąca, aktualizowana w ciągu dnia wartość jest widoczna tylko pomocniczo („aktualna X kWh”).
  - Prognoza na jutro jest aktualizowana do północy.
  - Bez prognozy z dnia poprzedniego (np. pierwszy dzień działania) pokazywana jest bieżąca, z ostrzeżeniem.

## [1.2.0] - 2026-10-21

### Dodano
- Straty falownika podzielone wg metodyki HTW Berlin (Energy Storage Inspection) na trzy kafelki dnia,
  z rozwijanym opisem metody:
  - straty konwersji,
  - zużycie własne w czuwaniu (średnia moc i czas),
  - odchyłki regulacji: pobór z sieci mimo rozładowującego się magazynu i oddanie do sieci mimo ładowania.
- Na żywo: oznaczenie „(czuwanie)” przy stratach, gdy falownik nic nie przetwarza.
- Prognoza: przy aktualizacji i w kafelkach widać dzień i godzinę pobrania prognozy, a także wartość prognozy
  z poprzedniego dnia, jeśli jest.

### Poprawiono
- Oś Y wykresów pokazuje zaokrąglone wartości zamiast np. 0.6000000000000001 kW.

## [1.1.0] - 2026-10-21

### Dodano
- Ustawienia: przycisk „Znajdź falownik” obok pola adresu IP.
  - Skanuje sieć domową, czyli podsieci /24 komputera, w poszukiwaniu otwartego portu Modbus TCP (502).
  - Dla każdego trafienia odczytuje model falownika i SOC magazynu (tylko odczyt).
  - Przycisk „Użyj” wpisuje znaleziony adres; urządzenia, które nie są falownikiem Sigenergy, są oznaczone.
- API: `POST /api/discover` (`{"port": 502, "network": "192.168.0"}`, oba pola opcjonalne; tylko sieci prywatne).

## [1.0.0] - 2026-10-21

Pierwsze publiczne wydanie.

### Dodano
- Podgląd na żywo co 5 s: PV, dom, magazyn (SOC), sieć, moc AC falownika i straty przetwarzania.
  Straty są liczone z mocy DC stringów, a minuty z rozjechanymi odczytami są odrzucane.
- Energia dnia z liczników falownika:
  - wymiana z siecią z liczników punktu przyłączenia,
  - autokonsumpcja i samowystarczalność,
  - wykres mocy, tabela godzinowa, historia dni.
- Prognoza PV dla każdej połaci na dziś i jutro:
  - Open-Meteo (6 modeli i ich średnia) oraz forecast.solar,
  - porównanie z rzeczywistą produkcją i trafność prognoz z dnia poprzedniego,
  - wykresy od wschodu do zachodu słońca.
- Realna produkcja stringów PV1–PV4 (napięcie × prąd).
- Ceny energii z PSE (RCE, SDAC) z taryfą dystrybucyjną G11, G12, G13… dla 5 operatorów,
  konfigurowalnym wzorem ceny zakupu i wskazaniem najtańszych godzin.
- Sprawność falownika w przedziałach mocy, zapisywana dziennie.
- 59 odczytów falownika i ustawienia (tylko odczyt) z historią zmian.
- Baza SQLite, konfiguracja w `config.ini` i zakładka **Ustawienia** z zapisem i ponownym uruchomieniem.
- Wersja dla Windows bez Pythona: instalator (Inno Setup, autostart opcjonalnie) i wersja przenośna (PyInstaller).
  Buduje je GitHub Actions dla tagów `v*`.
- Chart.js dołączony lokalnie, więc strona działa także bez dostępu do CDN.
