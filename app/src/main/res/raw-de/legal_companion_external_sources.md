# Externe Quellen der Begleit-App

Zuletzt geprüft: 2026-12-23

Diese Datei führt Websites und APIs Dritter auf, die die Begleit-App für Downloads, Importe, Suche und Onlinekarten verwendet.

## 1) Karten-Downloadseiten (im Browser geöffnet)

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

## 2) Verknüpfungen zu GPX-Websites (im Browser geöffnet)

1. gpx.studio
   - https://gpx.studio/

2. Trackbook
   - https://trackbook.com/

## 3) Von der Begleit-App direkt genutzte Hütten-/POI-APIs

1. Refuges.info-bbox-API
   - https://www.refuges.info/api/bbox

2. Refuges.info-Polygon-API
   - https://www.refuges.info/api/polygones

3. Overpass-API-Interpreter
   - https://overpass-api.de/api/interpreter

## 4) Routendaten-Downloads

1. BRouter-Routensegmente
   - https://brouter.de/brouter/segments4/

## 5) DEM-Höhendaten

1. Mapterhorn-Geländekacheln: Offline-Höhendateien werden daraus erstellt, Online-Höhendaten lesen sie
   - https://tiles.mapterhorn.com/
   - Quellen und Lizenzen: https://mapterhorn.com/attribution
   - https://download.mapterhorn.com/attribution.json

2. Frühere Downloads, solange vorhanden weiter gelesen: Mapsforge DEM3 und Mapzen Terrain Tiles / AWS Skadi
   - https://download.mapsforge.org/maps/dem/ReadMe.md
   - https://www.mapzen.com/rights/

## 6) Orts- und Adresssuche (geprüft am 2026-10-17)

1. Weltweite Ortssuche mit Photon / OpenStreetMap
   - https://photon.komoot.io/api/
   - https://www.openstreetmap.org/copyright

2. Französische Postadressen über IGN Géoplateforme / Base Adresse Nationale
   - https://data.geopf.fr/geocodage/search
   - https://adresse.data.gouv.fr/outils/api-doc/adresse
   - BAN-Daten: Licence Ouverte 2.0; die IGN/BAN-Nennung erscheint bei den Ergebnissen.
   - Geeignete französische Adressen werden zuerst bei IGN gesucht; ohne Treffer dient Photon als Rückfall.
   - Der Schalter für die Onlinesuche in der Begleit-App deaktiviert beide Dienste.

## 7) Optionale 3D-Geländeansicht (geprüft am 2026-11-01)

- Die Darstellung erfolgt auf dem Gerät durch WorldWind Kotlin 2.2.1 (Apache-2.0); siehe Hinweise zu Drittanbietern. Die voreingestellten Bild- und Höhendienste von WorldWind werden nicht verwendet.
- Offlinekarten: Die Kartendarstellung stammt aus der gewählten lokalen Karte und dem Thema, die Höhe aus lokalen Höhendateien. Offlinekarten verwenden niemals Online-Höhendaten.
- Online-Rasterkarten: Kacheln werden direkt beim gewählten Anbieter angefordert, dessen Nennung sichtbar bleibt. Vektorbasierte Anbieter werden in 3D nicht unterstützt.
- Online-Höhendaten verwenden, falls bei einer Onlinekarte aktiviert, Mapterhorn-Terrarium-Kacheln von `tiles.mapterhorn.com`.
  Quellenangabe: https://mapterhorn.com/attribution
- Sichtbare Tracks und die letzte Position werden lokal dargestellt und nicht an einen Darstellungs- oder Trackingdienst gesendet. Kachelanfragen geben wie bei anderen Onlinekarten den angezeigten Bereich preis.

## 8) Onlinekarten (geprüft am 2026-12-23)

Jede Karte zeigt ihre eigene Quellenangabe. Die Kacheln einer Karte werden bei ihrem Anbieter angefordert, wenn die Karte angezeigt, verglichen oder in der Bibliothek als Vorschau gezeigt wird.

Weltweit:

1. OpenTopoMap (die voreingestellte Onlinekarte)
   - https://opentopomap.org/about
   - CC BY-SA; Daten von OpenStreetMap und SRTM

2. OpenStreetMap-Standardkarte
   - https://www.openstreetmap.org/copyright
   - Nutzungsregeln für Kacheln: https://operations.osmfoundation.org/policies/tiles/
   - Die App enthält außerdem grobe Umrisse der Regionen mit eigener Karte, vereinfacht aus OpenStreetMap (© OpenStreetMap-Mitwirkende, ODbL)

3. OpenFreeMap, auch vom Overlay „Namen“ verwendet
   - https://openfreemap.org/
   - Daten von OpenMapTiles und OpenStreetMap

4. CyclOSM
   - https://www.cyclosm.org/
   - Kacheln gehostet von OpenStreetMap France; Daten von OpenStreetMap

5. Esri World Imagery
   - https://www.arcgis.com/home/item.html?id=10df2279f9684e4a9f6a7f08febac2a9
   - Unterliegt dem Esri Master License Agreement. Ob es die Nutzung in dieser App abdeckt, ist nicht bestätigt.

6. TopPlusOpen (BKG, Deutschland)
   - https://gdz.bkg.bund.de/
   - dl-de/by-2-0: https://www.govdata.de/dl-de/by-2-0

7. Tracestrack Topo, nur in Versionen mit eingerichtetem Tracestrack-Schlüssel
   - https://tracestrack.com/en/terms/

8. MapTiler Satellite, nur in Versionen mit eingerichtetem MapTiler-Schlüssel
   - https://www.maptiler.com/copyright/

9. Open Waters: Seamap, nicht zur Navigation
   - https://openwaters.io/charts/seamap/
   - Grundkarte und Höhendaten stammen von https://tiles.versatiles.org und Mapterhorn.

National und regional:

1. Australien, New South Wales: NSW topo (NSW Spatial Services)
   - https://www.spatial.nsw.gov.au/
   - CC BY 4.0, gelesen in einer archivierten Kopie der Nutzungsbedingungen

2. Österreich: Karte und Luftbilder von basemap.at
   - https://basemap.at/
   - CC BY 4.0

3. Tschechien: Karte und Luftbilder des ČÚZK
   - https://www.cuzk.gov.cz/
   - CC BY 4.0

4. Frankreich: Plan IGN, Luftbilder des IGN und IGN topo 1950 (IGN Géoplateforme)
   - https://geoservices.ign.fr/
   - Die Karte von 1950 steht unter der Licence Ouverte.

5. Deutschland, Bayern: topografische Karte und Luftbilder (Bayerische Vermessungsverwaltung)
   - https://geodaten.bayern.de/
   - Die Karte verwendet auch Daten von GeoBasis-DE / BKG, verändert; die Luftbilder verwenden auch Copernicus-Sentinel-2-Daten 2018, verarbeitet durch das BKG.
   - CC BY 4.0

6. Italien, Piemont: BDTRE-Karte (Regione Piemonte)
   - https://www.geoportale.piemonte.it/
   - CC BY 4.0, gelesen im Eintrag einer Ausgabe derselben Kartenreihe

7. Italien, Südtirol: Grundkarte (Autonome Provinz Bozen)
   - https://geoportal.buergernetz.bz.it/
   - CC0

8. Japan: Karte und Luftbilder der GSI (Geospatial Information Authority of Japan)
   - https://maps.gsi.go.jp/development/ichiran.html
   - Mit dieser Quellenangabe in Apps frei nutzbar

9. Norwegen: Kartverket topo
   - https://www.kartverket.no/en/api-and-data/terms-of-use
   - CC BY 4.0

10. Spanien: MTN-Karte des IGN und PNOA-Luftbilder (Instituto Geográfico Nacional)
   - https://www.ign.es/
   - CC BY 4.0

11. Spanien, Katalonien: ICGC topo (Institut Cartogràfic i Geològic de Catalunya)
   - https://www.icgc.cat/
   - CC BY 4.0

12. Schweiz: swisstopo-Karten, Karte 1:10 000, Winterkarte und SWISSIMAGE
   - https://www.swisstopo.admin.ch/en/terms-of-use-free-geodata-and-geoservices
   - Freie Nutzung mit Angabe der Quelle

13. Vereinigte Staaten: USGS Topo und USGS-Luftbilder (The National Map)
   - https://www.usgs.gov/the-national-map-data-delivery

## 9) Optionale Karten-Overlays (geprüft am 2026-12-23)

Ausgeschaltet, bis du sie einschaltest. Sie werden online geladen, auch über einer Offlinekarte.

1. Wanderrouten und Winterrouten: Waymarked Trails
   - https://waymarkedtrails.org/
   - CC BY-SA 3.0; Daten von OpenStreetMap

2. Skipisten: OpenSnowMap
   - https://www.opensnowmap.org/
   - Kacheln CC BY-SA 2.0; Daten von OpenStreetMap

3. GPS-Spuren: öffentliche Spuren, die bei OpenStreetMap hochgeladen wurden
   - https://www.openstreetmap.org/traces

4. Parks und Reservate
   - Frankreich: IGN Géoplateforme und PatriNat (OFB, MNHN), https://www.patrinat.fr/
   - Schweiz: Bundesamt für Umwelt (BAFU) und swisstopo, https://www.bafu.admin.ch/
     Freie Nutzung mit Angabe der Quelle: https://opendata.swiss/terms-of-use#terms_open
     Nutzungsbedingungen des Dienstes: https://www.geo.admin.ch/en/general-terms-of-use-fsdi
   - Bayern: Datenquelle: Bayerisches Landesamt für Umwelt, www.lfu.bayern.de, CC BY 4.0
   - Norwegen: enthält Daten unter der norwegischen Lizenz für offene Behördendaten (NLOD), bereitgestellt von der norwegischen Umweltbehörde (Miljødirektoratet), https://www.miljodirektoratet.no/
     Lizenz: https://data.norge.no/nlod/en/2.0
   - Die Dienste zeichnen die Gebiete; das sind nicht die rechtlichen Grenzen. Auch in einem Gebiet ohne Farbe können Regeln gelten.

5. Wildruhezonen
   - Schweiz: Bundesamt für Umwelt (BAFU) und swisstopo, wie bei den Parks
   - Tirol: Land Tirol (tiris), „Wald und Wildschutzzonen“, CC0 1.0. GlanceMap zeichnet die veröffentlichten Flächen. Es sind Empfehlungen für den 1. Dezember bis 15. April, die Teile Tirols abdecken.
     https://data-tiris.opendata.arcgis.com/

6. Seezeichen: OpenSeaMap, nicht zur Navigation
   - https://tiles.openseamap.org/seamark/
   - Kacheln CC BY-SA 2.0, Daten ODbL: https://www.openseamap.org/index.php?id=faq&L=1
   - Es wurden keine veröffentlichten Bedingungen für die Nutzung des Kachelservers in einer App gefunden.

7. Regenradar in den USA (ohne Alaska und Hawaii): NOAA/NWS MRMS, Basisreflektivität
   - https://opengeo.ncep.noaa.gov/geoserver/index.html
   - Informationen des NWS sind gemeinfrei, sofern nicht anders angegeben:
     https://www.weather.gov/disclaimer

8. Regenradar in Europa: EUMETNET OPERA, bereitgestellt von EUMETSAT
   - https://www.eumetnet.eu/
   - CC BY 4.0

9. Blitze über Europa und Afrika: EUMETSAT, Lightning Imager der dritten Meteosat-Generation, akkumulierte Blitzfläche
   - https://view.eumetsat.int/
   - CC BY 4.0 (EUMETSAT-Datenrichtlinie vom 25. November 2025, Artikel 4 und 5). Auf der Karte mit den Worten aus Artikel 6 angegeben: „EUMETSAT Meteosat product“ und das Jahr.

10. Schneedecke und Hitzepunkte: NASA GIBS, Schneeindex (NOAA-20 und NOAA-21) und thermische Anomalien (NOAA-20) von VIIRS
   - https://nasa-gibs.github.io/gibs-api-docs/ bittet um eine Quellenangabe. GlanceMap nennt „NASA GIBS / ESDIS“ auf der Karte, mit den vollständigen Namen in den Details.
   - https://www.earthdata.nasa.gov/data/near-real-time-data/about-lance/disclaimer

- Regenradar, Blitze, Schneedecke und Hitzepunkte können verspätet oder unvollständig sein: Eine leere Karte heißt nicht, dass es trocken, schneefrei oder sicher ist, die Schneedecke ist keine Lawineninformation, die gezeigten Blitze sind Blitze in Wolken und keine Warnung, und Hitzepunkte sind weder Brandgrenzen noch ein Alarm.

## 10) Wanderwege und OpenStreetMap-Orte für Aktivitäten (geprüft am 2026-12-23)

1. Wanderwege finden: Waymarked Trails
   - https://hiking.waymarkedtrails.org/
   - Daten von OpenStreetMap
   - Es wurden keine veröffentlichten Bedingungen für die Nutzung des Dienstes in einer App gefunden.

2. Wanderwege finden in der Schweiz und in Liechtenstein: „Wanderland Schweiz“ von SchweizMobil
   - https://schweizmobil.ch/en/hiking-in-switzerland
   - Daten: Bundesamt für Strassen ASTRA, SchweizMobil und die Kantone, Ebene `ch.astra.wanderland` von https://api3.geo.admin.ch/
   - Höhen entlang einer Route: Profildienst von swisstopo auf demselben Server
   - Freie Nutzung, die Quelle muss genannt werden: https://opendata.swiss/en/terms-of-use
   - Der Dienst bittet um faire Nutzung: eine Anfrage pro gesuchtem Gebiet, keine Massendownloads.

3. Wanderwege finden in Bayern: „Wanderwege“, ein optionaler Download
   - https://geodaten.bayern.de/opengeodata/OpenDataDetail.html?pn=bvv_wanderwege
   - Quellenangabe: „Bayerische Vermessungsverwaltung – www.geodaten.bayern.de“
   - CC BY 4.0: https://creativecommons.org/licenses/by/4.0/
   - Von der App verändert: Wegenetze werden weggelassen, die Teile eines Weges verbunden und seine Linie um höchstens 4 m vereinfacht.
   - Der Umriss Bayerns, der bestimmt, wo der Download angeboten wird, ist aus Natural Earth vereinfacht, gemeinfrei: https://www.naturalearthdata.com/

4. Klettergebiete sowie Start- und Landeplätze zum Gleitschirm- und Drachenfliegen
   - Aus OpenStreetMap über die oben genannte Overpass-API importiert, nur für das gewählte Gebiet.

- Ein eingetragener Weg, Kletter- oder Flugplatz bedeutet nicht, dass Zugang, Klettern oder Fliegen erlaubt sind.

## 11) Wetter, Online-Routing und Live-Tracking (geprüft am 2026-12-23)

1. Wettervorhersagen von Open-Meteo
   - https://open-meteo.com/en/terms
   - Der kostenlose Dienst ist für nichtkommerzielle Nutzung bestimmt.

2. BRouter-Online-Routing, ausgeschaltet, bis du es einschaltest
   - https://brouter.de/brouter/

3. Arkluz-Live-Tracking, nur wenn du es nutzt
   - https://arkluz.com/

## 12) Transparenzhinweis

- Diese Quellen gehören nicht zu GlanceMap.
- Jeder Anbieter bestimmt Dateiverfügbarkeit, Dateiqualität, Dienstverfügbarkeit und rechtliche Bedingungen.
- Der Nutzer bleibt für die Weiterverteilungsrechte extern heruntergeladener Dateien verantwortlich.
