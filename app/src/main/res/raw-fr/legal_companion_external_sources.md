# Sources externes du compagnon

Dernière révision : 2026-03-20

Ce fichier répertorie les sites et API tiers référencés par l’appli compagnon pour les téléchargements et imports lancés par l’utilisateur.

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

## 2) Raccourci vers un site GPX

1. VisuGPX
   - https://www.visugpx.com/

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

- Le rendu est effectué sur l’appareil par WorldWind Kotlin 2.1.1 (Apache-2.0) ; voir les mentions tierces. Les services d’imagerie et d’altitude par défaut de WorldWind ne sont pas utilisés.
- Cartes hors ligne : l’imagerie provient de la carte locale et du thème sélectionnés, et l’altitude des fichiers locaux. Les cartes hors ligne n’utilisent jamais l’altitude en ligne.
- Cartes matricielles en ligne : les tuiles sont demandées directement au fournisseur sélectionné, dont l’attribution reste visible. Les fournisseurs de styles vectoriels ne sont pas pris en charge en 3D.
- Si elle est activée avec une carte en ligne, l’altitude en ligne utilise les tuiles Terrarium de Mapterhorn depuis `tiles.mapterhorn.com`.
  Attribution : https://mapterhorn.com/attribution
- Les traces visibles et la dernière position sont affichées localement et ne sont pas envoyées à un service de rendu ou de suivi. Comme pour les autres cartes en ligne, les demandes de tuiles révèlent la zone affichée.

## 8) Note de transparence

- Ces sources sont externes à GlanceMap.
- Chaque fournisseur contrôle la disponibilité et la qualité des fichiers, la disponibilité du service et les conditions juridiques.
- L’utilisateur reste responsable des droits de redistribution des fichiers téléchargés depuis des sources externes.
