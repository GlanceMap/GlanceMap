# Companion External Sources

Last reviewed: 2026-03-20

This file lists third-party websites and APIs used by the companion app for downloads, imports, search and online maps.

## 1) Map download websites (opened in browser)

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

## 2) GPX website shortcut

1. VisuGPX
   - https://www.visugpx.com/

## 3) Refuge/POI APIs used directly by companion

1. Refuges.info bbox API
   - https://www.refuges.info/api/bbox

2. Refuges.info polygons API
   - https://www.refuges.info/api/polygones

3. Overpass API interpreter
   - https://overpass-api.de/api/interpreter

## 4) Routing data downloads

1. BRouter routing segments
   - https://brouter.de/brouter/segments4/

## 5) DEM elevation data

1. Mapterhorn terrain tiles: offline elevation files are built from them, and online elevation reads them
   - https://tiles.mapterhorn.com/
   - Sources and licences: https://mapterhorn.com/attribution
   - https://download.mapterhorn.com/attribution.json

2. Earlier downloads, still read while present: Mapsforge DEM3 and Mapzen Terrain Tiles / AWS Skadi
   - https://download.mapsforge.org/maps/dem/ReadMe.md
   - https://www.mapzen.com/rights/

## 6) Place and address search (reviewed 2026-10-17)

1. Photon / OpenStreetMap worldwide place search
   - https://photon.komoot.io/api/
   - https://www.openstreetmap.org/copyright

2. IGN Géoplateforme / Base Adresse Nationale French postal addresses
   - https://data.geopf.fr/geocodage/search
   - https://adresse.data.gouv.fr/outils/api-doc/adresse
   - BAN data: Licence Ouverte 2.0; IGN/BAN attribution is shown with results.
   - Eligible French addresses use IGN first; unmatched requests fall back to Photon.
   - Both services are disabled by the companion's Online search switch.

## 7) Optional 3D terrain view (reviewed 2026-11-01)

- Rendered on the device by WorldWind Kotlin 2.1.1 (Apache-2.0); see the third-party notices.
  WorldWind's default imagery and elevation services are not used.
- Offline maps: imagery comes from the selected local map and theme, and elevation from
  local elevation files. Offline maps never use network elevation.
- Online raster maps: tiles are requested directly from the selected provider, whose
  attribution stays visible. Vector-style providers are not supported in 3D.
- Online elevation, when enabled with an online map, uses Mapterhorn Terrarium tiles from
  `tiles.mapterhorn.com`.
  Attribution: https://mapterhorn.com/attribution
- Visible tracks and the last location fix are rendered locally. They are not submitted
  to a route-rendering or tracking service. Map tile requests disclose the viewed area,
  like the app's other online maps.

## 8) Nautical maps and OpenStreetMap activity places (reviewed 2026-12-17)

1. OpenSeaMap sea marks, an optional online overlay
   - https://tiles.openseamap.org/seamark/
   - Chart tiles CC BY-SA 2.0, data ODbL: https://www.openseamap.org/index.php?id=faq&L=1
   - No published terms for using the tile server in an app were found.

2. Open Waters: Seamap, an optional online map
   - https://openwaters.io/charts/seamap/
   - Its base map and elevation come from https://tiles.versatiles.org and Mapterhorn.

3. Climbing areas and free-flying takeoffs and landings
   - Imported from OpenStreetMap through the Overpass API above, for the chosen area only.

- Neither nautical map is for navigation. A mapped climbing or flying place does not
  mean that access, climbing or flying is allowed.

## 9) Optional live map overlays (reviewed 2026-12-17)

1. Rain radar: NOAA/NWS MRMS base reflectivity for the mainland US
   - https://opengeo.ncep.noaa.gov/geoserver/index.html
   - NWS information is in the public domain unless noted otherwise:
     https://www.weather.gov/disclaimer

2. Heat hotspots: NASA GIBS, VIIRS NOAA-20 thermal anomalies
   - https://nasa-gibs.github.io/gibs-api-docs/ asks for an acknowledgement.
     GlanceMap credits "NASA GIBS / ESDIS" on the map, with the full names in the details.
   - https://www.earthdata.nasa.gov/data/near-real-time-data/about-lance/disclaimer

- Both are optional and online only. They can be late or incomplete: an empty map does not
  mean dry or safe, and hotspots are neither fire perimeters nor an alert.

## 10) Transparency note

- These sources are external to GlanceMap.
- File availability, file quality, service uptime, and legal terms are controlled by each provider.
- The user remains responsible for redistribution rights of externally downloaded files.
