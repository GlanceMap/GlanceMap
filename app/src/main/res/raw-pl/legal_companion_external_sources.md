# Źródła zewnętrzne aplikacji towarzyszącej

Ostatni przegląd: 2026-12-23

Ten plik wymienia zewnętrzne strony i API używane przez aplikację towarzyszącą do pobierania, importowania, wyszukiwania i map online.

## 1) Strony pobierania map (otwierane w przeglądarce)

1. OpenAndroMaps
   - https://www.openandromaps.org/en/downloads

2. Alternativas Libres
   - https://alternativaslibres.org/en/downloads-mf.php

3. BBBike Extract
   - https://extract.bbbike.org/?format=mapsforge-osm.zip

4. Vector City
   - https://vector.city/

5. Freizeitkarte
   - https://www.freizeitkarte-osm.de/android/en/index.html

6. OpenHiking
   - https://www.openhiking.eu/en/downloads/mapsforge-maps

## 2) Skróty do stron GPX (otwierane w przeglądarce)

1. gpx.studio
   - https://gpx.studio/

2. Trackbook
   - https://trackbook.com/

## 3) API schronień/POI używane bezpośrednio przez aplikację towarzyszącą

1. API bbox Refuges.info
   - https://www.refuges.info/api/bbox

2. API poligonów Refuges.info
   - https://www.refuges.info/api/polygones

3. Interpreter Overpass API
   - https://overpass-api.de/api/interpreter

## 4) Pobieranie danych tras

1. Segmenty tras BRouter
   - https://brouter.de/brouter/segments4/

## 5) Dane wysokości DEM

1. Kafelki terenu Mapterhorn: z nich powstają pliki wysokości offline, a wysokość online je czyta
   - https://tiles.mapterhorn.com/
   - Źródła i licencje: https://mapterhorn.com/attribution
   - https://download.mapterhorn.com/attribution.json

2. Wcześniejsze pobrania, czytane dalej, dopóki istnieją: Mapsforge DEM3 i Mapzen Terrain Tiles / AWS Skadi
   - https://download.mapsforge.org/maps/dem/ReadMe.md
   - https://www.mapzen.com/rights/

## 6) Wyszukiwanie miejsc i adresów (przegląd 2026-10-17)

1. Globalne wyszukiwanie miejsc Photon / OpenStreetMap
   - https://photon.komoot.io/api/
   - https://www.openstreetmap.org/copyright

2. Francuskie adresy pocztowe IGN Géoplateforme / Base Adresse Nationale
   - https://data.geopf.fr/geocodage/search
   - https://adresse.data.gouv.fr/outils/api-doc/adresse
   - Dane BAN: Licence Ouverte 2.0; informacja o IGN/BAN jest widoczna przy wynikach.
   - Obsługiwane francuskie adresy są najpierw wyszukiwane przez IGN; przy braku wyników używany jest Photon.
   - Przełącznik wyszukiwania online w aplikacji towarzyszącej wyłącza obie usługi.

## 7) Opcjonalny widok terenu 3D (przegląd 2026-11-01)

- Obraz jest renderowany na urządzeniu przez WorldWind Kotlin 2.2.1 (Apache-2.0); zobacz informacje o podmiotach trzecich. Domyślne usługi obrazów i wysokości WorldWind nie są używane.
- Mapy offline: obraz pochodzi z wybranej lokalnej mapy i motywu, a wysokość z plików lokalnych. Mapy offline nigdy nie używają wysokości online.
- Mapy rastrowe online: kafelki są pobierane bezpośrednio od wybranego dostawcy, którego informacja o autorstwie pozostaje widoczna. Dostawcy stylów wektorowych nie są obsługiwani w 3D.
- Wysokość online, gdy jest włączona dla mapy online, używa kafelków Terrarium Mapterhorn z `tiles.mapterhorn.com`.
  Autorstwo: https://mapterhorn.com/attribution
- Widoczne ślady i ostatnia lokalizacja są wyświetlane lokalnie i nie są wysyłane do usługi renderowania ani śledzenia. Tak jak przy innych mapach online, żądania kafelków ujawniają wyświetlany obszar.

## 8) Mapy online (przegląd 2026-12-23)

Każda mapa pokazuje własną informację o źródle. Kafelki mapy są pobierane od jej dostawcy, gdy mapa jest wyświetlana, porównywana lub pokazywana jako podgląd w Bibliotece.

Cały świat:

1. OpenTopoMap (domyślna mapa online)
   - https://opentopomap.org/about
   - CC BY-SA; dane OpenStreetMap i SRTM

2. Standardowa mapa OpenStreetMap
   - https://www.openstreetmap.org/copyright
   - Zasady korzystania z kafelków: https://operations.osmfoundation.org/policies/tiles/
   - Aplikacja zawiera też przybliżone obrysy regionów, które mają własną mapę, uproszczone z OpenStreetMap (© współtwórcy OpenStreetMap, ODbL)

3. OpenFreeMap, używany także przez nakładkę Nazwy
   - https://openfreemap.org/
   - Dane OpenMapTiles i OpenStreetMap

4. CyclOSM
   - https://www.cyclosm.org/
   - Kafelki udostępniane przez OpenStreetMap France; dane OpenStreetMap

5. Esri World Imagery
   - https://www.arcgis.com/home/item.html?id=10df2279f9684e4a9f6a7f08febac2a9
   - Podlega umowie licencyjnej Esri (Esri Master License Agreement). Nie potwierdzono, że obejmuje ona użycie w tej aplikacji.

6. TopPlusOpen (BKG, Niemcy)
   - https://gdz.bkg.bund.de/
   - dl-de/by-2-0: https://www.govdata.de/dl-de/by-2-0

7. Tracestrack Topo, tylko w wersjach skonfigurowanych z kluczem Tracestrack
   - https://tracestrack.com/en/terms/

8. MapTiler Satellite, tylko w wersjach skonfigurowanych z kluczem MapTiler
   - https://www.maptiler.com/copyright/

9. Open Waters: Seamap, nie do nawigacji
   - https://openwaters.io/charts/seamap/
   - Mapa podkładowa i dane wysokości pochodzą z https://tiles.versatiles.org i Mapterhorn.

Krajowe i regionalne:

1. Australia, Nowa Południowa Walia: NSW topo (NSW Spatial Services)
   - https://www.spatial.nsw.gov.au/
   - CC BY 4.0, odczytane w zarchiwizowanej kopii warunków usługi

2. Austria: mapa i zdjęcia lotnicze basemap.at
   - https://basemap.at/
   - CC BY 4.0

3. Czechy: mapa i zdjęcia lotnicze ČÚZK
   - https://www.cuzk.gov.cz/
   - CC BY 4.0

4. Francja: Plan IGN, zdjęcia lotnicze IGN i IGN topo 1950 (IGN Géoplateforme)
   - https://geoservices.ign.fr/
   - Mapa z 1950 roku jest objęta licencją Licence Ouverte.

5. Niemcy, Bawaria: mapa topograficzna i zdjęcia lotnicze (Bayerische Vermessungsverwaltung)
   - https://geodaten.bayern.de/
   - Mapa korzysta też z danych GeoBasis-DE / BKG, zmienionych; zdjęcia lotnicze korzystają też z danych Copernicus Sentinel-2 z 2018 roku, przetworzonych przez BKG.
   - CC BY 4.0

6. Włochy, Piemont: mapa BDTRE (Regione Piemonte)
   - https://www.geoportale.piemonte.it/
   - CC BY 4.0, odczytane w opisie jednego z wydań tej samej serii map

7. Włochy, Tyrol Południowy: mapa podstawowa (Autonomiczna Prowincja Bolzano)
   - https://geoportal.buergernetz.bz.it/
   - CC0

8. Japonia: mapa i zdjęcia lotnicze GSI (Geospatial Information Authority of Japan)
   - https://maps.gsi.go.jp/development/ichiran.html
   - Można używać bezpłatnie w aplikacjach z podaniem tego źródła

9. Norwegia: Kartverket topo
   - https://www.kartverket.no/en/api-and-data/terms-of-use
   - CC BY 4.0

10. Hiszpania: mapa MTN IGN i zdjęcia lotnicze PNOA (Instituto Geográfico Nacional)
   - https://www.ign.es/
   - CC BY 4.0

11. Hiszpania, Katalonia: ICGC topo (Institut Cartogràfic i Geològic de Catalunya)
   - https://www.icgc.cat/
   - CC BY 4.0

12. Szwajcaria: mapy swisstopo, mapa 1:10 000, mapa zimowa i SWISSIMAGE
   - https://www.swisstopo.admin.ch/en/terms-of-use-free-geodata-and-geoservices
   - Bezpłatne użycie z podaniem źródła

13. Stany Zjednoczone: USGS Topo i zdjęcia USGS (The National Map)
   - https://www.usgs.gov/the-national-map-data-delivery

## 9) Opcjonalne nakładki mapy (przegląd 2026-12-23)

Wyłączone, dopóki ich nie włączysz. Ładują się online, także na mapie offline.

1. Szlaki piesze i trasy zimowe: Waymarked Trails
   - https://waymarkedtrails.org/
   - CC BY-SA 3.0; dane OpenStreetMap

2. Stoki narciarskie: OpenSnowMap
   - https://www.opensnowmap.org/
   - Kafelki CC BY-SA 2.0; dane OpenStreetMap

3. Ślady GPS: publiczne ślady przesłane do OpenStreetMap
   - https://www.openstreetmap.org/traces

4. Parki i rezerwaty
   - Francja: IGN Géoplateforme i PatriNat (OFB, MNHN), https://www.patrinat.fr/
   - Szwajcaria: Federalny Urząd Środowiska (FOEN) i swisstopo, https://www.bafu.admin.ch/
     Swobodne użycie z podaniem źródła: https://opendata.swiss/terms-of-use#terms_open
     Warunki usługi: https://www.geo.admin.ch/en/general-terms-of-use-fsdi
   - Bawaria: Datenquelle: Bayerisches Landesamt für Umwelt, www.lfu.bayern.de, CC BY 4.0
   - Norwegia: zawiera dane na norweskiej licencji otwartych danych publicznych (NLOD), udostępnione przez Norweską Agencję Środowiska (Miljødirektoratet), https://www.miljodirektoratet.no/
     Licencja: https://data.norge.no/nlod/en/2.0
   - Obszary rysują same usługi; nie są to granice prawne. Na obszarze bez koloru też mogą obowiązywać zasady.

5. Strefy ciszy dla zwierząt
   - Szwajcaria: Federalny Urząd Środowiska (FOEN) i swisstopo, tak jak w przypadku parków
   - Tyrol: Land Tirol (tiris), „Wald und Wildschutzzonen”, CC0 1.0. GlanceMap rysuje opublikowane kształty. Są to zalecenia na okres od 1 grudnia do 15 kwietnia i obejmują części Tyrolu.
     https://data-tiris.opendata.arcgis.com/

6. Znaki nawigacyjne: OpenSeaMap, nie do nawigacji
   - https://tiles.openseamap.org/seamark/
   - Kafelki CC BY-SA 2.0, dane ODbL: https://www.openseamap.org/index.php?id=faq&L=1
   - Nie znaleziono opublikowanych warunków korzystania z serwera kafelków w aplikacji.

7. Radar opadów w USA (bez Alaski i Hawajów): odbiciowość podstawowa MRMS z NOAA/NWS
   - https://opengeo.ncep.noaa.gov/geoserver/index.html
   - Informacje NWS należą do domeny publicznej, o ile nie zaznaczono inaczej:
     https://www.weather.gov/disclaimer

8. Radar opadów w Europie: EUMETNET OPERA, udostępniany przez EUMETSAT
   - https://www.eumetnet.eu/
   - CC BY 4.0

9. Błyskawice nad Europą i Afryką: EUMETSAT, detektor błyskawic Meteosat trzeciej generacji, skumulowany obszar błysków
   - https://view.eumetsat.int/
   - CC BY 4.0 (polityka danych EUMETSAT z 25 listopada 2025 r., artykuły 4 i 5). Źródło na mapie podano słowami artykułu 6: „EUMETSAT Meteosat product” i rok.

10. Pokrywa śnieżna i punkty ciepła: NASA GIBS, wskaźnik śniegu (NOAA-20 i NOAA-21) oraz anomalie termiczne (NOAA-20) VIIRS
   - https://nasa-gibs.github.io/gibs-api-docs/ prosi o podanie źródła. GlanceMap podaje na mapie „NASA GIBS / ESDIS”, a pełne nazwy w szczegółach.
   - https://www.earthdata.nasa.gov/data/near-real-time-data/about-lance/disclaimer

- Radar opadów, błyskawice, pokrywa śnieżna i punkty ciepła mogą być opóźnione lub niepełne: pusta mapa nie oznacza, że jest sucho, bez śniegu lub bezpiecznie, pokrywa śnieżna nie jest informacją o lawinach, pokazane błyskawice to błyski w chmurach, a nie ostrzeżenie, a punkty ciepła nie są ani granicami pożaru, ani alarmem.

## 10) Szlaki i miejsca aktywności z OpenStreetMap (przegląd 2026-12-23)

1. Znajdź szlaki: Waymarked Trails
   - https://hiking.waymarkedtrails.org/
   - Dane OpenStreetMap
   - Nie znaleziono opublikowanych warunków korzystania z tej usługi w aplikacji.

2. Znajdź szlaki w Szwajcarii i Liechtensteinie: „Wanderland Schweiz” serwisu SchweizMobil
   - https://schweizmobil.ch/en/hiking-in-switzerland
   - Dane: Federalny Urząd Dróg FEDRO, SchweizMobil i kantony, warstwa `ch.astra.wanderland` z https://api3.geo.admin.ch/
   - Wysokości wzdłuż trasy: usługa profili swisstopo na tym samym serwerze
   - Swobodne użycie, źródło musi być podane: https://opendata.swiss/en/terms-of-use
   - Usługa prosi o rozsądne korzystanie: jedno żądanie na przeszukiwany obszar, bez masowego pobierania.

3. Znajdź szlaki w Bawarii: „Wanderwege”, opcjonalne pobieranie
   - https://geodaten.bayern.de/opengeodata/OpenDataDetail.html?pn=bvv_wanderwege
   - Źródło: „Bayerische Vermessungsverwaltung – www.geodaten.bayern.de”
   - CC BY 4.0: https://creativecommons.org/licenses/by/4.0/
   - Zmienione przez aplikację: sieci szlaków są pomijane, odcinki szlaku są łączone, a jego linia jest upraszczana o najwyżej 4 m.
   - Obrys Bawarii, który decyduje, gdzie pobieranie jest proponowane, uproszczono z Natural Earth, domena publiczna: https://www.naturalearthdata.com/

4. Rejony wspinaczkowe oraz startowiska i lądowiska do swobodnego latania
   - Importowane z OpenStreetMap przez wymienione wyżej Overpass API, tylko dla wybranego obszaru.

- Szlak albo miejsce wspinaczki lub latania na mapie nie oznacza, że dostęp, wspinaczka lub latanie są tam dozwolone.

## 11) Pogoda, routing online i śledzenie na żywo (przegląd 2026-12-23)

1. Prognozy pogody Open-Meteo
   - https://open-meteo.com/en/terms
   - Bezpłatna usługa jest przeznaczona do użytku niekomercyjnego.

2. Routing online BRouter, wyłączony, dopóki go nie włączysz
   - https://brouter.de/brouter/

3. Śledzenie na żywo Arkluz, tylko gdy z niego korzystasz
   - https://arkluz.com/

## 12) Informacja o przejrzystości

- Te źródła są niezależne od GlanceMap.
- Dostępność i jakość plików, ciągłość działania usług oraz warunki prawne zależą od poszczególnych dostawców.
- Użytkownik pozostaje odpowiedzialny za prawa do dalszego rozpowszechniania plików pobranych z zewnątrz.
