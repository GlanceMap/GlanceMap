# Companion External Sources

Last reviewed: 2026-12-23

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

## 2) GPX website shortcuts (opened in browser)

1. gpx.studio
   - https://gpx.studio/

2. Trackbook
   - https://trackbook.com/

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

- Rendered on the device by WorldWind Kotlin 2.2.1 (Apache-2.0); see the third-party notices.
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

## 8) Online maps (reviewed 2026-12-23)

Each map shows its own credit on the map. A map's tiles are requested from its provider when
the map is shown, compared or previewed in the Library.

Worldwide:

1. OpenTopoMap (the default online map)
   - https://opentopomap.org/about
   - CC BY-SA; data from OpenStreetMap and SRTM

2. OpenStreetMap standard map
   - https://www.openstreetmap.org/copyright
   - Tile usage policy: https://operations.osmfoundation.org/policies/tiles/
   - The app also contains rough outlines of the regions that have their own map, simplified from OpenStreetMap
     (© OpenStreetMap contributors, ODbL)

3. OpenFreeMap, also used by the Names overlay
   - https://openfreemap.org/
   - OpenMapTiles and OpenStreetMap data

4. CyclOSM
   - https://www.cyclosm.org/
   - Tiles hosted by OpenStreetMap France; OpenStreetMap data

5. Esri World Imagery
   - https://www.arcgis.com/home/item.html?id=10df2279f9684e4a9f6a7f08febac2a9
   - Under the Esri Master License Agreement. Whether it covers use in this app is not confirmed.

6. TopPlusOpen (BKG, Germany)
   - https://gdz.bkg.bund.de/
   - dl-de/by-2-0: https://www.govdata.de/dl-de/by-2-0

7. Tracestrack Topo, only in builds set up with a Tracestrack key
   - https://tracestrack.com/en/terms/

8. MapTiler Satellite, only in builds set up with a MapTiler key
   - https://www.maptiler.com/copyright/

9. Open Waters: Seamap, not for navigation
   - https://openwaters.io/charts/seamap/
   - Its base map and elevation come from https://tiles.versatiles.org and Mapterhorn.

National and regional:

1. Australia, New South Wales: NSW topo (NSW Spatial Services)
   - https://www.spatial.nsw.gov.au/
   - CC BY 4.0, read in an archived copy of the service terms

2. Austria: basemap.at map and aerial images
   - https://basemap.at/
   - CC BY 4.0

3. Czechia: ČÚZK map and aerial images
   - https://www.cuzk.gov.cz/
   - CC BY 4.0

4. France: Plan IGN, IGN aerial images and IGN topo 1950 (IGN Géoplateforme)
   - https://geoservices.ign.fr/
   - The 1950 map is under the Licence Ouverte.

5. Germany, Bavaria: topographic map and aerial images (Bayerische Vermessungsverwaltung)
   - https://geodaten.bayern.de/
   - The map also uses GeoBasis-DE / BKG data, changed; the aerial images also use Copernicus Sentinel-2 data 2018, processed by BKG.
   - CC BY 4.0

6. Italy, Piedmont: BDTRE map (Regione Piemonte)
   - https://www.geoportale.piemonte.it/
   - CC BY 4.0, read in the record of an edition of the same map series

7. Italy, South Tyrol: base map (Autonomous Province of Bolzano)
   - https://geoportal.buergernetz.bz.it/
   - CC0

8. Japan: GSI map and aerial images (Geospatial Information Authority of Japan)
   - https://maps.gsi.go.jp/development/ichiran.html
   - Free to use in apps with this credit

9. Norway: Kartverket topo
   - https://www.kartverket.no/en/api-and-data/terms-of-use
   - CC BY 4.0

10. Spain: IGN MTN map and PNOA aerial images (Instituto Geográfico Nacional)
   - https://www.ign.es/
   - CC BY 4.0

11. Spain, Catalonia: ICGC topo (Institut Cartogràfic i Geològic de Catalunya)
   - https://www.icgc.cat/
   - CC BY 4.0

12. Switzerland: swisstopo maps, 1:10 000 map, winter map and SWISSIMAGE
   - https://www.swisstopo.admin.ch/en/terms-of-use-free-geodata-and-geoservices
   - Free to use with a reference to the source

13. United States: USGS Topo and USGS imagery (The National Map)
   - https://www.usgs.gov/the-national-map-data-delivery

## 9) Optional map overlays (reviewed 2026-12-23)

Off until you turn them on. They load online, also over an offline map.

1. Hiking routes and winter routes: Waymarked Trails
   - https://waymarkedtrails.org/
   - CC BY-SA 3.0; OpenStreetMap data

2. Ski pistes: OpenSnowMap
   - https://www.opensnowmap.org/
   - Tiles CC BY-SA 2.0; OpenStreetMap data

3. GPS traces: public traces uploaded to OpenStreetMap
   - https://www.openstreetmap.org/traces

4. Parks and reserves
   - France: IGN Géoplateforme and PatriNat (OFB, MNHN), https://www.patrinat.fr/
   - Switzerland: Federal Office for the Environment (FOEN) and swisstopo, https://www.bafu.admin.ch/
     Open use, with the source named: https://opendata.swiss/terms-of-use#terms_open
     Service terms: https://www.geo.admin.ch/en/general-terms-of-use-fsdi
   - Bavaria: Datenquelle: Bayerisches Landesamt für Umwelt, www.lfu.bayern.de, CC BY 4.0
   - Norway: contains data under the Norwegian Licence for Open Government Data (NLOD), made available by
     the Norwegian Environment Agency (Miljødirektoratet), https://www.miljodirektoratet.no/
     Licence: https://data.norge.no/nlod/en/2.0
   - The services draw the areas; they are not the legal boundaries. An area without colour can still
     have rules.

5. Wildlife quiet zones
   - Switzerland: Federal Office for the Environment (FOEN) and swisstopo, as for the parks
   - Tyrol: Land Tirol (tiris), "Wald und Wildschutzzonen", CC0 1.0. GlanceMap draws the published
     shapes. They are recommendations for 1 December to 15 April and cover parts of Tyrol.
     https://data-tiris.opendata.arcgis.com/

6. Sea marks: OpenSeaMap, not for navigation
   - https://tiles.openseamap.org/seamark/
   - Chart tiles CC BY-SA 2.0, data ODbL: https://www.openseamap.org/index.php?id=faq&L=1
   - No published terms for using the tile server in an app were found.

7. Rain radar in the mainland US: NOAA/NWS MRMS base reflectivity
   - https://opengeo.ncep.noaa.gov/geoserver/index.html
   - NWS information is in the public domain unless noted otherwise:
     https://www.weather.gov/disclaimer

8. Rain radar in Europe: EUMETNET OPERA, served by EUMETSAT
   - https://www.eumetnet.eu/
   - CC BY 4.0

9. Lightning over Europe and Africa: EUMETSAT, Meteosat Third Generation Lightning Imager, accumulated flash area
   - https://view.eumetsat.int/
   - CC BY 4.0 (EUMETSAT Data Policy of 25 November 2025, articles 4 and 5). Credited on the map in the
     words of article 6: "EUMETSAT Meteosat product" and the year.

10. Snow cover and heat hotspots: NASA GIBS, VIIRS snow index (NOAA-20 and NOAA-21) and thermal anomalies (NOAA-20)
   - https://nasa-gibs.github.io/gibs-api-docs/ asks for an acknowledgement.
     GlanceMap credits "NASA GIBS / ESDIS" on the map, with the full names in the details.
   - https://www.earthdata.nasa.gov/data/near-real-time-data/about-lance/disclaimer

- Rain radar, lightning, snow cover and heat hotspots can be late or incomplete: an empty map does not mean dry,
  snow-free or safe, snow cover is no avalanche information, lightning shows flashes in clouds and is not a warning, and hotspots are neither fire perimeters
  nor an alert.

## 10) Trails and OpenStreetMap activity places (reviewed 2026-12-23)

1. Find trails: Waymarked Trails
   - https://hiking.waymarkedtrails.org/
   - OpenStreetMap data
   - No published terms for using its service in an app were found.

2. Find trails in Switzerland and Liechtenstein: "Wanderland Schweiz" of SchweizMobil
   - https://schweizmobil.ch/en/hiking-in-switzerland
   - Data: Federal Roads Office FEDRO, SchweizMobil and the cantons, layer `ch.astra.wanderland` of
     https://api3.geo.admin.ch/
   - Heights along a route: swisstopo's profile service on the same host
   - Open use, the source must be named: https://opendata.swiss/en/terms-of-use
   - The service asks for fair use: one request per searched area, no bulk downloads.

3. Find trails in Bavaria: "Wanderwege", an optional download
   - https://geodaten.bayern.de/opengeodata/OpenDataDetail.html?pn=bvv_wanderwege
   - Credit: "Bayerische Vermessungsverwaltung – www.geodaten.bayern.de"
   - CC BY 4.0: https://creativecommons.org/licenses/by/4.0/
   - Changed by the app: trail networks are left out, the pieces of a trail are joined, and its line is
     simplified by at most 4 m.
   - The outline of Bavaria that decides where the download is offered is simplified from Natural Earth,
     public domain: https://www.naturalearthdata.com/

4. Climbing areas and free-flying takeoffs and landings
   - Imported from OpenStreetMap through the Overpass API above, for the chosen area only.

- A mapped trail, climbing or flying place does not mean that access, climbing or flying is
  allowed.

## 11) Weather, online routing and live tracking (reviewed 2026-12-23)

1. Open-Meteo weather forecasts
   - https://open-meteo.com/en/terms
   - The free service is for non-commercial use.

2. BRouter online routing, off until you turn it on
   - https://brouter.de/brouter/

3. Arkluz live tracking, only when you use it
   - https://arkluz.com/

## 12) Transparency note

- These sources are external to GlanceMap.
- File availability, file quality, service uptime, and legal terms are controlled by each provider.
- The user remains responsible for redistribution rights of externally downloaded files.
