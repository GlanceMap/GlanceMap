# Sources externes du compagnon

Dernière révision : 2026-12-23

Ce fichier répertorie les sites et API tiers utilisés par l’appli compagnon pour les téléchargements, les imports, la recherche et les cartes en ligne.

## 1) Sites de téléchargement de cartes (ouverts dans le navigateur)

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

## 2) Raccourcis vers des sites GPX (ouverts dans le navigateur)

1. gpx.studio
   - https://gpx.studio/

2. Trackbook
   - https://trackbook.com/

## 3) API de refuges/POI utilisées directement par le compagnon

1. API bbox de Refuges.info
   - https://www.refuges.info/api/bbox

2. API de polygones de Refuges.info
   - https://www.refuges.info/api/polygones

3. Interpréteur Overpass API
   - https://overpass-api.de/api/interpreter

## 4) Téléchargements de données d’itinéraire

1. Segments de calcul BRouter
   - https://brouter.de/brouter/segments4/

## 5) Données d’altitude DEM

1. Tuiles de relief Mapterhorn : les fichiers d’altitude hors ligne en sont créés, l’altitude en ligne les lit
   - https://tiles.mapterhorn.com/
   - Sources et licences : https://mapterhorn.com/attribution
   - https://download.mapterhorn.com/attribution.json

2. Téléchargements antérieurs, encore lus s’ils sont présents : Mapsforge DEM3 et Mapzen Terrain Tiles / AWS Skadi
   - https://download.mapsforge.org/maps/dem/ReadMe.md
   - https://www.mapzen.com/rights/

## 6) Recherche de lieux et d’adresses (révision : 2026-10-17)

1. Recherche mondiale de lieux Photon / OpenStreetMap
   - https://photon.komoot.io/api/
   - https://www.openstreetmap.org/copyright

2. Adresses postales françaises IGN Géoplateforme / Base Adresse Nationale
   - https://data.geopf.fr/geocodage/search
   - https://adresse.data.gouv.fr/outils/api-doc/adresse
   - Données BAN : Licence Ouverte 2.0 ; l’attribution IGN/BAN apparaît avec les résultats.
   - Les adresses françaises admissibles utilisent IGN en priorité ; les recherches sans résultat utilisent Photon.
   - Le bouton de recherche en ligne du compagnon désactive les deux services.

## 7) Vue de terrain 3D facultative (révision : 2026-11-01)

- Le rendu est effectué sur l’appareil par WorldWind Kotlin 2.2.1 (Apache-2.0) ; voir les mentions tierces. Les services d’imagerie et d’altitude par défaut de WorldWind ne sont pas utilisés.
- Cartes hors ligne : l’imagerie provient de la carte locale et du thème sélectionnés, et l’altitude des fichiers locaux. Les cartes hors ligne n’utilisent jamais l’altitude en ligne.
- Cartes matricielles en ligne : les tuiles sont demandées directement au fournisseur sélectionné, dont l’attribution reste visible. Les fournisseurs de styles vectoriels ne sont pas pris en charge en 3D.
- Si elle est activée avec une carte en ligne, l’altitude en ligne utilise les tuiles Terrarium de Mapterhorn depuis `tiles.mapterhorn.com`.
  Attribution : https://mapterhorn.com/attribution
- Les traces visibles et la dernière position sont affichées localement et ne sont pas envoyées à un service de rendu ou de suivi. Comme pour les autres cartes en ligne, les demandes de tuiles révèlent la zone affichée.

## 8) Cartes en ligne (révision : 2026-12-23)

Chaque carte affiche sa propre mention de source. Les tuiles d’une carte sont demandées à son fournisseur lorsque la carte est affichée, comparée ou montrée en aperçu dans la Bibliothèque.

Monde :

1. OpenTopoMap (la carte en ligne par défaut)
   - https://opentopomap.org/about
   - CC BY-SA ; données d’OpenStreetMap et de SRTM

2. Carte standard d’OpenStreetMap
   - https://www.openstreetmap.org/copyright
   - Règles d’utilisation des tuiles : https://operations.osmfoundation.org/policies/tiles/
   - L’appli contient aussi des contours approximatifs des régions qui ont leur propre carte, simplifiés à partir d’OpenStreetMap (© contributeurs OpenStreetMap, ODbL)

3. OpenFreeMap, utilisé aussi par la superposition Noms
   - https://openfreemap.org/
   - Données OpenMapTiles et OpenStreetMap

4. CyclOSM
   - https://www.cyclosm.org/
   - Tuiles hébergées par OpenStreetMap France ; données OpenStreetMap

5. Esri World Imagery
   - https://www.arcgis.com/home/item.html?id=10df2279f9684e4a9f6a7f08febac2a9
   - Soumis au contrat de licence principal d’Esri (Esri Master License Agreement). Il n’est pas confirmé qu’il couvre l’utilisation dans cette appli.

6. TopPlusOpen (BKG, Allemagne)
   - https://gdz.bkg.bund.de/
   - dl-de/by-2-0: https://www.govdata.de/dl-de/by-2-0

7. Tracestrack Topo, seulement dans les versions configurées avec une clé Tracestrack
   - https://tracestrack.com/en/terms/

8. MapTiler Satellite, seulement dans les versions configurées avec une clé MapTiler
   - https://www.maptiler.com/copyright/

9. Open Waters: Seamap, ne pas utiliser pour naviguer
   - https://openwaters.io/charts/seamap/
   - Son fond de carte et son altitude viennent de https://tiles.versatiles.org et de Mapterhorn.

Cartes nationales et régionales :

1. Australie, Nouvelle-Galles du Sud : NSW topo (NSW Spatial Services)
   - https://www.spatial.nsw.gov.au/
   - CC BY 4.0, lu dans une copie archivée des conditions du service

2. Autriche : carte et images aériennes de basemap.at
   - https://basemap.at/
   - CC BY 4.0

3. Tchéquie : carte et images aériennes du ČÚZK
   - https://www.cuzk.gov.cz/
   - CC BY 4.0

4. France : Plan IGN, images aériennes de l’IGN et IGN topo 1950 (IGN Géoplateforme)
   - https://geoservices.ign.fr/
   - La carte de 1950 est sous Licence Ouverte.

5. Allemagne, Bavière : carte topographique et images aériennes (Bayerische Vermessungsverwaltung)
   - https://geodaten.bayern.de/
   - La carte utilise aussi des données GeoBasis-DE / BKG, modifiées ; les images aériennes utilisent aussi des données Copernicus Sentinel-2 de 2018, traitées par le BKG.
   - CC BY 4.0

6. Italie, Piémont : carte BDTRE (Regione Piemonte)
   - https://www.geoportale.piemonte.it/
   - CC BY 4.0, lu dans la fiche d’une édition de la même série de cartes

7. Italie, Tyrol du Sud : carte de base (Province autonome de Bolzano)
   - https://geoportal.buergernetz.bz.it/
   - CC0

8. Japon : carte et images aériennes de la GSI (Geospatial Information Authority of Japan)
   - https://maps.gsi.go.jp/development/ichiran.html
   - Utilisation libre dans les applis avec cette mention

9. Norvège : Kartverket topo
   - https://www.kartverket.no/en/api-and-data/terms-of-use
   - CC BY 4.0

10. Espagne : carte MTN de l’IGN et images aériennes PNOA (Instituto Geográfico Nacional)
   - https://www.ign.es/
   - CC BY 4.0

11. Espagne, Catalogne : ICGC topo (Institut Cartogràfic i Geològic de Catalunya)
   - https://www.icgc.cat/
   - CC BY 4.0

12. Suisse : cartes swisstopo, carte au 1:10 000, carte d’hiver et SWISSIMAGE
   - https://www.swisstopo.admin.ch/en/terms-of-use-free-geodata-and-geoservices
   - Utilisation libre avec indication de la source

13. États-Unis : USGS Topo et images de l’USGS (The National Map)
   - https://www.usgs.gov/the-national-map-data-delivery

## 9) Superpositions facultatives (révision : 2026-12-23)

Désactivées tant que vous ne les activez pas. Elles se chargent en ligne, même sur une carte hors ligne.

1. Randonnée et Itinéraires d’hiver : Waymarked Trails
   - https://waymarkedtrails.org/
   - CC BY-SA 3.0 ; données OpenStreetMap

2. Pistes de ski : OpenSnowMap
   - https://www.opensnowmap.org/
   - Tuiles CC BY-SA 2.0 ; données OpenStreetMap

3. Traces GPS : traces publiques envoyées à OpenStreetMap
   - https://www.openstreetmap.org/traces

4. Parcs et réserves
   - France : IGN Géoplateforme et PatriNat (OFB, MNHN), https://www.patrinat.fr/
   - Suisse : Office fédéral de l’environnement (OFEV) et swisstopo, https://www.bafu.admin.ch/
     Utilisation libre, avec indication de la source : https://opendata.swiss/terms-of-use#terms_open
     Conditions du service : https://www.geo.admin.ch/en/general-terms-of-use-fsdi
   - Bavière : Datenquelle: Bayerisches Landesamt für Umwelt, www.lfu.bayern.de, CC BY 4.0
   - Norvège : contient des données sous licence norvégienne pour les données publiques ouvertes (NLOD), mises à disposition par l’Agence norvégienne de l’environnement (Miljødirektoratet), https://www.miljodirektoratet.no/
     Licence : https://data.norge.no/nlod/en/2.0
   - Les services dessinent les zones ; ce ne sont pas les limites légales. Une zone sans couleur peut quand même avoir des règles.

5. Zones de tranquillité pour la faune
   - Suisse : Office fédéral de l’environnement (OFEV) et swisstopo, comme pour les parcs
   - Tyrol : Land Tirol (tiris), « Wald und Wildschutzzonen », CC0 1.0. GlanceMap dessine les formes publiées. Ce sont des recommandations du 1er décembre au 15 avril, qui couvrent des parties du Tyrol.
     https://data-tiris.opendata.arcgis.com/

6. Balisage : OpenSeaMap, ne pas utiliser pour naviguer
   - https://tiles.openseamap.org/seamark/
   - Tuiles CC BY-SA 2.0, données ODbL : https://www.openseamap.org/index.php?id=faq&L=1
   - Aucune condition publiée pour l’utilisation du serveur de tuiles dans une appli n’a été trouvée.

7. Radar de pluie aux États-Unis (hors Alaska et Hawaï) : réflectivité de base MRMS de NOAA/NWS
   - https://opengeo.ncep.noaa.gov/geoserver/index.html
   - Les informations du NWS sont dans le domaine public, sauf indication contraire :
     https://www.weather.gov/disclaimer

8. Radar de pluie en Europe : EUMETNET OPERA, fourni par EUMETSAT
   - https://www.eumetnet.eu/
   - CC BY 4.0

9. Éclairs en Europe et en Afrique : EUMETSAT, imageur d’éclairs de Meteosat troisième génération, surface cumulée des éclairs
   - https://view.eumetsat.int/
   - CC BY 4.0 (politique de données d’EUMETSAT du 25 novembre 2025, articles 4 et 5). Mentionné sur la carte selon les termes de l’article 6 : « EUMETSAT Meteosat product » et l’année.

10. Enneigement et points chauds : NASA GIBS, indice de neige (NOAA-20 et NOAA-21) et anomalies thermiques (NOAA-20) de VIIRS
   - https://nasa-gibs.github.io/gibs-api-docs/ demande une mention. GlanceMap indique « NASA GIBS / ESDIS » sur la carte, avec les noms complets dans les détails.
   - https://www.earthdata.nasa.gov/data/near-real-time-data/about-lance/disclaimer

- Le radar de pluie, les éclairs, l’enneigement et les points chauds peuvent être en retard ou incomplets : une carte vide ne veut pas dire que le temps est sec, qu’il n’y a pas de neige ou que la zone est sûre, l’enneigement ne renseigne pas sur les avalanches, les éclairs affichés se produisent dans les nuages et ne sont pas une alerte, et les points chauds ne sont ni des périmètres d’incendie ni une alerte.

## 10) Sentiers et lieux d’activité OpenStreetMap (révision : 2026-12-23)

1. Trouver des sentiers : Waymarked Trails
   - https://hiking.waymarkedtrails.org/
   - Données OpenStreetMap
   - Aucune condition publiée pour l’utilisation de son service dans une appli n’a été trouvée.

2. Trouver des sentiers en Suisse et au Liechtenstein : « Wanderland Schweiz » de SuisseMobile
   - https://schweizmobil.ch/en/hiking-in-switzerland
   - Données : Office fédéral des routes OFROU, SuisseMobile et les cantons, couche `ch.astra.wanderland` de https://api3.geo.admin.ch/
   - Altitudes le long d’un itinéraire : service de profils de swisstopo sur le même serveur
   - Utilisation libre, la source doit être indiquée : https://opendata.swiss/en/terms-of-use
   - Le service demande un usage raisonnable : une requête par zone recherchée, pas de téléchargement en masse.

3. Trouver des sentiers en Bavière : « Wanderwege », un téléchargement facultatif
   - https://geodaten.bayern.de/opengeodata/OpenDataDetail.html?pn=bvv_wanderwege
   - Mention : « Bayerische Vermessungsverwaltung – www.geodaten.bayern.de »
   - CC BY 4.0: https://creativecommons.org/licenses/by/4.0/
   - Modifié par l’appli : les réseaux de sentiers sont exclus, les morceaux d’un sentier sont réunis et son tracé est simplifié de 4 m au plus.
   - Le contour de la Bavière qui détermine où le téléchargement est proposé est simplifié à partir de Natural Earth, domaine public : https://www.naturalearthdata.com/

4. Sites d’escalade, décollages et atterrissages de vol libre
   - Importés d’OpenStreetMap par l’Overpass API ci-dessus, pour la zone choisie seulement.

- Un sentier ou un lieu d’escalade ou de vol présent sur la carte ne veut pas dire que l’accès, l’escalade ou le vol y sont autorisés.

## 11) Météo, calcul d’itinéraire en ligne et suivi en direct (révision : 2026-12-23)

1. Prévisions météo d’Open-Meteo
   - https://open-meteo.com/en/terms
   - Le service gratuit est réservé à un usage non commercial.

2. Calcul d’itinéraire en ligne BRouter, désactivé tant que vous ne l’activez pas
   - https://brouter.de/brouter/

3. Suivi en direct Arkluz, seulement lorsque vous l’utilisez
   - https://arkluz.com/

## 12) Note de transparence

- Ces sources sont externes à GlanceMap.
- Chaque fournisseur contrôle la disponibilité et la qualité des fichiers, la disponibilité du service et les conditions juridiques.
- L’utilisateur reste responsable des droits de redistribution des fichiers téléchargés depuis des sources externes.
