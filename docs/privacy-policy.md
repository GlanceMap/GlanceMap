---
layout: default
title: Privacy Policy
permalink: /privacy-policy/
---

# Privacy Policy for GlanceMap

Last updated: 2026-12-25

This Privacy Policy applies to GlanceMap, including the Wear OS watch app and
its Android companion app, distributed under the GlanceMap name and package
`com.glancemap.glancemapwearos`.

Privacy contact: `Glancemap@protonmail.com`

## Summary

GlanceMap is designed to work primarily on your own devices. Most navigation,
map rendering, file storage, settings, and phone/watch transfer logic happen
locally on the watch and phone.

We do not require you to create an account to use the app. We do not sell your
personal data. We do not use your location or files for advertising.

## Data we access and why

### 1. Location data on the watch and companion app

- Precise or approximate location, when you grant permission.
- Used for live navigation, map centering, route guidance, ETA,
  compass/location features, and related foreground GPS features.
- If you choose to use Live Tracking in the companion app, phone location is
  sent to Arkluz to publish your live track for the group you configure. If you
  turn on "Start with REC", this starts with each recording you start on the
  phone and stops when that recording ends.
- Recording, route guidance, and Live Tracking sessions that you start can keep
  using location while the screen is off or the app is not visible. A foreground
  service with a notification runs during that time, and location use for the
  session stops when you end it.
- The companion app can also ask for background location
  (`ACCESS_BACKGROUND_LOCATION`, shown by Android as "Allow all the time"). It
  asks only when you start Live Tracking, so that your shared position keeps
  updating even when the app is closed or not in use. This permission is
  optional: you can decline it and still start Live Tracking, and you can revoke
  it at any time in Android settings. The watch app does not request it.

### 2. Files and user content

- Files you choose to import, open, generate, store, transfer, or export,
  including `.gpx`, `.map`, `.poi`, `.rd5`, and diagnostics files.
- Used to display maps, routes, points of interest, routing data, transfers
  between phone and watch, and optional diagnostics exports.
- These files may contain personal or sensitive information depending on what
  you place in them.

### Health Connect activity sharing

If you allow it in Health Connect and choose to send a recorded activity, the
companion app writes these details of that activity to Health Connect on your
phone, when the recording has them: title, activity type, time and pauses, GPS
route with altitude, distance, elevation gain, active and total calories,
heart rate, speed, cadence, and power. You can allow only some of them.
GlanceMap sends an activity when you ask or, if you turn on automatic sending
in its settings, each new recording once it is saved on the phone. It does not
read Health Connect data. Other apps can read what was written only if you allow them in
Health Connect; their own privacy policies apply. You can change access or
delete this data in Health Connect.

### 3. Device, app, and connection information

- App version, device model, Android/Wear OS version, notification state,
  location/Bluetooth/notification permission state, Bluetooth/Wi-Fi/network
  state, nearby watch information, transfer state, selected watch identifiers,
  and local file metadata such as file names and sizes.
- Used for pairing, transfers, compatibility, notifications, debugging, and
  performance.

### 4. Diagnostics and crash information

- The app can store local crash notes and local diagnostics logs on-device.
- If you manually export diagnostics, the report may include device and app
  details, log lines, crash stack traces, transfer information, timestamps,
  selected file names, and, if diagnostic capture is enabled, location or
  GNSS-related telemetry.
- The optional companion journey diagnostic capture also records coarse feature
  outcomes and capability flags for GPX import, Trip Plan, weather,
  and Live Watch. Those entries deliberately exclude GPX text, route titles and
  identifiers, coordinates, trip notes, planned dates/times, forecast
  values, and live distance, pace, altitude, and ETA values.
- Diagnostics are intended for troubleshooting and are only shared off-device
  when you explicitly choose to send or export them.

### 5. Settings and local preferences

- Preferences such as units, GPS interval, map options, last import or download
  parameters, transfer history, and theme selections.
- Live Tracking settings such as group name, participant password, viewer
  password, participant name, optional notification email addresses, optional
  alert email addresses, no-movement alert interval, draft comments, and
  selected GPX reference.
- Used to remember your setup and improve usability across launches.

## When data leaves your device

Data may leave your device in the following situations:

### 1. User-requested downloads from third-party data providers

When you request online POI, routing, elevation, map-picker previews, or similar
data, the app sends the information needed to fulfill that request to the
selected provider, such as a user-selected geographic area (bounding box),
requested routing tile names, map display tile coordinates, or requested files.

When you request weather in the companion app, it sends the chosen forecast
coordinate and optional route elevation to Open-Meteo. You can use a point on a
GPX route, a location selected on the map or through place search, or explicitly
choose your current phone location. Current location requests ask for foreground
location permission and use a single recent fix; they do not enable background
tracking or recording. Weather is requested only after you choose to load,
select, or refresh it. Current location acquisition stops when you leave the
weather page or the app goes into the background.

Showing weather on the companion map sends a grid of up to 256 coordinates around
your planned activity, or around the middle of the map when none is planned. It
is requested when you turn the layer on, when you open, change, close or hide an
activity while it is on, or when you refresh it; never on a timer, and it is off
each time the app starts.

When you show an online map in the companion app, or compare two of them, the
app requests map images for the viewed area from that map's provider. The
viewed area can include your own location. The Hiking routes, Winter routes,
Ski pistes, GPS traces, Parks and reserves, Wildlife quiet zones and Names
overlays work the same way, also over an offline map. Parks and reserves and
Wildlife quiet zones only ask the services of the countries on the visible map.
The overlays are off until you turn them on, and stop requesting images when
you turn them off. These providers do not receive your tracks or recorded
location.

When you open Find trails in the companion app, it asks Waymarked Trails for
the hiking trails around the area shown on the map, and again when you move
the map to another area. It then asks for the details of trails in the list,
and of a trail you open. Waymarked Trails does not receive your tracks or
recorded location. Where that area reaches Switzerland or Liechtenstein, Find
trails also asks the Swiss federal geoportal (`api3.geo.admin.ch`) for the
SchweizMobil routes of the area, and for the heights along those routes. It
does not receive your tracks or recorded location either. You can switch
either source off with the Source filter.

Where that area reaches Bavaria, Find trails offers to download Bavaria's
official trails. Only when you agree does the app ask the Bavarian surveying
authority (`geodaten.bayern.de`) for that file, which is the same for
everybody: it does not receive the area, your tracks or your recorded
location. Searching the downloaded trails happens on the phone. The app asks
for a newer file only when you tell it to, and you can delete the trails at
any time.

When online routing is on, the companion app sends the points of a route it
has to calculate to BRouter (`brouter.de`). These can include your current
position, for example when a route starts where you are. Snap to trails sends
points of the recording you chose, about one every 200 meters, when the routing
data for its area is not on the phone. Online routing is off until you turn it
on. When it is off, routes are calculated on the phone.

When you turn on the Sea marks overlay in the companion app, the map requests
sea mark image tiles for the viewed area from OpenSeaMap. The overlay is off
until you turn it on, and stops requesting tiles when you turn it off. When
you choose the Open Waters: Seamap map, its style, tiles, fonts and symbols
are requested from Open Waters and VersaTiles for the viewed area. Neither
service receives your tracks or recorded location.

When you turn on Rain radar, Lightning, Snow cover or Heat hotspots on the
companion map, the app requests radar images from NOAA/NWS (United States) or EUMETNET OPERA
(Europe, served by EUMETSAT), lightning images from EUMETSAT, or snow or
hotspot images from NASA GIBS. These requests include the viewed map area, or for the European
radar the parts of the image that cover it, and the image time or UTC day; for snow, the days before it too. The app also asks each service for its latest image time, without a map position. Rain
radar makes no requests while the map shows neither the US nor Europe, and
Lightning none while it shows neither Europe nor Africa.
The requests stop when you turn the overlay off, hide the map, switch to the
3D view, or leave the app. None of these services receives your tracks or
recorded location. The overlays are not offered as offline downloads, but
recently viewed images may remain in the map's cache.

As with normal internet requests, those providers may also receive standard
request metadata such as your IP address, request time, and user-agent or
similar connection information.

With online place/address search enabled, place searches use Photon, including searches that start by themselves when you pause while typing at least three characters. French postal addresses are first tried with IGN Géoplateforme (Base Adresse Nationale), with Photon as a fallback. Photon receives the typed or submitted text and map-centre coordinates to bias results; IGN receives the typed or submitted address and postcode. When online search is on, the companion also sends the forecast point, rounded to about 100 m, to Photon once to name the town or area shown beside the coordinates; the name is saved with the forecast on the phone. Turn off online search to search downloaded POI files only. Search text and addresses are excluded from GlanceMap search diagnostic logs.

The experimental 3D terrain view renders local elevation data, visible tracks and the last location fix on the device. Offline maps are rendered locally; when an online raster map is selected, the map provider receives requests for imagery tiles covering the viewed area. If online elevation is enabled and local elevation is missing, requests for terrain tiles also go to Mapterhorn (`tiles.mapterhorn.com`). Tracks and the location fix are not uploaded to a 3D rendering service.

The companion Library shows a small preview of each online map for the area your map is currently showing, which can include your own location. When a preview comes into view and is not already saved on the device, the app requests that area from the map's provider, even if you never select that map. If a regional map does not cover the area, the preview shows the centre of its own coverage instead. Previews are kept in a limited cache on the device.

Providers used by the current app configuration include:

- `photon.komoot.io` (online place search)
- `refuges.info`
- `overpass-api.de`
- `tile.openstreetmap.org`
- `a.tile.opentopomap.org`, `tiles.openfreemap.org` (also the Names overlay),
  `a.tile-cyclosm.openstreetmap.fr`, `server.arcgisonline.com` (Esri),
  `sgx.geodatenzentrum.de` (TopPlusOpen) (worldwide online maps)
- `tile.tracestrack.com`, `api.maptiler.com` (online maps, only in builds set
  up for them)
- `data.geopf.fr` (IGN maps of France and the Parks and reserves overlay in
  France, French postal-address search)
- `wmts.geo.admin.ch`, `wms.geo.admin.ch` (swisstopo maps, Parks and reserves
  and Wildlife quiet zones overlays in Switzerland)
- `www.lfu.bayern.de` (optional Parks and reserves overlay in Bavaria)
- `kart.miljodirektoratet.no` (optional Parks and reserves overlay in Norway)
- `services3.arcgis.com` (optional Wildlife quiet zones overlay in Tyrol; it is
  asked for all of Tyrol's zones at once, not for the viewed area)
- `mapsneu.wien.gv.at` (Austria), `ags.cuzk.gov.cz` (Czechia),
  `wmtsod1.bayernwolke.de` (Bavaria), `geomap.reteunitaria.piemonte.it`
  (Piedmont), `geoservices.buergernetz.bz.it` (South Tyrol),
  `cache.kartverket.no` (Norway), `www.ign.es` (Spain), `geoserveis.icgc.cat`
  (Catalonia), `cyberjapandata.gsi.go.jp` (Japan), `maps.six.nsw.gov.au` (New
  South Wales), `basemap.nationalmap.gov` (United States) (national and
  regional online maps)
- `tile.waymarkedtrails.org`, `hiking.waymarkedtrails.org` (route overlays,
  Find trails)
- `api3.geo.admin.ch` (Find trails in Switzerland and Liechtenstein)
- `geodaten.bayern.de` (optional download of Bavaria's trails)
- `tiles.opensnowmap.org` (optional ski pistes overlay)
- `gps.tile.openstreetmap.org` (optional GPS traces overlay)
- `tiles.mapterhorn.com` (online hillshade and elevation, elevation downloads)
- `tiles.openseamap.org` (optional sea marks overlay)
- `tiles.openwaters.io`, `tiles.versatiles.org` (Open Waters: Seamap map)
- `opengeo.ncep.noaa.gov` (optional rain radar, United States)
- `s3.r1.cloud.eumetsat.int` (optional rain radar, Europe)
- `view.eumetsat.int` (optional lightning, Europe and Africa)
- `gibs.earthdata.nasa.gov` (optional snow cover and heat hotspots)
- `brouter.de` (routing files, optional online routing)
- `download.mapsforge.org`
- `arkluz.com`
- `api.open-meteo.com` (when you request weather)

If you open third-party map or GPX download websites from the companion app,
those websites operate under their own privacy policies.

### 2. Optional Live Tracking through Arkluz

When you start Live Tracking from the companion app, the app sends GPS position,
timestamp, accuracy, optional altitude and speed, battery level, group name,
participant password, participant name, optional notification email addresses,
optional alert email addresses, and no-movement alert settings to Arkluz.

If you add a GPX route or comment, those are also uploaded to Arkluz for the
live tracking group. If network delivery fails, the app may temporarily store
queued GPS points locally and retry sending them later. Arkluz live tracks and
positions are expected to be automatically deleted by Arkluz after 7 days.

### 3. Phone/watch file transfer

Files you choose to send are transferred between your phone and watch through
Google Wear OS communication channels and, in some cases, a token-protected
local Wi-Fi HTTP transfer on your local network.

We do not operate a dedicated cloud service for these transfers.

### 4. User-initiated diagnostics export

If you choose to export or email diagnostics, the selected diagnostics content
is attached to an email draft or shared using your chosen app. Your email
provider or other selected destination then handles that transmission under its
own policies.

### 5. Optional Firebase services, if configured in a release build

The GlanceMap codebase contains an optional future integration path for Firebase
Analytics and Firebase Crashlytics.

In the currently reviewed app configuration, Firebase is not enabled, and
GlanceMap does not send analytics or crash reports to Firebase.

If Firebase is enabled in a future release, Google or Firebase may process
analytics events, crash diagnostics, device or app metadata, and related
performance information under Google's terms and privacy practices. The Google
Play Data safety form and this policy should then be reviewed again before
release.

## Sharing

We may share data only as needed to provide app features you choose to use:

- With Wear OS / Google Play services communication components used to connect
  the phone and watch and move data between them.
- With third-party providers you directly use for map, POI, routing, or terrain
  downloads, and with Open-Meteo when you request weather.
- With Arkluz when you use the optional Live Tracking feature.
- With your chosen email or sharing app and downstream provider when you
  manually send diagnostics or exported files.
- With Firebase or Google only if Firebase is enabled in the release you
  install.

We do not sell your personal data.

## Storage, retention, and deletion

- Imported maps, GPX files, POI databases, routing packs, settings, and similar
  working data are generally stored locally on your devices until you delete
  them, clear app data, or uninstall the app.
- Temporary caches may be removed automatically or when you use built-in cleanup
  actions.
- Route weather forecasts, including the selected forecast coordinate,
  optional route elevation, forecast values, and fetch time, are kept in
  app-private companion storage so they remain available offline. The app keeps
  a bounded history (up to 12 snapshots for a route area and 96 snapshots in
  total), replaces older entries automatically, and removes it when you clear
  companion app data or uninstall the app.
- Weather shown on the map is kept the same way: the forecast area, its values and
  fetch time, up to 12 forecasts. Clear history on the Weather page deletes it too.
- Transfer history, last-used download or import parameters, and help state may
  remain locally until cleared, overwritten, or removed with app data.
- Live Tracking group settings, passwords, email settings, draft comments,
  selected GPX reference, and queued retry positions may remain locally until
  cleared, overwritten, sent, removed by logout, removed by cleanup, or removed
  with app data.
- Local crash and diagnostics files may remain on-device until overwritten,
  cleared, or the app is uninstalled.
- Diagnostics files prepared for email may remain in app cache until cleaned by
  the app, the system, or you.
- GlanceMap does not require an account, so there is no account-based cloud
  profile to delete.

## Security

- The app primarily stores data in app-private storage areas and uses Android
  `FileProvider` for controlled file sharing where needed.
- Requests to third-party data providers in the current app configuration
  generally use HTTPS.
- Live Tracking requests to Arkluz use HTTPS in the release configuration.
- Local phone-to-watch Wi-Fi transfer currently uses a token-protected local
  HTTP connection on your network and should not be treated as end-to-end
  encrypted internet storage.
- No method of storage or transmission is perfectly secure, and third-party
  services or apps you choose to use have their own security practices.

## Your choices

You can:

- Grant or deny permissions such as location, notifications, and Bluetooth
  access.
- Decide which files to import, generate, transfer, or export.
- Decide whether to create or join a Live Tracking group, start/stop Live
  Tracking, add GPX/comments, or configure notification and alert emails.
- Decide whether to start diagnostics capture or send diagnostics by email.
- Manage or delete locally stored files, caches, and app data from the app or
  Android system settings.
- Uninstall the app to remove locally stored app data from that device, subject
  to normal Android behavior and any files you exported elsewhere.

## Children

GlanceMap is not designed as a children's app.

## Changes to this policy

We may update this Privacy Policy as the app changes. We will update the
"Last updated" date when we make material changes.

## Contact

Privacy questions or requests can be sent to:

`Glancemap@protonmail.com`
