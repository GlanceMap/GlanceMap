# Fonti esterne dell'app companion

Ultima revisione: 2026-03-20

Questo file elenca siti web e API di terzi usati dall'app companion per download, importazioni, ricerca e mappe online.

## 1) Siti per scaricare mappe (aperti nel browser)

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

## 2) Scorciatoia sito GPX

1. VisuGPX
   - https://www.visugpx.com/

## 3) API rifugi/POI usate direttamente dall'app companion

1. API bbox di Refuges.info
   - https://www.refuges.info/api/bbox

2. API poligoni di Refuges.info
   - https://www.refuges.info/api/polygones

3. Interprete Overpass API
   - https://overpass-api.de/api/interpreter

## 4) Download dati percorsi

1. Segmenti percorsi BRouter
   - https://brouter.de/brouter/segments4/

## 5) Dati altimetrici DEM

1. Tessere del terreno Mapterhorn: i file altimetrici offline sono creati da esse e l’altimetria online le legge
   - https://tiles.mapterhorn.com/
   - Fonti e licenze: https://mapterhorn.com/attribution
   - https://download.mapterhorn.com/attribution.json

2. Download precedenti, ancora letti se presenti: Mapsforge DEM3 e Mapzen Terrain Tiles / AWS Skadi
   - https://download.mapsforge.org/maps/dem/ReadMe.md
   - https://www.mapzen.com/rights/

## 6) Ricerca di luoghi e indirizzi (verificato il 2026-10-17)

1. Ricerca mondiale di luoghi con Photon / OpenStreetMap
   - https://photon.komoot.io/api/
   - https://www.openstreetmap.org/copyright

2. Indirizzi postali francesi IGN Géoplateforme / Base Adresse Nationale
   - https://data.geopf.fr/geocodage/search
   - https://adresse.data.gouv.fr/outils/api-doc/adresse
   - Dati BAN: Licence Ouverte 2.0; l'attribuzione IGN/BAN compare nei risultati.
   - Gli indirizzi francesi idonei usano prima IGN; senza risultati si usa Photon.
   - L'interruttore della ricerca online nell'app companion disattiva entrambi i servizi.

## 7) Vista terreno 3D opzionale (verificato il 2026-11-01)

- Il rendering avviene sul dispositivo tramite WorldWind Kotlin 2.1.1 (Apache-2.0); vedi le note di terzi. I servizi predefiniti di immagini e altimetria di WorldWind non vengono usati.
- Mappe offline: le immagini provengono dalla mappa e dal tema locali selezionati e l'altimetria da file locali. Le mappe offline non usano mai altimetria online.
- Mappe raster online: le tessere sono richieste direttamente al fornitore selezionato, la cui attribuzione rimane visibile. I fornitori con stili vettoriali non sono supportati in 3D.
- Se attivata con una mappa online, l'altimetria online usa tessere Terrarium di Mapterhorn da `tiles.mapterhorn.com`.
  Attribuzione: https://mapterhorn.com/attribution
- Le tracce visibili e l'ultima posizione sono rappresentate localmente e non sono inviate a servizi di rendering o tracciamento. Come per le altre mappe online, le richieste delle tessere rivelano l'area visualizzata.

## 8) Nota di trasparenza

- Queste fonti sono esterne a GlanceMap.
- Ogni fornitore controlla disponibilità e qualità dei file, disponibilità del servizio e condizioni legali.
- L'utente resta responsabile dei diritti di ridistribuzione dei file scaricati da fonti esterne.
