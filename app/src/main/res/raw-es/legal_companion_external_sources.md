# Fuentes externas de la app del teléfono

Última revisión: 2026-03-20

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

## 2) Acceso directo a sitio GPX

1. VisuGPX
   - https://www.visugpx.com/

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

- WorldWind Kotlin 2.1.1 (Apache-2.0) realiza el renderizado en el dispositivo; consulta los avisos de terceros. No se usan los servicios de imágenes y elevación predeterminados de WorldWind.
- Mapas sin conexión: las imágenes proceden del mapa y tema locales seleccionados y la elevación, de archivos locales. Estos mapas nunca usan elevación en línea.
- Mapas ráster en línea: las teselas se solicitan directamente al proveedor elegido, cuya atribución permanece visible. Los proveedores de estilos vectoriales no son compatibles con 3D.
- Si se activa con un mapa en línea, la elevación en línea usa teselas Terrarium de Mapterhorn de `tiles.mapterhorn.com`.
  Atribución: https://mapterhorn.com/attribution
- Las rutas visibles y la última ubicación se representan localmente y no se envían a un servicio de renderizado o seguimiento. Como en los demás mapas en línea, las solicitudes de teselas revelan el área visualizada.

## 8) Nota de transparencia

- Estas fuentes son externas a GlanceMap.
- Cada proveedor controla la disponibilidad y calidad de los archivos, la disponibilidad del servicio y sus condiciones legales.
- El usuario sigue siendo responsable de los derechos de redistribución de los archivos descargados externamente.
