# Politique de confidentialité de GlanceMap

Dernière mise à jour : 2026-12-25

Cette politique s’applique à GlanceMap, notamment à l’appli montre Wear OS et à son compagnon Android, distribués sous le nom GlanceMap et le paquet `com.glancemap.glancemapwearos`.

Contact pour la confidentialité : `Glancemap@protonmail.com`

## Présentation

GlanceMap est conçu pour fonctionner principalement sur vos appareils. L’essentiel de la navigation, du rendu cartographique, du stockage des fichiers, des réglages et des transferts téléphone/montre s’effectue localement sur la montre et le téléphone.

Aucun compte n’est requis. Nous ne vendons pas vos données personnelles. Nous n’utilisons pas votre position ni vos fichiers à des fins publicitaires.

## Données consultées et finalités

### 1. Position sur la montre et dans l’appli compagnon

- Position précise ou approximative, avec votre autorisation.
- Utilisée pour la navigation en direct, le centrage de la carte, le guidage, l’estimation d’arrivée, les fonctions de boussole/localisation et les fonctions GPS associées au premier plan.
- Si vous utilisez le suivi en direct dans le compagnon, la position du téléphone est envoyée à Arkluz pour publier votre trace en direct dans le groupe configuré. Si vous activez « Démarrer avec REC », il démarre avec chaque enregistrement lancé sur le téléphone et s’arrête à la fin de cet enregistrement.
- Les enregistrements, le guidage et les sessions de suivi en direct que vous démarrez peuvent continuer à utiliser la position lorsque l’écran est éteint ou que l’application n’est pas visible. Un service de premier plan avec une notification fonctionne pendant ce temps, et l’utilisation de la position pour la session s’arrête lorsque vous y mettez fin.
- Le compagnon peut aussi demander la position en arrière-plan (`ACCESS_BACKGROUND_LOCATION`, affichée par Android sous « Toujours autoriser »). Il ne la demande qu’au démarrage du suivi en direct, afin que votre position partagée continue d’être mise à jour même lorsque l’application est fermée ou inutilisée. Cette autorisation est facultative : vous pouvez la refuser et démarrer quand même le suivi en direct, et la retirer à tout moment dans les paramètres Android. L’application de la montre ne la demande pas.

### 2. Fichiers et contenu utilisateur

- Fichiers que vous choisissez d’importer, ouvrir, générer, stocker, transférer ou exporter, notamment `.gpx`, `.map`, `.poi`, `.rd5` et les fichiers de diagnostic.
- Utilisés pour afficher les cartes, itinéraires, points d’intérêt et données de calcul, effectuer les transferts téléphone/montre et les exports facultatifs de diagnostic.
- Ces fichiers peuvent contenir des informations personnelles ou sensibles selon ce que vous y placez.

### Partage d’activités avec Health Connect

Si vous l’autorisez dans Health Connect et choisissez d’envoyer une activité enregistrée, l’appli compagnon écrit dans Health Connect, sur votre téléphone, les données suivantes de cette activité lorsque l’enregistrement les contient : titre, type d’activité, temps et pauses, parcours GPS avec altitude, distance, dénivelé positif, calories actives et totales, fréquence cardiaque, vitesse, cadence et puissance. Vous pouvez n’en autoriser que certaines. GlanceMap envoie une activité quand vous le demandez ou, si vous activez l’envoi automatique dans ses réglages, chaque nouvel enregistrement dès qu’il est sauvegardé sur le téléphone. GlanceMap ne lit pas les données de Health Connect. Les autres applis ne peuvent lire ces données que si vous les y autorisez dans Health Connect ; leurs propres politiques de confidentialité s’appliquent. Vous pouvez modifier les accès ou supprimer ces données dans Health Connect.

### 3. Informations sur l’appareil, l’appli et les connexions

- Version de l’appli, modèle d’appareil, version Android/Wear OS, état des notifications et des autorisations de localisation/Bluetooth/notifications, état Bluetooth/Wi-Fi/réseau, informations sur les montres proches, état des transferts, identifiants des montres choisies et métadonnées locales des fichiers, comme les noms et tailles.
- Utilisés pour l’association, les transferts, la compatibilité, les notifications, le débogage et les performances.

### 4. Diagnostic et plantages

- L’appli peut stocker sur l’appareil des notes de plantage et des journaux de diagnostic locaux.
- Si vous exportez manuellement un diagnostic, le rapport peut contenir des détails sur l’appareil et l’appli, des lignes de journal, des traces de pile de plantage, des informations de transfert, des horodatages, certains noms de fichiers et, si la capture du diagnostic est activée, des données de télémétrie de localisation ou GNSS.
- La capture de diagnostic facultative du compagnon enregistre aussi des résultats généraux et des indicateurs de fonctions pour l’import GPX, Plan de séjour, la météo et Montre en direct. Ces entrées excluent volontairement le texte GPX, les titres et identifiants d’itinéraires, les coordonnées, les notes de séjour, les dates et heures prévues, les valeurs de prévision, ainsi que la distance, l’allure, l’altitude et l’heure d’arrivée estimée en direct.
- Ces diagnostics servent au dépannage et ne quittent l’appareil que si vous choisissez explicitement de les envoyer ou de les exporter.

### 5. Réglages et préférences locales

- Préférences telles que les unités, l’intervalle GPS, les options de carte, les derniers paramètres d’import ou de téléchargement, l’historique des transferts et les thèmes choisis.
- Réglages de suivi en direct : nom du groupe, mots de passe de participation et de consultation, nom du participant, adresses e-mail facultatives de notification et d’alerte, intervalle d’alerte d’immobilité, brouillons de commentaires et référence GPX choisie.
- Utilisés pour mémoriser votre configuration et faciliter l’usage entre les lancements.

## Quand les données quittent votre appareil

Les données peuvent quitter votre appareil dans les cas suivants :

### 1. Téléchargements demandés à des fournisseurs tiers

Lorsque vous demandez des POI en ligne, des données d’itinéraire ou d’altitude, des aperçus du sélecteur de carte ou des données similaires, l’appli transmet au fournisseur choisi les informations nécessaires : zone géographique sélectionnée (rectangle englobant), noms des tuiles de calcul demandées, coordonnées des tuiles affichées ou fichiers demandés.

Lorsque vous demandez la météo dans le compagnon, l’appli transmet à Open-Meteo les coordonnées choisies et éventuellement l’altitude de l’itinéraire. Vous pouvez choisir un point GPX, un lieu sur la carte ou par recherche, ou la position actuelle du téléphone. Cette dernière utilise une position récente après autorisation au premier plan, sans activer le suivi en arrière-plan ni l’enregistrement. La météo n’est demandée que lorsque vous choisissez de la charger, de la sélectionner ou de l’actualiser. L’acquisition de la position cesse lorsque vous quittez la page météo ou que l’appli passe en arrière-plan. Pour afficher la météo sur la carte, une grille de 256 coordonnées au maximum autour de votre activité prévue ou du centre de la carte est transmise lorsque vous l’activez, lorsque vous ouvrez, modifiez, fermez ou masquez une activité pendant que la météo est affichée, ou lorsque vous l’actualisez. Les prévisions sont conservées dans un espace privé limité pour consultation hors ligne.

Lorsque vous affichez une carte en ligne dans l’appli compagnon, ou que vous en comparez deux, l’appli demande au fournisseur de cette carte les images de la zone affichée. Cette zone peut inclure votre propre position. Les superpositions Randonnée, Itinéraires d’hiver, Pistes de ski, Traces GPS, Parcs et réserves, Zones de tranquillité et Noms fonctionnent de la même façon, même sur une carte hors ligne. Parcs et réserves et Zones de tranquillité n’interrogent que les services des pays visibles sur la carte. Les superpositions sont désactivées tant que vous ne les activez pas et cessent de demander des images lorsque vous les désactivez. Ces fournisseurs ne reçoivent ni vos traces ni votre position enregistrée.

Lorsque vous ouvrez Trouver des sentiers dans l’appli compagnon, elle demande à Waymarked Trails les sentiers de randonnée autour de la zone affichée sur la carte, puis de nouveau lorsque vous déplacez la carte vers une autre zone. Elle demande ensuite les détails de sentiers de la liste et du sentier que vous ouvrez. Waymarked Trails ne reçoit ni vos traces ni votre position enregistrée. Lorsque cette zone touche la Suisse ou le Liechtenstein, Trouver des sentiers demande aussi au géoportail fédéral suisse (`api3.geo.admin.ch`) les itinéraires SuisseMobile de la zone et les altitudes le long de ces itinéraires. Il ne reçoit pas non plus vos traces ni votre position enregistrée. Vous pouvez désactiver chacune des deux sources avec le filtre Source.

Lorsque cette zone touche la Bavière, Trouver des sentiers propose de télécharger les sentiers officiels de Bavière. L’appli ne demande ce fichier à l’administration bavaroise du cadastre et de la topographie (`geodaten.bayern.de`) que si vous acceptez. Il est le même pour tout le monde : cette administration ne reçoit ni la zone, ni vos traces, ni votre position enregistrée. La recherche dans les sentiers téléchargés se fait sur le téléphone. L’appli ne demande un fichier plus récent que lorsque vous le lui dites, et vous pouvez supprimer les sentiers à tout moment.

Lorsque le calcul d’itinéraire en ligne est activé, l’appli compagnon envoie à BRouter (`brouter.de`) les points de l’itinéraire à calculer. Ils peuvent inclure votre position actuelle, par exemple lorsqu’un itinéraire part de l’endroit où vous êtes. «Caler sur les sentiers » envoie des points de l’enregistrement choisi, environ un tous les 200 mètres, lorsque les données d’itinéraire de sa zone ne sont pas sur le téléphone. Le calcul d’itinéraire en ligne est désactivé tant que vous ne l’activez pas. Lorsqu’il est désactivé, les itinéraires sont calculés sur le téléphone.

Lorsque vous activez la superposition Balisage dans l’application compagnon, la carte demande à OpenSeaMap les tuiles de balisage maritime de la zone affichée. La superposition est désactivée tant que vous ne l’activez pas et cesse de demander des tuiles lorsque vous la désactivez. Lorsque vous choisissez la carte Open Waters: Seamap, son style, ses tuiles, ses polices et ses symboles sont demandés à Open Waters et VersaTiles pour la zone affichée. Aucun de ces services ne reçoit vos traces ni votre position enregistrée.

Lorsque vous activez Radar de pluie, Éclairs, Enneigement ou Points chauds sur la carte de l’application compagnon, l’application demande des images radar à NOAA/NWS (États-Unis) ou à EUMETNET OPERA (Europe, fournies par EUMETSAT), des images d’éclairs à EUMETSAT ou des images de neige ou de points chauds à NASA GIBS. Ces requêtes contiennent la zone de carte affichée, ou pour le radar européen les parties de l’image qui la couvrent, et l’heure de l’image ou le jour UTC ; pour la neige, aussi les jours précédents. L’application demande aussi à chaque service l’heure de sa dernière image, sans position sur la carte. Le radar de pluie n’envoie aucune requête tant que la carte ne montre ni les États-Unis ni l’Europe, et Éclairs aucune tant qu’elle ne montre ni l’Europe ni l’Afrique. Les requêtes cessent lorsque vous désactivez la superposition, masquez la carte, passez à la vue 3D ou quittez l’application. Aucun de ces services ne reçoit vos traces ni votre position enregistrée. Ces superpositions ne sont pas proposées en téléchargement hors ligne, mais des images récemment affichées peuvent rester dans le cache de la carte.

Comme pour toute requête Internet ordinaire, ces fournisseurs peuvent aussi recevoir les métadonnées usuelles : adresse IP, heure de la requête, agent utilisateur ou informations de connexion similaires.

Lorsque la recherche en ligne est activée, les recherches de lieux sont envoyées à Photon, y compris celles qui démarrent d’elles-mêmes lorsque vous marquez une pause après avoir saisi au moins trois caractères. Les adresses postales françaises sont d’abord recherchées auprès d’IGN Géoplateforme (Base Adresse Nationale), puis de Photon si nécessaire. Photon reçoit le texte saisi ou envoyé et les coordonnées du centre de la carte ; IGN reçoit l’adresse et le code postal saisis ou envoyés. Lorsque la recherche en ligne est activée, le compagnon envoie aussi une fois à Photon le point de prévision, arrondi à environ 100 m, pour nommer la localité ou la zone affichée à côté des coordonnées ; ce nom est enregistré avec la prévision sur le téléphone. Désactivez la recherche en ligne pour rechercher uniquement dans les fichiers POI téléchargés. Les textes et adresses sont exclus des journaux de diagnostic de recherche de GlanceMap.

La vue expérimentale de terrain 3D affiche localement les données d’altitude, les traces visibles et la dernière position. Les cartes hors ligne sont affichées localement ; avec une carte matricielle en ligne, son fournisseur reçoit les demandes de tuiles correspondant à la zone affichée. Si l’altitude en ligne est activée et que les données locales manquent, les tuiles de terrain sont demandées à Mapterhorn (`tiles.mapterhorn.com`). Les traces et la position ne sont pas transmises à un service de rendu 3D.

La Bibliothèque du compagnon affiche un petit aperçu de chaque carte en ligne pour la zone que montre actuellement votre carte, ce qui peut inclure votre propre position. Lorsqu’un aperçu apparaît à l’écran et n’est pas encore enregistré sur l’appareil, l’appli demande cette zone au fournisseur de la carte, même si vous ne la sélectionnez jamais. Si une carte régionale ne couvre pas la zone, l’aperçu montre le centre de sa propre couverture. Les aperçus sont conservés dans un cache limité sur l’appareil.

La configuration actuelle utilise notamment :

- `photon.komoot.io` (recherche de lieux en ligne)
- `refuges.info`
- `overpass-api.de`
- `tile.openstreetmap.org`
- `a.tile.opentopomap.org`, `tiles.openfreemap.org` (aussi la superposition Noms), `a.tile-cyclosm.openstreetmap.fr`, `server.arcgisonline.com` (Esri), `sgx.geodatenzentrum.de` (TopPlusOpen) (cartes en ligne mondiales)
- `tile.tracestrack.com`, `api.maptiler.com` (cartes en ligne, seulement dans les versions configurées pour elles)
- `data.geopf.fr` (cartes IGN de la France et superposition Parcs et réserves en France, recherche d’adresses postales françaises)
- `wmts.geo.admin.ch`, `wms.geo.admin.ch` (cartes swisstopo, superpositions Parcs et réserves et Zones de tranquillité en Suisse)
- `www.lfu.bayern.de` (superposition facultative Parcs et réserves en Bavière)
- `kart.miljodirektoratet.no` (superposition facultative Parcs et réserves en Norvège)
- `services3.arcgis.com` (superposition facultative Zones de tranquillité au Tyrol ; toutes les zones du Tyrol lui sont demandées en une fois, et non la zone affichée)
- `mapsneu.wien.gv.at` (Autriche), `ags.cuzk.gov.cz` (Tchéquie), `wmtsod1.bayernwolke.de` (Bavière), `geomap.reteunitaria.piemonte.it` (Piémont), `geoservices.buergernetz.bz.it` (Tyrol du Sud), `cache.kartverket.no` (Norvège), `www.ign.es` (Espagne), `geoserveis.icgc.cat` (Catalogne), `cyberjapandata.gsi.go.jp` (Japon), `maps.six.nsw.gov.au` (Nouvelle-Galles du Sud), `basemap.nationalmap.gov` (États-Unis) (cartes en ligne nationales et régionales)
- `tile.waymarkedtrails.org`, `hiking.waymarkedtrails.org` (superpositions d’itinéraires, Trouver des sentiers)
- `api3.geo.admin.ch` (Trouver des sentiers en Suisse et au Liechtenstein)
- `geodaten.bayern.de` (téléchargement facultatif des sentiers de Bavière)
- `tiles.opensnowmap.org` (superposition facultative des pistes de ski)
- `gps.tile.openstreetmap.org` (superposition facultative des traces GPS)
- `tiles.mapterhorn.com` (ombrage et altitude en ligne, téléchargements d’altitude)
- `tiles.openseamap.org` (superposition facultative du balisage maritime)
- `tiles.openwaters.io`, `tiles.versatiles.org` (carte Open Waters: Seamap)
- `opengeo.ncep.noaa.gov` (radar de pluie facultatif, États-Unis)
- `s3.r1.cloud.eumetsat.int` (radar de pluie facultatif, Europe)
- `view.eumetsat.int` (éclairs facultatifs, Europe et Afrique)
- `gibs.earthdata.nasa.gov` (enneigement et points chauds facultatifs)
- `brouter.de` (fichiers de calcul d’itinéraire, calcul d’itinéraire en ligne facultatif)
- `download.mapsforge.org`
- `arkluz.com`
- `api.open-meteo.com` (météo à votre demande)

Si vous ouvrez des sites tiers de téléchargement de cartes ou GPX depuis le compagnon, leurs propres politiques de confidentialité s’appliquent.

### 2. Suivi en direct facultatif via Arkluz

Lorsque vous lancez le suivi en direct dans le compagnon, l’appli envoie à Arkluz la position GPS, l’horodatage, la précision, éventuellement l’altitude et la vitesse, le niveau de batterie, le nom du groupe, le mot de passe de participation, le nom du participant, les adresses e-mail facultatives de notification et d’alerte, ainsi que les réglages d’alerte d’immobilité.

Si vous ajoutez un itinéraire GPX ou un commentaire, ils sont aussi transmis à Arkluz pour le groupe de suivi. En cas d’échec réseau, l’appli peut conserver temporairement des points GPS en attente sur l’appareil et retenter leur envoi. Les traces et positions de suivi devraient être supprimées automatiquement par Arkluz après 7 jours.

### 3. Transfert de fichiers téléphone/montre

Les fichiers choisis sont transférés entre votre téléphone et votre montre via les canaux de communication Google Wear OS et, dans certains cas, via un transfert HTTP Wi-Fi local protégé par un jeton sur votre réseau local.

Nous n’exploitons pas de service cloud dédié à ces transferts.

### 4. Export du diagnostic à votre initiative

Si vous exportez ou envoyez un diagnostic par e-mail, le contenu choisi est joint à un brouillon ou partagé via l’appli de votre choix. Votre fournisseur de messagerie ou l’autre destinataire choisi gère ensuite la transmission selon ses propres règles.

### 5. Services Firebase facultatifs, s’ils sont configurés dans une version publiée

Le code de GlanceMap prévoit une intégration future facultative de Firebase Analytics et Firebase Crashlytics.

Dans la configuration actuellement examinée, Firebase n’est pas activé et GlanceMap ne lui envoie ni données d’analyse ni rapports de plantage.

Si Firebase est activé dans une version future, Google ou Firebase pourra traiter des événements d’analyse, diagnostics de plantage, métadonnées d’appareil ou d’appli et informations de performances associées, selon les conditions et pratiques de confidentialité de Google. Le formulaire Sécurité des données de Google Play et cette politique devront alors être réexaminés avant publication.

## Partage

Nous pouvons partager des données uniquement si nécessaire aux fonctions que vous choisissez :

- Avec les composants de communication Wear OS / services Google Play qui relient le téléphone et la montre et transfèrent leurs données.
- Avec les fournisseurs tiers auxquels vous faites directement appel pour télécharger cartes, POI, itinéraires ou relief, et avec Open-Meteo lorsque vous demandez la météo.
- Avec Arkluz si vous utilisez le suivi en direct facultatif.
- Avec votre appli d’e-mail ou de partage et son fournisseur lorsque vous envoyez manuellement un diagnostic ou des fichiers exportés.
- Avec Firebase ou Google uniquement si Firebase est activé dans la version installée.

Nous ne vendons pas vos données personnelles.

## Stockage, conservation et suppression

- Cartes importées, fichiers GPX, bases POI, packs d’itinéraires, réglages et données de travail similaires sont généralement conservés localement jusqu’à leur suppression, l’effacement des données de l’appli ou sa désinstallation.
- Les caches temporaires peuvent être supprimés automatiquement ou via les actions de nettoyage intégrées.
- Les prévisions météo, y compris les coordonnées choisies, l’altitude facultative de l’itinéraire, les valeurs prévues et l’heure de récupération, sont conservées dans l’espace privé du compagnon afin de rester disponibles hors ligne. L’appli garde un historique limité (jusqu’à 12 prévisions par zone d’itinéraire et 96 au total), remplace automatiquement les plus anciennes et le supprime lorsque vous effacez les données du compagnon ou le désinstallez.
- L’historique des transferts, les derniers paramètres de téléchargement/import et l’état de l’aide peuvent rester sur l’appareil jusqu’à leur effacement, remplacement ou suppression avec les données de l’appli.
- Réglages de groupe de suivi, mots de passe, réglages d’e-mail, brouillons de commentaires, référence GPX et positions en attente de renvoi peuvent rester sur l’appareil jusqu’à leur effacement, remplacement, envoi, suppression par déconnexion, nettoyage ou suppression avec les données de l’appli.
- Les fichiers locaux de plantage et de diagnostic peuvent rester jusqu’à leur remplacement, effacement ou à la désinstallation.
- Les fichiers de diagnostic préparés pour l’e-mail peuvent rester dans le cache jusqu’à leur nettoyage par l’appli, le système ou vous-même.
- Aucun compte n’étant requis, il n’existe pas de profil cloud lié à un compte à supprimer.

## Sécurité

- L’appli stocke surtout ses données dans des espaces privés et utilise Android `FileProvider` pour le partage contrôlé de fichiers si nécessaire.
- Les requêtes aux fournisseurs tiers utilisent généralement HTTPS dans la configuration actuelle.
- Le suivi en direct vers Arkluz utilise HTTPS dans la configuration de publication.
- Le transfert Wi-Fi local téléphone/montre utilise actuellement une connexion HTTP locale protégée par un jeton sur votre réseau ; il ne doit pas être considéré comme un stockage Internet chiffré de bout en bout.
- Aucune méthode de stockage ou de transmission n’est parfaitement sûre ; les services ou applis tiers choisis ont leurs propres pratiques de sécurité.

## Vos choix

Vous pouvez :

- Accorder ou refuser les autorisations de localisation, de notifications ou de Bluetooth.
- Choisir les fichiers à importer, générer, transférer ou exporter.
- Choisir de créer ou rejoindre un groupe de suivi, lancer/arrêter le suivi, ajouter des GPX/commentaires ou configurer les e-mails de notification et d’alerte.
- Choisir de lancer une capture de diagnostic ou d’envoyer un diagnostic par e-mail.
- Gérer ou supprimer les fichiers locaux, caches et données depuis l’appli ou les paramètres Android.
- Désinstaller l’appli pour supprimer ses données locales sur cet appareil, sous réserve du fonctionnement habituel d’Android et des fichiers exportés ailleurs.

## Enfants

GlanceMap n’est pas conçu comme une appli pour enfants.

## Évolution de cette politique

Nous pouvons actualiser cette politique selon l’évolution de l’appli. La date « Dernière mise à jour » sera modifiée en cas de changement important.

## Contact

Pour toute question ou demande sur la confidentialité :

`Glancemap@protonmail.com`
