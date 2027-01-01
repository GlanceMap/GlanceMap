# Polityka prywatności GlanceMap

Ostatnia aktualizacja: 2026-12-25

Ta polityka prywatności dotyczy GlanceMap, w tym aplikacji na zegarek Wear OS i towarzyszącej aplikacji na Androida, rozpowszechnianych pod nazwą GlanceMap i pakietem `com.glancemap.glancemapwearos`.

Kontakt w sprawach prywatności: `Glancemap@protonmail.com`

## Podsumowanie

GlanceMap działa przede wszystkim na Twoich urządzeniach. Większość nawigacji, renderowania map, przechowywania plików, ustawień i transferów telefon/zegarek odbywa się lokalnie na zegarku i telefonie.

Nie wymagamy konta do korzystania z aplikacji. Nie sprzedajemy Twoich danych osobowych. Nie używamy Twojej lokalizacji ani plików do reklam.

## Do jakich danych mamy dostęp i dlaczego

### 1. Dane lokalizacji na zegarku i w aplikacji towarzyszącej

- Dokładna lub przybliżona lokalizacja, gdy udzielisz dostępu.
- Używana do bieżącej nawigacji, centrowania mapy, prowadzenia po trasie, ETA, funkcji kompasu/lokalizacji i powiązanych funkcji GPS na pierwszym planie.
- Jeśli użyjesz śledzenia na żywo w aplikacji towarzyszącej, lokalizacja telefonu jest wysyłana do Arkluz, by publikować Twój bieżący ślad dla skonfigurowanej grupy. Jeśli włączysz „Uruchamiaj z REC”, śledzenie zaczyna się z każdym nagraniem uruchomionym na telefonie i zatrzymuje się, gdy to nagranie się kończy.
- Uruchomione przez Ciebie nagrywanie, prowadzenie po trasie i sesje śledzenia na żywo mogą nadal używać lokalizacji, gdy ekran jest wyłączony lub aplikacja nie jest widoczna. W tym czasie działa usługa na pierwszym planie z powiadomieniem, a używanie lokalizacji na potrzeby sesji kończy się, gdy ją zakończysz.
- Aplikacja towarzysząca może też poprosić o lokalizację w tle (`ACCESS_BACKGROUND_LOCATION`, w Androidzie „Zawsze zezwalaj”). Prosi o nią tylko przy uruchamianiu śledzenia na żywo, aby udostępniana pozycja była aktualizowana także wtedy, gdy aplikacja jest zamknięta lub nieużywana. To uprawnienie jest opcjonalne: możesz odmówić i mimo to uruchomić śledzenie na żywo, a także cofnąć je w dowolnej chwili w ustawieniach Androida. Aplikacja na zegarek o nie nie prosi.

### 2. Pliki i treści użytkownika

- Pliki, które wybierasz do importu, otwarcia, wygenerowania, przechowania, transferu lub eksportu, w tym `.gpx`, `.map`, `.poi`, `.rd5` i pliki diagnostyczne.
- Używane do wyświetlania map, tras, POI, danych tras, transferów telefon/zegarek i opcjonalnego eksportu diagnostyki.
- Zależnie od zawartości pliki te mogą zawierać dane osobowe lub poufne.

### Udostępnianie aktywności w Health Connect

Jeśli zezwolisz na to w Health Connect i zdecydujesz się wysłać zapisaną aktywność, aplikacja towarzysząca zapisuje w Health Connect na telefonie następujące dane tej aktywności, o ile nagranie je zawiera: tytuł, rodzaj aktywności, czas i pauzy, trasę GPS z wysokością, dystans, sumę podejść, kalorie aktywne i całkowite, tętno, prędkość, kadencję oraz moc. Możesz zezwolić tylko na niektóre z nich. GlanceMap wysyła aktywność na Twoje żądanie albo, jeśli włączysz automatyczne wysyłanie w ustawieniach, każde nowe nagranie zaraz po zapisaniu go na telefonie. Nie odczytuje danych z Health Connect. Inne aplikacje mogą odczytać te dane tylko wtedy, gdy zezwolisz na to w Health Connect; obowiązują ich własne polityki prywatności. W Health Connect możesz zmienić dostęp lub usunąć te dane.

### 3. Informacje o urządzeniu, aplikacji i połączeniu

- Wersja aplikacji, model urządzenia, wersja Android/Wear OS, stan powiadomień i uprawnień lokalizacji/Bluetooth/powiadomień, stan Bluetooth/Wi-Fi/sieci, informacje o pobliskich zegarkach, stan transferu, identyfikatory wybranego zegarka i lokalne metadane plików, takie jak nazwy i rozmiary.
- Używane do parowania, transferów, zgodności, powiadomień, debugowania i wydajności.

### 4. Diagnostyka i informacje o awariach

- Aplikacja może przechowywać na urządzeniu lokalne informacje o awariach i logi diagnostyczne.
- Przy ręcznym eksporcie diagnostyki raport może zawierać szczegóły urządzenia i aplikacji, wiersze logów, stosy wywołań awarii, informacje o transferach, znaczniki czasu, nazwy wybranych plików oraz — jeśli włączono zbieranie diagnostyki — telemetrię lokalizacji lub GNSS.
- Opcjonalne zbieranie diagnostyki w aplikacji towarzyszącej zapisuje też ogólne wyniki i wskaźniki funkcji dla importu GPX, funkcji Plan wyprawy, pogody i Zegarek na żywo. Te wpisy celowo pomijają tekst GPX, tytuły i identyfikatory tras, współrzędne, notatki, planowane daty i godziny, wartości prognozy oraz bieżące wartości dystansu, tempa, wysokości i ETA.
- Diagnostyka służy rozwiązywaniu problemów i opuszcza urządzenie tylko wtedy, gdy wyraźnie wybierzesz jej wysłanie lub eksport.

### 5. Ustawienia i preferencje lokalne

- Preferencje takie jak jednostki, interwał GPS, opcje map, parametry ostatniego importu lub pobierania, historia transferów i wybór motywów.
- Ustawienia śledzenia na żywo, takie jak nazwa grupy, hasło uczestnika, hasło widza, nazwa uczestnika, opcjonalne adresy e-mail powiadomień i alertów, interwał alertu bezruchu, szkice komentarzy i wybrany GPX odniesienia.
- Używane do zapamiętywania konfiguracji i wygody przy kolejnych uruchomieniach.

## Kiedy dane opuszczają urządzenie

Dane mogą opuścić urządzenie w następujących sytuacjach:

### 1. Pobieranie na żądanie użytkownika od zewnętrznych dostawców danych

Gdy żądasz danych POI online, tras, wysokości, podglądu mapy lub podobnych danych, aplikacja wysyła wybranemu dostawcy informacje potrzebne do realizacji żądania, np. wybrany obszar geograficzny (prostokąt graniczny), nazwy kafelków tras, współrzędne wyświetlanych kafelków mapy lub żądane pliki.

Gdy wyświetlasz mapę online w aplikacji towarzyszącej lub porównujesz dwie, aplikacja pobiera od dostawcy tej mapy obrazy wyświetlanego obszaru. Obszar ten może obejmować Twoją lokalizację. Nakładki Szlaki piesze, Trasy zimowe, Stoki narciarskie, Ślady GPS, Parki i rezerwaty, Strefy ciszy oraz Nazwy działają tak samo, także na mapie offline. Parki i rezerwaty oraz Strefy ciszy pytają tylko usługi krajów widocznych na mapie. Nakładki są wyłączone, dopóki ich nie włączysz, a po wyłączeniu nie pobierają już obrazów. Ci dostawcy nie otrzymują Twoich śladów ani zapisanej lokalizacji.

Gdy otworzysz Znajdź szlaki w aplikacji towarzyszącej, pyta ona Waymarked Trails o szlaki piesze wokół obszaru pokazanego na mapie, i ponownie, gdy przesuniesz mapę w inne miejsce. Następnie pobiera szczegóły szlaków z listy i szlaku, który otworzysz. Waymarked Trails nie otrzymuje Twoich śladów ani zapisanej lokalizacji. Gdy obszar ten sięga Szwajcarii lub Liechtensteinu, Znajdź szlaki pyta też szwajcarski geoportal federalny (`api3.geo.admin.ch`) o trasy SchweizMobil na tym obszarze i o wysokości wzdłuż tych tras. On także nie otrzymuje Twoich śladów ani zapisanej lokalizacji. Każde z tych dwóch źródeł możesz wyłączyć filtrem Źródło.

Gdy obszar ten sięga Bawarii, Znajdź szlaki proponuje pobranie oficjalnych szlaków Bawarii. Tylko jeśli się zgodzisz, aplikacja pobiera ten plik z bawarskiego urzędu geodezji (`geodaten.bayern.de`). Plik jest taki sam dla wszystkich: urząd nie otrzymuje obszaru, Twoich śladów ani zapisanej lokalizacji. Pobrane szlaki są przeszukiwane na telefonie. Aplikacja pobiera nowszy plik tylko na Twoje polecenie, a szlaki możesz usunąć w dowolnej chwili.

Gdy routing online jest włączony, aplikacja towarzysząca wysyła do BRouter (`brouter.de`) punkty trasy, którą ma obliczyć. Mogą one obejmować Twoją bieżącą pozycję, na przykład gdy trasa zaczyna się tam, gdzie jesteś. „Dopasuj do szlaków” wysyła punkty wybranego nagrania, mniej więcej jeden co 200 metrów, gdy danych routingu dla jego obszaru nie ma na telefonie. Routing online jest wyłączony, dopóki go nie włączysz. Gdy jest wyłączony, trasy są obliczane na telefonie.

Gdy włączysz nakładkę Znaki wodne w aplikacji towarzyszącej, mapa pobiera z OpenSeaMap kafelki znaków nawigacyjnych dla wyświetlanego obszaru. Nakładka jest wyłączona, dopóki jej nie włączysz, a po wyłączeniu nie pobiera już kafelków. Gdy wybierzesz mapę Open Waters: Seamap, jej styl, kafelki, czcionki i symbole są pobierane z Open Waters i VersaTiles dla wyświetlanego obszaru. Żadna z tych usług nie otrzymuje Twoich śladów ani zapisanej lokalizacji.

Gdy włączysz Radar opadów, Błyskawice, Pokrywę śnieżną lub Punkty ciepła na mapie aplikacji towarzyszącej, aplikacja pobiera obrazy radarowe z NOAA/NWS (Stany Zjednoczone) lub EUMETNET OPERA (Europa, udostępniane przez EUMETSAT), obrazy błyskawic z EUMETSAT albo obrazy śniegu lub punktów ciepła z NASA GIBS. Te żądania zawierają wyświetlany obszar mapy, a w przypadku radaru europejskiego części obrazu, które go obejmują, oraz godzinę obrazu lub dobę UTC, a w przypadku śniegu także poprzednie doby. Aplikacja pyta też każdą z usług o czas najnowszego obrazu, bez podawania pozycji na mapie. Radar opadów nie wysyła żądań, dopóki mapa nie pokazuje ani USA, ani Europy, a Błyskawice, dopóki nie pokazuje ani Europy, ani Afryki. Żądania ustają, gdy wyłączysz nakładkę, ukryjesz mapę, przełączysz się na widok 3D albo opuścisz aplikację. Żadna z usług nie otrzymuje Twoich śladów ani zapisanej lokalizacji. Nakładki nie są dostępne do pobrania offline, ale ostatnio oglądane obrazy mogą pozostać w pamięci podręcznej mapy.

Jak przy zwykłych żądaniach internetowych, dostawcy mogą też otrzymać standardowe metadane, takie jak adres IP, czas żądania, identyfikator user-agent lub podobne informacje o połączeniu.

Gdy w aplikacji towarzyszącej żądasz prognozy pogody, do Open-Meteo wysyłane są wybrane współrzędne prognozy i opcjonalnie wysokość trasy. Możesz wybrać punkt trasy GPX, miejsce na mapie lub w wyszukiwarce albo bieżącą lokalizację telefonu. Bieżąca lokalizacja używa jednego aktualnego odczytu po uzyskaniu uprawnienia na pierwszym planie; nie włącza śledzenia w tle ani nagrywania. Prognoza jest pobierana tylko wtedy, gdy zdecydujesz się ją wczytać, wybrać lub odświeżyć. Pobieranie lokalizacji zatrzymuje się po opuszczeniu strony pogody lub przejściu aplikacji w tło. Aby pokazać pogodę na mapie, wysyłana jest siatka do 256 współrzędnych wokół zaplanowanej aktywności lub środka mapy, gdy ją włączasz, gdy otwierasz, zmieniasz, zamykasz lub ukrywasz aktywność przy włączonej pogodzie albo gdy ją odświeżasz. Prognozy są przechowywane w ograniczonej ilości w prywatnej pamięci aplikacji do użytku offline.

Po włączeniu wyszukiwania miejsc i adresów online zapytania o miejsca trafiają do Photon, także te, które uruchamiają się same, gdy zrobisz przerwę po wpisaniu co najmniej trzech znaków. Francuskie adresy pocztowe są najpierw wyszukiwane przez IGN Géoplateforme (Base Adresse Nationale), a w razie braku wyniku przez Photon. Photon otrzymuje wpisany lub wysłany tekst i współrzędne środka mapy do dopasowania wyników; IGN otrzymuje wpisany lub wysłany adres i kod pocztowy. Gdy wyszukiwanie online jest włączone, aplikacja towarzysząca wysyła też jednorazowo do Photon punkt prognozy zaokrąglony do około 100 m, aby nazwać miejscowość lub obszar wyświetlany obok współrzędnych; nazwa jest zapisywana z prognozą w telefonie. Po wyłączeniu wyszukiwania online przeszukiwane są tylko pobrane pliki POI. Teksty wyszukiwania i adresy są wyłączone z dzienników diagnostycznych wyszukiwania GlanceMap.

Eksperymentalny widok terenu 3D wyświetla lokalne dane wysokości, widoczne ślady i ostatnią lokalizację na urządzeniu. Mapy offline są renderowane lokalnie; po wybraniu mapy rastrowej online dostawca otrzymuje żądania kafelków obejmujących oglądany obszar. Gdy wysokość online jest włączona i brakuje danych lokalnych, żądania kafelków terenu trafiają także do Mapterhorn (`tiles.mapterhorn.com`). Ślady i lokalizacja nie są przesyłane do usługi renderowania 3D.

Biblioteka aplikacji towarzyszącej pokazuje mały podgląd każdej mapy online dla obszaru aktualnie widocznego na Twojej mapie, który może obejmować Twoją lokalizację. Gdy podgląd pojawia się na ekranie i nie jest jeszcze zapisany na urządzeniu, aplikacja pobiera ten obszar od dostawcy mapy, nawet jeśli nigdy jej nie wybierzesz. Jeśli mapa regionalna nie obejmuje tego obszaru, podgląd pokazuje środek jej własnego zasięgu. Podglądy są przechowywane w ograniczonej pamięci podręcznej na urządzeniu.

Obecna konfiguracja aplikacji korzysta m.in. z:

- `photon.komoot.io` (wyszukiwanie miejsc online)
- `refuges.info`
- `overpass-api.de`
- `tile.openstreetmap.org`
- `a.tile.opentopomap.org`, `tiles.openfreemap.org` (także nakładka Nazwy), `a.tile-cyclosm.openstreetmap.fr`, `server.arcgisonline.com` (Esri), `sgx.geodatenzentrum.de` (TopPlusOpen) (światowe mapy online)
- `tile.tracestrack.com`, `api.maptiler.com` (mapy online, tylko w wersjach do tego skonfigurowanych)
- `data.geopf.fr` (mapy IGN Francji i nakładka Parki i rezerwaty we Francji, wyszukiwanie francuskich adresów pocztowych)
- `wmts.geo.admin.ch`, `wms.geo.admin.ch` (mapy swisstopo, nakładki Parki i rezerwaty oraz Strefy ciszy w Szwajcarii)
- `www.lfu.bayern.de` (opcjonalna nakładka Parki i rezerwaty w Bawarii)
- `kart.miljodirektoratet.no` (opcjonalna nakładka Parki i rezerwaty w Norwegii)
- `services3.arcgis.com` (opcjonalna nakładka Strefy ciszy w Tyrolu; pobierane są od razu wszystkie strefy Tyrolu, a nie wyświetlany obszar)
- `mapsneu.wien.gv.at` (Austria), `ags.cuzk.gov.cz` (Czechy), `wmtsod1.bayernwolke.de` (Bawaria), `geomap.reteunitaria.piemonte.it` (Piemont), `geoservices.buergernetz.bz.it` (Tyrol Południowy), `cache.kartverket.no` (Norwegia), `www.ign.es` (Hiszpania), `geoserveis.icgc.cat` (Katalonia), `cyberjapandata.gsi.go.jp` (Japonia), `maps.six.nsw.gov.au` (Nowa Południowa Walia), `basemap.nationalmap.gov` (Stany Zjednoczone) (krajowe i regionalne mapy online)
- `tile.waymarkedtrails.org`, `hiking.waymarkedtrails.org` (nakładki tras, Znajdź szlaki)
- `api3.geo.admin.ch` (Znajdź szlaki w Szwajcarii i Liechtensteinie)
- `geodaten.bayern.de` (opcjonalne pobieranie szlaków Bawarii)
- `tiles.opensnowmap.org` (opcjonalna nakładka stoków narciarskich)
- `gps.tile.openstreetmap.org` (opcjonalna nakładka śladów GPS)
- `tiles.mapterhorn.com` (cieniowanie i wysokość online, pobieranie danych wysokości)
- `tiles.openseamap.org` (opcjonalna nakładka znaków nawigacyjnych)
- `tiles.openwaters.io`, `tiles.versatiles.org` (mapa Open Waters: Seamap)
- `opengeo.ncep.noaa.gov` (opcjonalny radar opadów, Stany Zjednoczone)
- `s3.r1.cloud.eumetsat.int` (opcjonalny radar opadów, Europa)
- `view.eumetsat.int` (opcjonalne błyskawice, Europa i Afryka)
- `gibs.earthdata.nasa.gov` (opcjonalna pokrywa śnieżna i punkty ciepła)
- `brouter.de` (pliki routingu, opcjonalny routing online)
- `download.mapsforge.org`
- `arkluz.com`
- `api.open-meteo.com` (gdy żądasz prognozy)

Jeśli otworzysz z aplikacji towarzyszącej zewnętrzne strony pobierania map lub GPX, obowiązują na nich ich własne polityki prywatności.

### 2. Opcjonalne śledzenie na żywo przez Arkluz

Gdy uruchamiasz śledzenie na żywo w aplikacji towarzyszącej, wysyła ona do Arkluz pozycję GPS, znacznik czasu, dokładność, opcjonalną wysokość i prędkość, poziom baterii, nazwę grupy, hasło i nazwę uczestnika, opcjonalne adresy e-mail powiadomień i alertów oraz ustawienia alertów bezruchu.

Jeśli dodasz trasę GPX lub komentarz, one też są wysyłane do Arkluz dla grupy śledzenia. Jeśli wysyłanie przez sieć się nie powiedzie, aplikacja może tymczasowo zapisać lokalnie oczekujące punkty GPS i ponowić wysyłanie później. Oczekuje się, że Arkluz automatycznie usuwa ślady i pozycje śledzenia na żywo po 7 dniach.

### 3. Transfer plików telefon/zegarek

Wybrane pliki są przesyłane między telefonem a zegarkiem kanałami komunikacji Google Wear OS, a w niektórych przypadkach przez chroniony tokenem lokalny transfer HTTP Wi-Fi w Twojej sieci lokalnej.

Nie prowadzimy dedykowanej usługi chmurowej dla tych transferów.

### 4. Eksport diagnostyki inicjowany przez użytkownika

Jeśli wybierzesz eksport lub wysłanie diagnostyki e-mailem, wybrana zawartość jest dołączana do szkicu e-maila lub udostępniana przez wybraną aplikację. Dostawca poczty lub inne wybrane miejsce docelowe obsługuje transmisję według własnych zasad.

### 5. Opcjonalne usługi Firebase, jeśli skonfigurowano je w kompilacji wydania

Kod GlanceMap zawiera opcjonalną ścieżkę przyszłej integracji z Firebase Analytics i Firebase Crashlytics.

W obecnej sprawdzonej konfiguracji Firebase nie jest włączone, a GlanceMap nie wysyła tam analityki ani raportów o awariach.

Jeśli Firebase zostanie włączone w przyszłym wydaniu, Google lub Firebase mogą przetwarzać zdarzenia analityczne, diagnostykę awarii, metadane urządzenia/aplikacji i powiązane informacje o wydajności zgodnie z warunkami i zasadami prywatności Google. Przed wydaniem należy wtedy ponownie sprawdzić formularz Bezpieczeństwo danych Google Play i tę politykę.

## Udostępnianie

Możemy udostępniać dane wyłącznie w zakresie potrzebnym do funkcji, które wybierasz:

- Składnikom komunikacji Wear OS / usług Google Play łączącym telefon z zegarkiem i przesyłającym między nimi dane.
- Zewnętrznym dostawcom, z których bezpośrednio korzystasz do pobierania map, POI, tras lub terenu, oraz Open-Meteo, gdy żądasz prognozy pogody.
- Arkluz, gdy używasz opcjonalnego śledzenia na żywo.
- Wybranej aplikacji poczty lub udostępniania i dalszemu dostawcy, gdy ręcznie wysyłasz diagnostykę lub eksportowane pliki.
- Firebase lub Google tylko wtedy, gdy Firebase jest włączone w zainstalowanym wydaniu.

Nie sprzedajemy Twoich danych osobowych.

## Przechowywanie, okres retencji i usuwanie

- Importowane mapy, pliki GPX, bazy POI, pakiety tras, ustawienia i podobne dane robocze są zwykle przechowywane lokalnie do ich usunięcia, wyczyszczenia danych aplikacji lub odinstalowania.
- Tymczasowa pamięć podręczna może być usuwana automatycznie lub przez wbudowane działania czyszczenia.
- Prognozy pogody, w tym wybrane współrzędne, opcjonalna wysokość trasy, wartości prognozy i czas pobrania, są przechowywane w prywatnej pamięci aplikacji towarzyszącej, aby były dostępne offline. Aplikacja zachowuje ograniczoną historię (do 12 prognoz na obszar trasy i 96 łącznie), automatycznie zastępuje starsze wpisy i usuwa ją po wyczyszczeniu danych aplikacji towarzyszącej lub jej odinstalowaniu.
- Historia transferów, ostatnie parametry pobierania/importu i stan pomocy mogą pozostać lokalnie do wyczyszczenia, nadpisania lub usunięcia z danymi aplikacji.
- Ustawienia grupy śledzenia na żywo, hasła, ustawienia e-mail, szkice komentarzy, wybrany GPX odniesienia i pozycje oczekujące na ponowną wysyłkę mogą pozostać lokalnie do wyczyszczenia, nadpisania, wysłania, wylogowania, usunięcia w ramach czyszczenia lub wraz z danymi aplikacji.
- Lokalne pliki awarii i diagnostyki mogą pozostać na urządzeniu do nadpisania, wyczyszczenia lub odinstalowania aplikacji.
- Pliki diagnostyczne przygotowane do e-maila mogą pozostać w pamięci podręcznej do wyczyszczenia przez aplikację, system lub Ciebie.
- GlanceMap nie wymaga konta, więc nie ma profilu chmurowego powiązanego z kontem do usunięcia.

## Bezpieczeństwo

- Aplikacja przechowuje dane głównie w prywatnej pamięci aplikacji i w razie potrzeby używa Android `FileProvider` do kontrolowanego udostępniania plików.
- Żądania do zewnętrznych dostawców danych w obecnej konfiguracji zazwyczaj używają HTTPS.
- Żądania śledzenia na żywo do Arkluz używają HTTPS w konfiguracji wydania.
- Lokalny transfer Wi-Fi z telefonu na zegarek używa obecnie chronionego tokenem połączenia HTTP w Twojej sieci i nie należy go traktować jak internetowego magazynu z szyfrowaniem end-to-end.
- Żaden sposób przechowywania ani transmisji nie jest całkowicie bezpieczny, a wybrane usługi i aplikacje zewnętrzne mają własne zasady bezpieczeństwa.

## Twój wybór

Możesz:

- Przyznawać lub odmawiać uprawnień do lokalizacji, powiadomień i Bluetooth.
- Decydować, które pliki importować, generować, przesyłać i eksportować.
- Decydować o tworzeniu/dołączaniu do grupy śledzenia na żywo, uruchamianiu/zatrzymywaniu śledzenia, dodawaniu GPX/komentarzy i konfiguracji e-maili powiadomień oraz alertów.
- Decydować o zbieraniu diagnostyki i wysyłaniu jej e-mailem.
- Zarządzać lokalnymi plikami, pamięcią podręczną i danymi aplikacji lub je usuwać w aplikacji albo ustawieniach Androida.
- Odinstalować aplikację, by usunąć jej lokalne dane z urządzenia, z uwzględnieniem zwykłego działania Androida i plików wyeksportowanych gdzie indziej.

## Dzieci

GlanceMap nie jest aplikacją przeznaczoną dla dzieci.

## Zmiany tej polityki

Możemy aktualizować tę politykę wraz ze zmianami aplikacji. Przy istotnych zmianach zaktualizujemy datę „Ostatnia aktualizacja”.

## Kontakt

Pytania i wnioski dotyczące prywatności można wysyłać na:

`Glancemap@protonmail.com`
