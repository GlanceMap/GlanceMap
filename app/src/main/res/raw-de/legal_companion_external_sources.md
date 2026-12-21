# Externe Quellen der Begleit-App

Zuletzt geprüft: 2026-03-20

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

## 2) Verknüpfung zur GPX-Website

1. VisuGPX
   - https://www.visugpx.com/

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

- Die Darstellung erfolgt auf dem Gerät durch WorldWind Kotlin 2.1.1 (Apache-2.0); siehe Hinweise zu Drittanbietern. Die voreingestellten Bild- und Höhendienste von WorldWind werden nicht verwendet.
- Offlinekarten: Die Kartendarstellung stammt aus der gewählten lokalen Karte und dem Thema, die Höhe aus lokalen Höhendateien. Offlinekarten verwenden niemals Online-Höhendaten.
- Online-Rasterkarten: Kacheln werden direkt beim gewählten Anbieter angefordert, dessen Nennung sichtbar bleibt. Vektorbasierte Anbieter werden in 3D nicht unterstützt.
- Online-Höhendaten verwenden, falls bei einer Onlinekarte aktiviert, Mapterhorn-Terrarium-Kacheln von `tiles.mapterhorn.com`.
  Quellenangabe: https://mapterhorn.com/attribution
- Sichtbare Tracks und die letzte Position werden lokal dargestellt und nicht an einen Darstellungs- oder Trackingdienst gesendet. Kachelanfragen geben wie bei anderen Onlinekarten den angezeigten Bereich preis.

## 8) Transparenzhinweis

- Diese Quellen gehören nicht zu GlanceMap.
- Jeder Anbieter bestimmt Dateiverfügbarkeit, Dateiqualität, Dienstverfügbarkeit und rechtliche Bedingungen.
- Der Nutzer bleibt für die Weiterverteilungsrechte extern heruntergeladener Dateien verantwortlich.
