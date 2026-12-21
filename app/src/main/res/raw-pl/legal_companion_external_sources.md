# Źródła zewnętrzne aplikacji towarzyszącej

Ostatni przegląd: 2026-03-20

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

## 2) Skrót do strony GPX

1. VisuGPX
   - https://www.visugpx.com/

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

- Obraz jest renderowany na urządzeniu przez WorldWind Kotlin 2.1.1 (Apache-2.0); zobacz informacje o podmiotach trzecich. Domyślne usługi obrazów i wysokości WorldWind nie są używane.
- Mapy offline: obraz pochodzi z wybranej lokalnej mapy i motywu, a wysokość z plików lokalnych. Mapy offline nigdy nie używają wysokości online.
- Mapy rastrowe online: kafelki są pobierane bezpośrednio od wybranego dostawcy, którego informacja o autorstwie pozostaje widoczna. Dostawcy stylów wektorowych nie są obsługiwani w 3D.
- Wysokość online, gdy jest włączona dla mapy online, używa kafelków Terrarium Mapterhorn z `tiles.mapterhorn.com`.
  Autorstwo: https://mapterhorn.com/attribution
- Widoczne ślady i ostatnia lokalizacja są wyświetlane lokalnie i nie są wysyłane do usługi renderowania ani śledzenia. Tak jak przy innych mapach online, żądania kafelków ujawniają wyświetlany obszar.

## 8) Informacja o przejrzystości

- Te źródła są niezależne od GlanceMap.
- Dostępność i jakość plików, ciągłość działania usług oraz warunki prawne zależą od poszczególnych dostawców.
- Użytkownik pozostaje odpowiedzialny za prawa do dalszego rozpowszechniania plików pobranych z zewnątrz.
