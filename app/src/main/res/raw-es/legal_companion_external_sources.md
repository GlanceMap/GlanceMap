# Fuentes externas de la app del teléfono

Última revisión: 2026-12-23

Este archivo enumera los sitios web y API de terceros que la app del teléfono utiliza para descargas, importaciones, búsquedas y mapas en línea.

## 1) Sitios de descarga de mapas (se abren en el navegador)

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

## 2) Accesos directos a sitios GPX (se abren en el navegador)

1. gpx.studio
   - https://gpx.studio/

2. Trackbook
   - https://trackbook.com/

## 3) API de refugios y POI usadas directamente por la app del teléfono

1. API bbox de Refuges.info
   - https://www.refuges.info/api/bbox

2. API de polígonos de Refuges.info
   - https://www.refuges.info/api/polygones

3. Intérprete de Overpass API
   - https://overpass-api.de/api/interpreter

## 4) Descargas de datos de rutas

1. Segmentos de rutas de BRouter
   - https://brouter.de/brouter/segments4/

## 5) Datos de altitud DEM

1. Teselas de relieve de Mapterhorn: los archivos de altitud sin conexión se crean a partir de ellas y la altitud en línea las lee
   - https://tiles.mapterhorn.com/
   - Fuentes y licencias: https://mapterhorn.com/attribution
   - https://download.mapterhorn.com/attribution.json

2. Descargas anteriores, que se siguen leyendo mientras existan: Mapsforge DEM3 y Mapzen Terrain Tiles / AWS Skadi
   - https://download.mapsforge.org/maps/dem/ReadMe.md
   - https://www.mapzen.com/rights/

## 6) Búsqueda de lugares y direcciones (revisado el 2026-10-17)

1. Búsqueda mundial de lugares con Photon / OpenStreetMap
   - https://photon.komoot.io/api/
   - https://www.openstreetmap.org/copyright

2. Direcciones postales francesas de IGN Géoplateforme / Base Adresse Nationale
   - https://data.geopf.fr/geocodage/search
   - https://adresse.data.gouv.fr/outils/api-doc/adresse
   - Datos BAN: Licence Ouverte 2.0; la atribución IGN/BAN aparece en los resultados.
   - Las direcciones francesas aptas se buscan primero en IGN; si no hay resultado se usa Photon.
   - El interruptor de búsqueda en línea de la app del teléfono desactiva ambos servicios.

## 7) Vista opcional del terreno en 3D (revisado el 2026-11-01)

- WorldWind Kotlin 2.2.3 (Apache-2.0) realiza el renderizado en el dispositivo; consulta los avisos de terceros. No se usan los servicios de imágenes y elevación predeterminados de WorldWind.
- Mapas sin conexión: las imágenes proceden del mapa y tema locales seleccionados y la elevación, de archivos locales. Estos mapas nunca usan elevación en línea.
- Mapas ráster en línea: las teselas se solicitan directamente al proveedor elegido, cuya atribución permanece visible. Los proveedores de estilos vectoriales no son compatibles con 3D.
- Si se activa con un mapa en línea, la elevación en línea usa teselas Terrarium de Mapterhorn de `tiles.mapterhorn.com`.
  Atribución: https://mapterhorn.com/attribution
- Las rutas visibles y la última ubicación se representan localmente y no se envían a un servicio de renderizado o seguimiento. Como en los demás mapas en línea, las solicitudes de teselas revelan el área visualizada.

## 8) Mapas en línea (revisado el 2026-12-23)

Cada mapa muestra su propia atribución. Las teselas de un mapa se solicitan a su proveedor cuando el mapa se muestra, se compara o aparece en vista previa en la Biblioteca.

Todo el mundo:

1. OpenTopoMap (el mapa en línea predeterminado)
   - https://opentopomap.org/about
   - CC BY-SA; datos de OpenStreetMap y SRTM

2. Mapa estándar de OpenStreetMap
   - https://www.openstreetmap.org/copyright
   - Política de uso de teselas: https://operations.osmfoundation.org/policies/tiles/
   - La app también contiene contornos aproximados de las regiones que tienen su propio mapa, simplificados a partir de OpenStreetMap (© colaboradores de OpenStreetMap, ODbL)

3. OpenFreeMap, usado también por la capa Nombres
   - https://openfreemap.org/
   - Datos de OpenMapTiles y OpenStreetMap

4. CyclOSM
   - https://www.cyclosm.org/
   - Teselas alojadas por OpenStreetMap France; datos de OpenStreetMap

5. Esri World Imagery
   - https://www.arcgis.com/home/item.html?id=10df2279f9684e4a9f6a7f08febac2a9
   - Sujeto al acuerdo marco de licencia de Esri (Esri Master License Agreement). No está confirmado que cubra el uso en esta app.

6. TopPlusOpen (BKG, Alemania)
   - https://gdz.bkg.bund.de/
   - dl-de/by-2-0: https://www.govdata.de/dl-de/by-2-0

7. Tracestrack Topo, solo en versiones configuradas con una clave de Tracestrack
   - https://tracestrack.com/en/terms/

8. MapTiler Satellite, solo en versiones configuradas con una clave de MapTiler
   - https://www.maptiler.com/copyright/

9. Open Waters: Seamap, no usar para navegar
   - https://openwaters.io/charts/seamap/
   - Su mapa base y su elevación proceden de https://tiles.versatiles.org y de Mapterhorn.

Nacionales y regionales:

1. Australia, Nueva Gales del Sur: NSW topo (NSW Spatial Services)
   - https://www.spatial.nsw.gov.au/
   - CC BY 4.0, leído en una copia archivada de las condiciones del servicio

2. Austria: mapa e imágenes aéreas de basemap.at
   - https://basemap.at/
   - CC BY 4.0

3. Chequia: mapa e imágenes aéreas del ČÚZK
   - https://www.cuzk.gov.cz/
   - CC BY 4.0

4. Francia: Plan IGN, imágenes aéreas del IGN e IGN topo 1950 (IGN Géoplateforme)
   - https://geoservices.ign.fr/
   - El mapa de 1950 se publica bajo la Licence Ouverte.

5. Alemania, Baviera: mapa topográfico e imágenes aéreas (Bayerische Vermessungsverwaltung)
   - https://geodaten.bayern.de/
   - El mapa también usa datos de GeoBasis-DE / BKG, modificados; las imágenes aéreas también usan datos Copernicus Sentinel-2 de 2018, procesados por el BKG.
   - CC BY 4.0

6. Italia, Piamonte: mapa BDTRE (Regione Piemonte)
   - https://www.geoportale.piemonte.it/
   - CC BY 4.0, leído en la ficha de una edición de la misma serie de mapas

7. Italia, Tirol del Sur: mapa base (Provincia autónoma de Bolzano)
   - https://geoportal.buergernetz.bz.it/
   - CC0

8. Japón: mapa e imágenes aéreas de la GSI (Geospatial Information Authority of Japan)
   - https://maps.gsi.go.jp/development/ichiran.html
   - Uso libre en apps con esta atribución

9. Noruega: Kartverket topo
   - https://www.kartverket.no/en/api-and-data/terms-of-use
   - CC BY 4.0

10. España: mapa MTN del IGN e imágenes aéreas PNOA (Instituto Geográfico Nacional)
   - https://www.ign.es/
   - CC BY 4.0

11. España, Cataluña: ICGC topo (Institut Cartogràfic i Geològic de Catalunya)
   - https://www.icgc.cat/
   - CC BY 4.0

12. Suiza: mapas de swisstopo, mapa 1:10 000, mapa de invierno y SWISSIMAGE
   - https://www.swisstopo.admin.ch/en/terms-of-use-free-geodata-and-geoservices
   - Uso libre con mención de la fuente

13. Estados Unidos: USGS Topo e imágenes del USGS (The National Map)
   - https://www.usgs.gov/the-national-map-data-delivery

## 9) Capas opcionales del mapa (revisado el 2026-12-23)

Desactivadas hasta que las actives. Se cargan en línea, también sobre un mapa sin conexión.

1. Rutas de senderismo y rutas de invierno: Waymarked Trails
   - https://waymarkedtrails.org/
   - CC BY-SA 3.0; datos de OpenStreetMap

2. Pistas de esquí: OpenSnowMap
   - https://www.opensnowmap.org/
   - Teselas CC BY-SA 2.0; datos de OpenStreetMap

3. Trazas GPS: trazas públicas subidas a OpenStreetMap
   - https://www.openstreetmap.org/traces

4. Parques y reservas
   - Francia: IGN Géoplateforme y PatriNat (OFB, MNHN), https://www.patrinat.fr/
   - Suiza: Oficina Federal de Medio Ambiente (FOEN) y swisstopo, https://www.bafu.admin.ch/
     Uso libre, con mención de la fuente: https://opendata.swiss/terms-of-use#terms_open
     Condiciones del servicio: https://www.geo.admin.ch/en/general-terms-of-use-fsdi
   - Baviera: Datenquelle: Bayerisches Landesamt für Umwelt, www.lfu.bayern.de, CC BY 4.0
   - Noruega: contiene datos bajo la licencia noruega de datos públicos abiertos (NLOD), facilitados por la Agencia Noruega de Medio Ambiente (Miljødirektoratet), https://www.miljodirektoratet.no/
     Licencia: https://data.norge.no/nlod/en/2.0
   - Los servicios dibujan las zonas; no son los límites legales. Una zona sin color también puede tener normas.

5. Zonas de tranquilidad para la fauna
   - Suiza: Oficina Federal de Medio Ambiente (FOEN) y swisstopo, igual que los parques
   - Tirol: Land Tirol (tiris), «Wald und Wildschutzzonen», CC0 1.0. GlanceMap dibuja las formas publicadas. Son recomendaciones del 1 de diciembre al 15 de abril y cubren partes del Tirol.
     https://data-tiris.opendata.arcgis.com/

6. Balizas: OpenSeaMap, no usar para navegar
   - https://tiles.openseamap.org/seamark/
   - Teselas CC BY-SA 2.0, datos ODbL: https://www.openseamap.org/index.php?id=faq&L=1
   - No se encontraron condiciones publicadas para usar el servidor de teselas en una app.

7. Radar de lluvia en EE. UU. (sin Alaska ni Hawái): reflectividad base MRMS de NOAA/NWS
   - https://opengeo.ncep.noaa.gov/geoserver/index.html
   - La información del NWS es de dominio público, salvo que se indique lo contrario:
     https://www.weather.gov/disclaimer

8. Radar de lluvia en Europa: EUMETNET OPERA, ofrecido por EUMETSAT
   - https://www.eumetnet.eu/
   - CC BY 4.0

9. Rayos en Europa y África: EUMETSAT, detector de rayos de Meteosat de tercera generación, área acumulada de los destellos
   - https://view.eumetsat.int/
   - CC BY 4.0 (política de datos de EUMETSAT del 25 de noviembre de 2025, artículos 4 y 5). Se cita en el mapa con las palabras del artículo 6: «EUMETSAT Meteosat product» y el año.

10. Manto de nieve y focos de calor: NASA GIBS, índice de nieve (NOAA-20 y NOAA-21) y anomalías térmicas (NOAA-20) de VIIRS
   - https://nasa-gibs.github.io/gibs-api-docs/ pide un reconocimiento. GlanceMap cita «NASA GIBS / ESDIS» en el mapa, con los nombres completos en los detalles.
   - https://www.earthdata.nasa.gov/data/near-real-time-data/about-lance/disclaimer

- El radar de lluvia, los rayos, el manto de nieve y los focos de calor pueden llegar tarde o estar incompletos: un mapa vacío no significa que no llueva, que no haya nieve ni que sea seguro, el manto de nieve no informa sobre aludes, los rayos mostrados son destellos en las nubes y no son un aviso, y los focos no son ni perímetros de incendio ni una alerta.

## 10) Senderos y lugares de actividad de OpenStreetMap (revisado el 2026-12-23)

1. Buscar senderos: Waymarked Trails
   - https://hiking.waymarkedtrails.org/
   - Datos de OpenStreetMap
   - No se encontraron condiciones publicadas para usar su servicio en una app.

2. Buscar senderos en Suiza y Liechtenstein: «Wanderland Schweiz» de SchweizMobil
   - https://schweizmobil.ch/en/hiking-in-switzerland
   - Datos: Oficina Federal de Carreteras FEDRO, SchweizMobil y los cantones, capa `ch.astra.wanderland` de https://api3.geo.admin.ch/
   - Altitudes a lo largo de una ruta: servicio de perfiles de swisstopo en el mismo servidor
   - Uso libre, se debe citar la fuente: https://opendata.swiss/en/terms-of-use
   - El servicio pide un uso razonable: una solicitud por zona buscada, sin descargas masivas.

3. Buscar senderos en Baviera: «Wanderwege», una descarga opcional
   - https://geodaten.bayern.de/opengeodata/OpenDataDetail.html?pn=bvv_wanderwege
   - Atribución: «Bayerische Vermessungsverwaltung – www.geodaten.bayern.de»
   - CC BY 4.0: https://creativecommons.org/licenses/by/4.0/
   - Modificado por la app: se omiten las redes de senderos, se unen los tramos de un sendero y su trazado se simplifica en 4 m como máximo.
   - El contorno de Baviera que decide dónde se ofrece la descarga está simplificado a partir de Natural Earth, dominio público: https://www.naturalearthdata.com/

4. Zonas de escalada, y despegues y aterrizajes de vuelo libre
   - Importados de OpenStreetMap mediante la Overpass API indicada arriba, solo para la zona elegida.

- Que un sendero o un lugar de escalada o de vuelo figure en el mapa no significa que el acceso, la escalada o el vuelo estén permitidos.

## 11) Tiempo, enrutamiento en línea y seguimiento en directo (revisado el 2026-12-23)

1. Previsiones del tiempo de Open-Meteo
   - https://open-meteo.com/en/terms
   - El servicio gratuito es para uso no comercial.

2. Enrutamiento en línea de BRouter, desactivado hasta que lo actives
   - https://brouter.de/brouter/

3. Seguimiento en directo de Arkluz, solo cuando lo usas
   - https://arkluz.com/

## 12) Nota de transparencia

- Estas fuentes son externas a GlanceMap.
- Cada proveedor controla la disponibilidad y calidad de los archivos, la disponibilidad del servicio y sus condiciones legales.
- El usuario sigue siendo responsable de los derechos de redistribución de los archivos descargados externamente.
