# Fonti esterne dell'app companion

Ultima revisione: 2026-12-23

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

## 2) Scorciatoie a siti GPX (aperti nel browser)

1. gpx.studio
   - https://gpx.studio/

2. Trackbook
   - https://trackbook.com/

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

- Il rendering avviene sul dispositivo tramite WorldWind Kotlin 2.2.1 (Apache-2.0); vedi le note di terzi. I servizi predefiniti di immagini e altimetria di WorldWind non vengono usati.
- Mappe offline: le immagini provengono dalla mappa e dal tema locali selezionati e l'altimetria da file locali. Le mappe offline non usano mai altimetria online.
- Mappe raster online: le tessere sono richieste direttamente al fornitore selezionato, la cui attribuzione rimane visibile. I fornitori con stili vettoriali non sono supportati in 3D.
- Se attivata con una mappa online, l'altimetria online usa tessere Terrarium di Mapterhorn da `tiles.mapterhorn.com`.
  Attribuzione: https://mapterhorn.com/attribution
- Le tracce visibili e l'ultima posizione sono rappresentate localmente e non sono inviate a servizi di rendering o tracciamento. Come per le altre mappe online, le richieste delle tessere rivelano l'area visualizzata.

## 8) Mappe online (verificato il 2026-12-23)

Ogni mappa mostra la propria attribuzione. Le tessere di una mappa vengono richieste al suo fornitore quando la mappa è mostrata, confrontata o vista in anteprima nella Libreria.

Tutto il mondo:

1. OpenTopoMap (la mappa online predefinita)
   - https://opentopomap.org/about
   - CC BY-SA; dati di OpenStreetMap e SRTM

2. Mappa standard di OpenStreetMap
   - https://www.openstreetmap.org/copyright
   - Regole d'uso delle tessere: https://operations.osmfoundation.org/policies/tiles/
   - L'app contiene anche contorni approssimativi delle regioni che hanno una propria mappa, semplificati da OpenStreetMap (© collaboratori di OpenStreetMap, ODbL)

3. OpenFreeMap, usato anche dalla sovrapposizione Nomi
   - https://openfreemap.org/
   - Dati OpenMapTiles e OpenStreetMap

4. CyclOSM
   - https://www.cyclosm.org/
   - Tessere ospitate da OpenStreetMap France; dati OpenStreetMap

5. Esri World Imagery
   - https://www.arcgis.com/home/item.html?id=10df2279f9684e4a9f6a7f08febac2a9
   - Soggetto all'accordo di licenza quadro di Esri (Esri Master License Agreement). Non è confermato che copra l'uso in questa app.

6. TopPlusOpen (BKG, Germania)
   - https://gdz.bkg.bund.de/
   - dl-de/by-2-0: https://www.govdata.de/dl-de/by-2-0

7. Tracestrack Topo, solo nelle versioni configurate con una chiave Tracestrack
   - https://tracestrack.com/en/terms/

8. MapTiler Satellite, solo nelle versioni configurate con una chiave MapTiler
   - https://www.maptiler.com/copyright/

9. Open Waters: Seamap, non usare per la navigazione
   - https://openwaters.io/charts/seamap/
   - La mappa di base e l'altimetria provengono da https://tiles.versatiles.org e da Mapterhorn.

Nazionali e regionali:

1. Australia, Nuovo Galles del Sud: NSW topo (NSW Spatial Services)
   - https://www.spatial.nsw.gov.au/
   - CC BY 4.0, letto in una copia archiviata delle condizioni del servizio

2. Austria: mappa e immagini aeree di basemap.at
   - https://basemap.at/
   - CC BY 4.0

3. Cechia: mappa e immagini aeree del ČÚZK
   - https://www.cuzk.gov.cz/
   - CC BY 4.0

4. Francia: Plan IGN, immagini aeree IGN e IGN topo 1950 (IGN Géoplateforme)
   - https://geoservices.ign.fr/
   - La mappa del 1950 è pubblicata con la Licence Ouverte.

5. Germania, Baviera: mappa topografica e immagini aeree (Bayerische Vermessungsverwaltung)
   - https://geodaten.bayern.de/
   - La mappa usa anche dati GeoBasis-DE / BKG, modificati; le immagini aeree usano anche dati Copernicus Sentinel-2 del 2018, elaborati dal BKG.
   - CC BY 4.0

6. Italia, Piemonte: mappa BDTRE (Regione Piemonte)
   - https://www.geoportale.piemonte.it/
   - CC BY 4.0, letto nella scheda di un'edizione della stessa serie di mappe

7. Italia, Alto Adige: mappa di base (Provincia autonoma di Bolzano)
   - https://geoportal.buergernetz.bz.it/
   - CC0

8. Giappone: mappa e immagini aeree della GSI (Geospatial Information Authority of Japan)
   - https://maps.gsi.go.jp/development/ichiran.html
   - Uso libero nelle app con questa attribuzione

9. Norvegia: Kartverket topo
   - https://www.kartverket.no/en/api-and-data/terms-of-use
   - CC BY 4.0

10. Spagna: mappa MTN dell'IGN e immagini aeree PNOA (Instituto Geográfico Nacional)
   - https://www.ign.es/
   - CC BY 4.0

11. Spagna, Catalogna: ICGC topo (Institut Cartogràfic i Geològic de Catalunya)
   - https://www.icgc.cat/
   - CC BY 4.0

12. Svizzera: mappe swisstopo, mappa 1:10 000, mappa invernale e SWISSIMAGE
   - https://www.swisstopo.admin.ch/en/terms-of-use-free-geodata-and-geoservices
   - Uso libero con indicazione della fonte

13. Stati Uniti: USGS Topo e immagini USGS (The National Map)
   - https://www.usgs.gov/the-national-map-data-delivery

## 9) Sovrapposizioni facoltative della mappa (verificato il 2026-12-23)

Disattivate finché non le attivi. Si caricano online, anche sopra una mappa offline.

1. Escursionismo e Percorsi invernali: Waymarked Trails
   - https://waymarkedtrails.org/
   - CC BY-SA 3.0; dati OpenStreetMap

2. Piste da sci: OpenSnowMap
   - https://www.opensnowmap.org/
   - Tessere CC BY-SA 2.0; dati OpenStreetMap

3. Tracce GPS: tracce pubbliche caricate su OpenStreetMap
   - https://www.openstreetmap.org/traces

4. Parchi e riserve
   - Francia: IGN Géoplateforme e PatriNat (OFB, MNHN), https://www.patrinat.fr/
   - Svizzera: Ufficio federale dell'ambiente (UFAM) e swisstopo, https://www.bafu.admin.ch/
     Uso libero, con indicazione della fonte: https://opendata.swiss/terms-of-use#terms_open
     Condizioni del servizio: https://www.geo.admin.ch/en/general-terms-of-use-fsdi
   - Baviera: Datenquelle: Bayerisches Landesamt für Umwelt, www.lfu.bayern.de, CC BY 4.0
   - Norvegia: contiene dati con licenza norvegese per i dati pubblici aperti (NLOD), resi disponibili dall'Agenzia norvegese per l'ambiente (Miljødirektoratet), https://www.miljodirektoratet.no/
     Licenza: https://data.norge.no/nlod/en/2.0
   - I servizi disegnano le aree; non sono i confini legali. Anche un'area senza colore può avere delle regole.

5. Zone di tranquillità per la fauna
   - Svizzera: Ufficio federale dell'ambiente (UFAM) e swisstopo, come per i parchi
   - Tirolo: Land Tirol (tiris), "Wald und Wildschutzzonen", CC0 1.0. GlanceMap disegna le forme pubblicate. Sono raccomandazioni dal 1° dicembre al 15 aprile e coprono parti del Tirolo.
     https://data-tiris.opendata.arcgis.com/

6. Segnali marittimi: OpenSeaMap, non usare per la navigazione
   - https://tiles.openseamap.org/seamark/
   - Tessere CC BY-SA 2.0, dati ODbL: https://www.openseamap.org/index.php?id=faq&L=1
   - Non sono state trovate condizioni pubblicate per l'uso del server di tessere in un'app.

7. Radar pioggia negli Stati Uniti (esclusi Alaska e Hawaii): riflettività di base MRMS di NOAA/NWS
   - https://opengeo.ncep.noaa.gov/geoserver/index.html
   - Le informazioni del NWS sono di pubblico dominio, salvo diversa indicazione:
     https://www.weather.gov/disclaimer

8. Radar pioggia in Europa: EUMETNET OPERA, fornito da EUMETSAT
   - https://www.eumetnet.eu/
   - CC BY 4.0

9. Fulmini in Europa e Africa: EUMETSAT, sensore di fulmini di Meteosat di terza generazione, area cumulata dei lampi
   - https://view.eumetsat.int/
   - CC BY 4.0 (politica dei dati di EUMETSAT del 25 novembre 2025, articoli 4 e 5). Citato sulla mappa con le parole dell'articolo 6: "EUMETSAT Meteosat product" e l'anno.

10. Manto nevoso e punti di calore: NASA GIBS, indice della neve (NOAA-20 e NOAA-21) e anomalie termiche (NOAA-20) di VIIRS
   - https://nasa-gibs.github.io/gibs-api-docs/ chiede una citazione. GlanceMap cita "NASA GIBS / ESDIS" sulla mappa, con i nomi completi nei dettagli.
   - https://www.earthdata.nasa.gov/data/near-real-time-data/about-lance/disclaimer

- Radar pioggia, fulmini, manto nevoso e punti di calore possono essere in ritardo o incompleti: una mappa vuota non significa che sia asciutto, senza neve o sicuro, il manto nevoso non informa sulle valanghe, i fulmini mostrati sono lampi nelle nuvole e non un'allerta, e i punti di calore non sono né perimetri di incendio né un allarme.

## 10) Sentieri e luoghi di attività di OpenStreetMap (verificato il 2026-12-23)

1. Trova sentieri: Waymarked Trails
   - https://hiking.waymarkedtrails.org/
   - Dati OpenStreetMap
   - Non sono state trovate condizioni pubblicate per l'uso del suo servizio in un'app.

2. Trova sentieri in Svizzera e Liechtenstein: "Wanderland Schweiz" di SvizzeraMobile
   - https://schweizmobil.ch/en/hiking-in-switzerland
   - Dati: Ufficio federale delle strade USTRA, SvizzeraMobile e i cantoni, livello `ch.astra.wanderland` di https://api3.geo.admin.ch/
   - Quote lungo un percorso: servizio profili di swisstopo sullo stesso server
   - Uso libero, la fonte deve essere indicata: https://opendata.swiss/en/terms-of-use
   - Il servizio chiede un uso corretto: una richiesta per area cercata, nessun download di massa.

3. Trova sentieri in Baviera: "Wanderwege", un download facoltativo
   - https://geodaten.bayern.de/opengeodata/OpenDataDetail.html?pn=bvv_wanderwege
   - Attribuzione: "Bayerische Vermessungsverwaltung – www.geodaten.bayern.de"
   - CC BY 4.0: https://creativecommons.org/licenses/by/4.0/
   - Modificato dall'app: le reti di sentieri sono escluse, i tratti di un sentiero sono uniti e la sua linea è semplificata di 4 m al massimo.
   - Il contorno della Baviera che decide dove viene offerto il download è semplificato da Natural Earth, pubblico dominio: https://www.naturalearthdata.com/

4. Aree di arrampicata, decolli e atterraggi di volo libero
   - Importati da OpenStreetMap tramite la Overpass API indicata sopra, solo per l'area scelta.

- Un sentiero o un luogo di arrampicata o di volo presente sulla mappa non significa che l'accesso, l'arrampicata o il volo siano consentiti.

## 11) Meteo, routing online e tracciamento live (verificato il 2026-12-23)

1. Previsioni meteo di Open-Meteo
   - https://open-meteo.com/en/terms
   - Il servizio gratuito è per uso non commerciale.

2. Routing online di BRouter, disattivato finché non lo attivi
   - https://brouter.de/brouter/

3. Tracciamento live di Arkluz, solo quando lo usi
   - https://arkluz.com/

## 12) Nota di trasparenza

- Queste fonti sono esterne a GlanceMap.
- Ogni fornitore controlla disponibilità e qualità dei file, disponibilità del servizio e condizioni legali.
- L'utente resta responsabile dei diritti di ridistribuzione dei file scaricati da fonti esterne.
