# Phone offline map data downloads

## MBTiles on the phone

The phone Library imports raster and vector `.mbtiles` files as well as Mapsforge `.map` files.
They are phone only: no screen sends one to the watch, which reads Mapsforge maps.

**What is accepted.** A raster file must declare PNG, JPEG or WebP in `format` and hold a
readable 256- or 512-pixel tile. A vector file (`format` `pbf` or `mvt`, or `vector_layers` in
`json`) must list its layers in `json` `vector_layers` and hold at least one tile; its tiles are
not decoded, MapLibre reads them. `readMbtiles` checks the metadata and the first tile, not the
whole file. A `.zip` is never a map: import, folder sync, discovery and storage moves ignore it.
A damaged file is refused and left in place; Android's default handler would delete it.

**Vector styles.** The file carries no style, so `prepareMbtiles` picks one from the layer ids
(`mbtilesVectorScheme`). Files with the OpenMapTiles core layers (`transportation`, `water`,
`place`, and `landcover` or `landuse`), such as Tilemaker or Planetiler extracts, get the
bundled outdoor style in `assets/mbtiles-vector/style.json`: OSM Bright adapted by
`third_party/osm-bright-gl-style/make-outdoor-style.py`, with trails coloured by `foot` and
`bicycle`, tracks, peaks with `ele`, rock, wetland and protected areas. Labels read `name:latin`,
else `name`, and filters tolerate missing optional fields such as `rank`, `admin_level` or
`intermittent`. Its glyphs (Noto Sans Regular and Bold, Latin, Latin Extended, Greek, Cyrillic
and punctuation) and a reduced sprite ship as assets and load through `asset://`, so the map
needs no network. OpenMapTiles has no contours; the phone draws them from its own elevation data (see
"Contours and hill shading on MBTiles" below). Any other scheme gets
`mbtilesPlainVectorStyle`: each layer as neutral areas, lines and small circles, with no labels,
glyphs or sprite. Per-file custom styles are not supported. The credit line adds the OSM Bright
CC BY 4.0 credit when the outdoor style draws the map.

**Where it opens.** `bounds` is optional. Without it, `mbtilesTileBounds` takes the area of the
tiles at the highest zoom, since many files add a coarse world map at low zooms. It uses
sorted one-row lookups, which SQLite answers from the tile index, in at most 16 columns. A
file over 64 MB without an index opens at its first tile instead, because each lookup would
read it whole. If no area can be found, the camera stays where it was. A base map also opens
no further out than its lowest level, where it would be empty. Beyond its highest level,
MapLibre enlarges that level's tiles.

**Large files.** The file is stored once and MapLibre reads it in place; selecting it writes
only a small style file to the cache. Linked-folder sync remembers each `.mbtiles` by address,
size and modification time (`MbtilesFolderMemory`), so an unchanged one is neither read nor
copied again at every start, whether it was stored or refused. Providers that report no size
or date are checked each time. `.map` files keep their check by content. A version that
accepts more kinds of MBTiles must use another preferences file there, or files refused
before would stay refused: accepting vector files moved it from `phone_map_folder_mbtiles` to
`phone_map_folder_mbtiles_v2`, and the old file is deleted.

**On the map.** Raster and vector files behave the same. MapLibre shows these maps offline in either map slot, with the usual camera,
GPX, POIs, location and comparison. An activity flyover plays on them in 2D, and sea marks can be
shown over them, as can rain radar and heat hotspots while the phone has internet (see
[live conditions](live-conditions-investigation.md)). On a vector map, sea marks sit above the
style's labels, and the comparison slider fades every style layer. Themes, slope, 3D and elevation or routing downloads stay
for Mapsforge maps only, and no online hillshade is requested; vector maps in the bundled style get local contours
and hill shading instead. The file's `attribution` is
shown as text and http(s) links: `mbtilesCredit` drops all other markup.

`MbtilesMetadataTest`, `MbtilesMapLibreRenderingTest` and `MbtilesPlaybackTest` check real files,
rendering (raster, and vector with the bundled and the plain style) and the flyover on an
emulator or device, with files the tests write themselves.

### Contours and hill shading on MBTiles

Vector MBTiles in the bundled OpenMapTiles style (`PreparedMbtiles.drawsRelief`) get contour lines and hill
shading made on the phone from the `.hgt` files it already has: the bundle's Standard (3″) or Detailed (1″)
terrain, read through `PhoneElevationRepository`. Nothing is downloaded for them. Raster files and the plain
vector style are left alone. `MbtilesRelief` owns the feature and is called from `MbtilesMapContent`.

- **When.** The Layers panel's Contours shortcut (`PhoneMapSettings.contoursEnabled`, on by default) turns both on
  and off. It is greyed with its reason on raster files and on vector files in another scheme, which draw none
  (`PhoneMbtilesKind`, read in the background from the metadata table; until then the shortcut stays usable).
  They need elevation data. The shortcut is also greyed when no usable elevation file covers any part of the map's
  area, and its reason points to the map's download in the Library: `rememberMapHasElevation` asks the same coverage
  count as the map's elevation badge (`phoneLibraryMapHasElevation`), in the background. A map covered in part keeps
  the shortcut; where no `.hgt` tile covers the view, or below the first zoom, nothing is drawn and no message shows.
  The older `hillShadingEnabled` setting has no control in the app and is not used here. Night mode dims
  them with the rest of the map (`PhoneMapNightDim`); MBTiles has no dark style. The A/B blend fades them.
- **Contours.** A MapLibre `CustomGeometrySource` (`MbtilesContourProvider`) asks for one tile at a time on
  MapLibre's worker threads, from zoom 12 to 15, and enlarges zoom 15 beyond. MapLibre keeps the tiles it has,
  so rotating draws nothing new, and drops queued tiles that leave the view before they start. Each tile samples
  a grid evenly spaced in Mercator over its exact bounds, about one point per DEM sample (33 to 257 a side,
  `contourGridSize`), with bilinear reads that skip void samples (`DemReliefElevations`). `traceContours` runs
  marching squares, joining segments through the edges they cross and resolving saddles by the cell mean; a
  cell touching a void is skipped, so lines stop there without spikes. One Chaikin pass smooths each line
  (`smoothContour`): points move at most a quarter of a segment and open ends stay put, so lines of
  neighbouring tiles still meet at the shared edge. Traced tiles stay in `ContourTileCache`, an LRU bounded to
  about 600 000 points (≈10 MB), keyed by tile, interval and DEM fingerprint.
- **Intervals.** 50 m at zoom 12–13, 20 m at 14, 10 m from 15 (`contourIntervalMeters`). Index lines every
  100 m, or every fifth line when that is wider (250 m at 50 m), are drawn thicker and carry their elevation
  along the line from zoom 14.
- **Layer order.** Hill shading, then thin lines, then index lines go just under the style's first waterway
  layer: above land cover and land use, below water, roads, buildings and boundaries. Elevation labels go under
  the style's first label layer, so every road, water and place label wins a collision. Colour `#a0662f`.
- **Hill shading.** MapLibre's `raster-dem` source has no custom protocol on Android, and HTTP requests stop
  when the phone reports no network, so `MbtilesHillshadeTiles` writes 256-pixel terrarium PNG tiles under
  `cacheDir/mbtiles-relief-dem/<fingerprint>/` and the source reads them through `file://`, from zoom 9 up to 11
  (Standard) or 12 (Detailed), enlarged beyond. Each time the camera settles it writes the visible tiles at the
  zoom MapLibre will ask for, then a one-tile ring, off the main thread; a new settle cancels the previous pass.
  MapLibre never asks again for a tile it found missing, so when a pass wrote a tile in view,
  `MbtilesHillshadeLayers` adds a fresh source and layer transparent under the shown one and swaps them when the
  map is idle. Voids and the area beyond the data repeat a neighbouring value of their row, so no cliff shows at a data
  edge; tiles with no data are never written. The layer uses the online hillshade's paint
  (`MapLibreHillshade.kt`): exaggeration 0.35, black shadows, white highlights. The folder is trimmed to 96 MB,
  oldest first.
- **Fingerprint.** The DEM files' paths, sizes and dates, hashed, name both caches: the session's terrain data
  version starts again at each launch and would let tiles from older files be reused.
- **Credit.** While drawn, the map's credit line adds Mapterhorn when Standard, Detailed or Fine files are on the
  phone, since all three are now built from Mapterhorn. Older unmarked Standard or Detailed files from Mapsforge
  DEM3 or Mapzen are credited the same way until they are updated. Files imported by hand have no known source.
- **Telemetry.** One `[PhoneMbtilesRelief]` line per settle in the debug capture: contour tiles traced, cache
  hits and milliseconds, and hillshade tiles generated, found and milliseconds, and whether the source was
  refreshed. No coordinates or tile numbers.

No timing has been measured yet. To check on a Galaxy S8: smooth panning and zooming with contours on, rotation
(no new work in the telemetry line), Standard against Detailed terrain, an area without DEM, night mode, memory
over a long session, and whether the hill shading flashes when a new area appears.
`ContourTracerTest`, `ContourTilesTest`, `TerrariumTilesTest` and `MbtilesReliefCountersTest` cover the pure parts.

## Elevation and routing for offline maps

The phone library shows small elevation and BRouter status badges on each installed
map row, `.map` and `.mbtiles` alike. Either badge, or "Download elevation and routing" in the row's menu,
opens the same download choices. The choice starts the existing offline-bundle foreground service with the local
map filename and only the requested data components. Map bounds determine tile
coverage; the map and POI files are never fetched by this action. Existing valid
tiles are reused and remain shared across maps.

If the map belongs to a known OpenAndroMaps bundle, its existing bundle metadata is
updated. For an independently imported map, a stable local operation identity lets
the service persist, pause and resume without inventing a downloadable map URL or
adding a synthetic catalog bundle.

An MBTiles map's area comes from `readMbtilesCoverage`: its declared `bounds`, or the area of its tiles when it
declares none or the whole world, as files made for a small area often do. The area stays unknown, and nothing can
be downloaded, for a map that really covers the world or a file over 64 MB without a tile index: unlike where the
map opens, a guess here would download the wrong files. The completed files live in the normal elevation
and routing stores and the library refreshes coverage on completion. A saved or
active offline download must be finished or cancelled before another is started.

Badges count only elevation and routing files that pass the integrity check
(elevation archives are decompressed, routing indexes read). Results are kept in
`noBackupFilesDir/phone-offline-data-checks.json`, keyed by path and reused only
while size and modification time are unchanged, so later app starts re-check only
new or changed files; removed files are dropped and an unreadable cache is simply
rebuilt. Files without a valid cached result are checked first, four at a time (each check
reads only its own file, so the results are the same as checking one by one); the listing
then reads the cached results. This mostly shortens the first scan after a reinstall, when
the cache is empty and every `.hgt.gz` tile is decompressed again. Library scans run one at
a time: a refresh that supersedes a running scan stops it at the next file, and the next
scan reuses the checks already made. The linked elevation folder's scan, which runs at each map start, uses the same
results for the tiles already installed, so it decompresses only new or changed ones; a damaged tile is still replaced
from the folder, and a damaged tile in the folder is still rejected.

### Data already on the phone

The download dialog counts elevation the way the downloader does: only tiles in the selected elevation source's
own folder (`elevation/<source id>/`) count towards that source, and the dialog's elevation line names the source.
Tiles found only in another folder (another source or an import) are mentioned below it and still turn the badge
green, but they do not stop the selected source from downloading its own copy. When nothing selected is missing,
the dialog says everything is already on the phone and the download button stays off.

Files a server answered 404 for are remembered in `PhoneOfflineUnavailableTiles` (preferences
`phone_offline_unavailable_tiles`): per elevation source and for routing, shared by every map, including single
maps that keep no bundle record. Installed bundles' own lists are read too. Remembered files are skipped on later
runs and never keep a map looking incomplete: the badge reads "available (n/m), k not offered by the server". A
file is forgotten once it is downloaded. When the selected kinds have remembered files, the dialog offers a switch
to ask the servers for them again; it sends `PhoneOfflineBundleRefreshForces.retryUnavailable`.

One download run decompresses each elevation tile at most once, and not at all when the shared check cache
(`PhoneOfflineDataCheckCache.shared`, the same file the Library uses) already knows it. The run checks the tiles
first, shown as "Checking files" with a percentage and no byte count, and the download step works
from that result; a tile the server does not have no longer triggers a check of every tile. A downloaded tile is
still fully checked as a `.part` file before it replaces anything, and a damaged tile is downloaded again. The
download logs `event=dem_check` and `event=dem_complete` (counts and duration only: reused, downloaded, known and
newly unavailable).

`PhoneOfflineBundleFileChanges` compares the size and modification time of every installed map, POI, routing and
elevation file between the start and the end of an operation. When nothing changed, the finished popup says
nothing was downloaded, the notification says the data is up to date, and the map screen neither reloads the map
nor re-reads the POI files (`bundleWithChangedFiles`). The Library scans again whenever a download stops being
busy, so newly remembered unavailable files show at once.

A stopped download goes on from its `.part` file, except when the server's `Last-Modified` is later than that file's
date: the server has a new version, and the two halves would not fit together, so it starts again. This holds for
bundle files and routing segments, which are replaced on the server every night (`HttpURLConnection.isNewerThan` in
`com.glancemap.trailcore.download`).

### Elevation files built from Mapterhorn

Both elevation choices are built on the phone from Mapterhorn's 512-pixel Terrarium WebP tiles
(`tiles.mapterhorn.com`): Standard reads zoom 10 and writes a 1201 × 1201 (3 arc-second) tile, Detailed reads
zoom 11 and writes a 3601 × 3601 (1 arc-second) tile. The files keep their names, folders and containers
(Standard `elevation/mapsforge_dem3/N45/N45E006.hgt.zip`, Detailed `elevation/mapzen_skadi_1s/N45/N45E006.hgt.gz`),
so everything that reads HGT is unchanged. The shared converter lives in `trailcore`
(`com.glancemap.trailcore.dem`): `MapterhornHgtPlan` lists the Mapterhorn tiles a 1° tile needs (about 15 for
Standard, 40 to 60 for Detailed), `MapterhornHgtConverter` resamples them bilinearly onto the HGT grid (rows north
to south, big-endian 16-bit, −32768 for void; Mapterhorn's sea is 0 m) one band of tiles at a time, and
`MapterhornHgtStaging` keeps the downloaded tiles in `.<file name>.tiles/` next to the target, so a stopped
download resumes with the tiles still missing. `PhoneMapterhornDem.kt` downloads them one after another through
the bundle HTTP client (same retries, `.part` resume and cancel) and logs `event=dem_build`. A Mapterhorn tile that
answers 404 is treated as void; a 1° tile with no land (sea only) or no tile at all is remembered as not offered,
like a 404 used to be.

Neighbouring 1° tiles need the same Mapterhorn tiles along their common edge. `MapterhornSharedTiles` keeps those
between two builds, for the phone and the watch, so each is downloaded once per run. They wait in one hidden
`.<job>.tiles/` folder in the source's root (on the phone `.bundle.tiles/`):

- A build moves the tiles it needs from there into its own staging folder. Only after its elevation file is
  converted, so with every tile decoded, does `staging.clear()` hand on those that a tile still to be built in this run
  needs, and delete the rest. A Mapterhorn tile is therefore only ever in one place, an unreadable one is deleted
  and never handed on, and the last build of a run leaves nothing. The folder holds at most the edges of the 1° tiles
  still to come.
- Notes of tiles the server does not have (`.404`) are shared the same way.
- A stopped run leaves the folder for the next attempt, like the staging folders. On the phone the next finished
  elevation download of that source empties it. "Clear partial files" counts and deletes staged and shared tiles too.
- A forced 1° tile empties the folder first, so it takes no kept tile, and none is kept for it. Updating several
  1° tiles by force therefore still downloads their common edges twice.
- The phone builds one 1° tile at a time. On the watch a map download, the elevation download for one map and online
  elevation can run together, so each has its own folder (`bundle`, `map`, `online`).

Ten 1° tiles in a 2 × 5 block (N45–N46, E002–E006) take 135 requests instead of 190 for Standard, 493 instead of
594 for Detailed and 1,972 instead of 2,170 for Fine.

Each built file carries a marker, the ZIP archive comment or the gzip header comment
`glancemap-dem source=mapterhorn version=1 zoom=N`. Files downloaded earlier from Mapsforge DEM3 or Mapzen/AWS Skadi
have no marker and keep working.

### Fine elevation (phone only)

A third choice, Fine (`PhoneOfflineDemSource.FINE`, folder `elevation/mapterhorn_fine/`), keeps Mapterhorn's zoom-12
tiles (about 13 m per pixel at 45°N) instead of converting them: `PhoneFineDemMbtiles.kt` stores the downloaded WebP
tiles of one 1° tile in one MBTiles file (`N45/N45E006.mbtiles`, TMS rows, metadata `encoding=terrarium`, the
source marker as `description`), about 25 to 40 MB per tile and 2 to 3 GB for the Alps. It is chosen where Standard and
Detailed are, downloads with the same staging, resume, progress, unavailable memory and deletion, and is listed in
the Library's elevation section with its size. A file is checked by its SQLite header and counts as current in
"Check for updates".

The same staged tiles also build the Standard `.hgt.zip` when that file is missing or from an earlier source
(`installFineDem`), so Mapsforge hill shading, the watch and recording, which read HGT only, still have data there.
Transfers to the watch accept HGT files only, so they never send `.mbtiles`. With Fine selected, HGT readers prefer
Detailed, then Standard (`PhoneElevationStore.readDirectories`).

`PhoneFineElevation` reads the files (read-only SQLite, 16 decoded tiles of 1 MB, bilinear across tile edges in
`phoneFineElevationAt`). `PhoneElevationRepository` takes it only where it is built with `includeFine = true`: the
map's elevation readings and measure (`PhoneMapFileServices`), 3D (`PhoneWorldWindSurface`) and the offline slope
overlay (`PhoneMapsforgeTerrainLayers`). There Fine wins where it has data and the HGT files fill its gaps and the
tiles it does not cover; `loadTile` returns `PHONE_FINE_DEM_TILE` (no samples, Fine's axis of 5,825 per degree) for a
covered tile so grid readers sample through `elevationAtUsingTile`. Recording builds its repository without Fine, so
recorded elevation is unchanged. MapLibre and MBTiles maps draw no local hillshade from Fine yet.

### Check for updates

When some of a map's elevation tiles (selected source) or routing files are on the phone, or are known to be
missing at a server, the dialog offers "Check for updates". It runs only when tapped, sends HEAD requests for
routing files (four at a time, through its own HTTP client so Stop never touches a running download) and
downloads nothing. Elevation files are not asked about, because no server holds the built file: one without the
current Mapterhorn marker (an earlier download) counts as changed and is offered with "Download updates", and one
with it is current. Stop, or
closing the dialog, cancels the check and disconnects its requests.

Each answer is compared with `PhoneOfflineRemoteFileRecords` (preferences `phone_offline_remote_files`): the ETag,
Last-Modified and length the server sent when the phone downloaded the file, kept per file URL so a tile shared by
several maps has one record. A record only applies while the local file keeps the size and modification time it
had when it was installed. Elevation downloads used to record it; routing downloads go through
`BRouterTileDownloader`, which does not expose response headers, so routing files have no record.

A file without a record (routing, and tiles downloaded before records were kept) is compared by size and date:
the phone stores the server's file unchanged, so a different length means a different file; the same length
counts as current only when the server's Last-Modified is not later than the local file's modification time,
which is when it was downloaded. Otherwise the file is unknown: the dialog says it cannot be compared and offers
"Download them again", never a silent download or an "up to date" claim. A file found current this way keeps the
server's answer as its record. Files the servers did not have are asked about again; one that is now available
is downloaded with the updates.

The results are: up to date; N files newer on the server or now available, with "Download updates"; files that
cannot be compared; or "could not reach the server" when any request failed. "Download updates" starts the normal
map data download with only those files forced (`forceDemTileIds`, `forceRoutingFileNames`). A forced tile or
routing file is downloaded to a temporary file and fully checked before it replaces the old one, which stays
usable until then. Routing files are refreshed one at a time through a one-file area, then the normal routing
pass reuses every other file. The check logs `event=map_data_update_check` with counts per result and the
duration only.

The storage icon beside the "Offline maps" header opens the Offline data screen
(areas, elevation and routing files), where shared files are imported and deleted.

The map screen registers its file and folder pickers through `PhoneMapFilePickers.kt`.
`PhoneMapFolderActions.kt` connects their results to the existing map, elevation, routing,
and GPX folder operations; the sources retain ownership of persisted folder permissions.
`PhoneMapContentOperations.kt` coordinates map, GPX and POI rename and delete operations from
the map panel, including refreshing selections and bundle metadata after storage changes.
A GPX folder file is read in place, so renaming or deleting it changes the user's own file. Its delete popup
therefore offers two choices: Remove from Library, which keeps the file and records it in `PhoneGpxHiddenFiles`
so every folder scan leaves it out, and Delete file. A read-only folder offers only the first. Route sources
settings show how many files are hidden and bring them all back; changing or clearing the folder also forgets
them. Deleting a Library folder still deletes the GPX folder files inside it, with a warning. Map and POI
folders are import sources: deleting in the app removes only the app's copy, which a later folder scan imports
again. A folder that cannot be read, such as one on an SD card that is not mounted yet, stays linked in all five folder
settings: the scan reports the error and the next one tries again. Only clearing the folder forgets it.

`PhoneGpxFolderSource` keeps the last GPX folder scan for the app process
(`PhoneGpxFolderScanCache`). Opening the map or Library again reuses it while a single query of the
folder's direct children (id, name, type, modified time, size, flags) gives the same fingerprint, and
logs `scan_reused` instead of `scan_started`/`scan_completed`. Selecting a folder and the manual GPX
folder refresh always rescan; selecting, clearing, renaming and deleting forget the kept scan. A failed
scan, or a provider that cannot answer the children query, is never reused.

Selections store only the managed map filename. On restore, the file must be a
local `.map` name and a local-operation identity must have the expected format; the
downloader validates the actual map before reading its bounds. Standard bundle
selections without this field remain compatible with saved operations from older
versions. Paused map-data operations expose only data settings: they cannot turn
on map or POI downloading.

## Region download entry

The Library Maps tab's Download map, in its ⋮ menu and below the list, opens the region download dialog directly.
The dialog names its catalog under the title ("Maps from OpenAndroMaps", linking to the
OpenAndroMaps download page). Below the area list, a collapsed "Other map websites"
section lists the remaining recommended Mapsforge sites, the same list as Send to watch
(`rememberMapDownloadSources`). Those sites give the user a map file, which they then add
with Import map. While the section is open, the area list shrinks from 360 dp to 180 dp
so the dialog keeps fitting on screen.

## Rendered tile cache

Offline map and theme changes open the replacement map file and tile cache and prepare
the theme on an I/O dispatcher. The existing offline layer stays visible during that
preparation. Layer attachment and camera updates run on the UI thread after preparation.
A superseded request or disposed map view releases the unused resources. An uncached
viewport can still fill tile by tile after the replacement layer attaches.

The phone Mapsforge base and comparison layers keep rendered tiles in a persistent
disk bucket named `phone-offline-<map hash>-<theme hash>`. The map part is the
installed file revision. The theme part covers the theme, style, enabled overlays and
external theme revision, plus the tile pixel size and app version code, so a density
change or an update to a bundled theme never reuses differently styled pixels. A
recreated map surface, a returning screen or a restarted process for the same
map and theme reads the existing tiles instead of re-rendering the viewport.
A saved tile is never redrawn because of its date: Mapsforge 0.30.0 compares it with the
map file, but only queues a stale tile that the cache no longer holds. A change to what
tiles show therefore needs another cache name, or the old tiles removed.

A tile is only saved when its map data could be read. Closing the map, or interrupting a
render thread when a layer is removed, makes the read return nothing; Mapsforge still draws
that tile, blank, and stores it. `PhoneMapsforgeTileMapFile` reports the failed read and
`PhoneMapsforgeTileCache` then keeps the tile in memory only, so the next opening draws it
again. Blank tiles saved before this stay until their bucket is removed or the app version
changes: nothing tells them apart from a tile that is empty on the map.

Buckets were first non-persistent: Mapsforge deleted them on every layer
destroy, so every surface creation was a cold render. Phone captures from November 2026
showed 36 of 36 first-visible-tile events as `cold_render` and none as `warm_cache`,
including reopenings of the same cache id seconds apart. The time from first draw to
first visible tile ranged from 0.25 s to 4.4 s, with the long end at zoom 8.

Mapsforge rebuilds the index of a reopened bucket on a background thread, and its
render workers never check the cache before rendering. Tiles requested before that
index catches up would be rendered again. For the first
`PHONE_MAP_DISK_INDEX_FALLBACK_MS` (10 s) after opening, the drawable cache checks the
tile file directly (`<bucket>/<zoom>/<x>/<y>.tile`). A tile found on disk is decoded
into the memory cache, so it is drawn instead of queued. An unreadable file is
skipped for that tile, which is then rendered normally. During this window each
missing visible tile and its parents costs one file check per frame.

Debug captures record, per renderer:

- `tile_cache_created ... persistent=true diskFallbackMs=10000`.
- `first_visible_tile_warm_cache` or `first_visible_tile_cold_render`, with `zoom`,
  `firstDrawToTileMs` and `drawableAtFirstDraw`.
- `viewport_tiles_complete` each time the visible tiles become fully drawable. It
  carries `first` (the first viewport after opening), `fillMs` (from first draw, or from
  the first sample with a missing tile), `visible`, `drawableAtStart`, and the cache
  counters `renderedTiles`, `diskReads` and `diskReadFailures`. Coverage is sampled on
  every draw while a fill is timed. When the map stops rendering mid-fill (the app goes
  to the background or the surface is hidden), that fill is dropped instead of being
  timed across the pause. If tiles are still missing on return, a new fill is timed from
  then and logged with `afterPause=true`; otherwise `afterPause=false`.
- `tile_cache_retention` with bucket count and bytes before cleanup, deleted buckets,
  and bytes after.

The runtime report adds "Tile cache persistent", "Tiles rendered into cache", "Tiles
reused from disk during index", "Disk tile read failures" and "Disk index fallback
active".

### Zoomed far out

The map stays visible at every zoom level the app allows, smaller and smaller. A Mapsforge
file can announce level 0 in its header while its shapes start later (level 4 in the
Freizeitkarte map of Andorra), so tiles further out were blank and the map disappeared.
`PhoneMapOutlineZoom` is the `MapCallback` of `PhoneMapsforgeTileMapFile`: a tile below the outline level
is read at the outline level instead. The theme still sees the tile's real zoom.

- **Outline level.** The first level with land or sea (`Parameters.POLYGON_EXCEPTIONS`:
  `natural=sea`, `natural=nosea` and the Freizeitkarte equivalents). Other shapes can start
  earlier without being drawn by the theme, so they only count in a map without land or sea
  tags. If land starts after other shapes, the levels between also gain the land.
- **Unchanged levels.** The outline level and every later one are read as asked, and so is a
  map whose outline is at its first level.
- **Limit.** Levels 0 to 7 are searched (`PHONE_MAP_OUTLINE_ZOOM_MAX`). A map with nothing
  there stays blank when zoomed out: reading more detailed levels for a tile that covers the
  whole map would cost too much time and memory.
- **Cost.** Nothing at opening. The first tile below level 7 searches on a render thread, in
  its own `MapFile`, and the result is kept until the map or theme is opened again. A tile
  further out reads at most the whole map at its outline level, as a screen showing the whole
  map at that level already does. A debug capture logs `map_outline_zoom zoom searchMs`; no
  phone timing has been measured yet.
- **Tiles saved before.** The cache name only changes with the app version, so an existing
  bucket could still hold the blank tiles. Its first opening removes the levels below the
  outline and leaves a `.far_out_outline` marker; other tiles are kept. That opening searches
  the level right away, on the I/O dispatcher, if the bucket holds levels 0 to 6.

The 3D view and the watch open their maps separately and do not have this.

### Tiles per screen and render order

Mapsforge's frame buffer is the view times an overdraw factor, squared to its
diagonal so the map can rotate. With the default 1.2, a 720x1336 phone view needs
16–25 tiles of 512 px per screen, against 4–9 on a 466x466 watch. At about 9 tiles per
second, a new phone area took roughly 2.5 s to fill. The phone now uses an overdraw
of 1.0 (`PHONE_MAPSFORGE_OVERDRAW_FACTOR`). The square still covers the view diagonal,
so rotation keeps full coverage, and the same view needs 9–16 tiles. Less of the map
beyond the screen edge is rendered ahead of a pan. The `mapview_render_ready` event
logs the `overdraw` in use.

Mapsforge never drops a waiting tile job: after a zoom it only lowers the priority of
tiles of the previous levels, and its workers render them once the screen is done. A
December 2026 capture on a Galaxy S8 Active zoomed from 15 out to 5 and back to 14; the
queue grew to 82 jobs, and while zooming back in about 5 tiles finished in 6.5 s, as
the workers spent seconds on each country-scale tile left behind. When the drawn zoom
changes, the phone tile layer now takes every waiting job out of the queue and adds
back only those of the new zoom level (`dropPhoneMapTileJobsOutsideZoom`); the next
draw queues the visible tiles as before. Re-adding also makes Mapsforge reschedule the
kept jobs for the new position, which the earlier one-job requeue was for. Tiles
already being rendered cannot be stopped, so up to one tile per render thread still
finishes after a zoom. The layer logs
`tile_queue_reprioritized fromZoom toZoom pendingJobs droppedJobs keptJobs`.
`viewport_tiles_complete` also reports `renderedDuringFill` and `tilesPerSec` for
device comparisons. The watch renderer keeps the one-job requeue.

Mapsforge renders a layer's tiles on one thread by default (`Parameters.NUMBER_OF_THREADS`).
The same capture filled the screen at 2–8 tiles per second on an 8-core phone, so phones with
four cores or more now render with two threads per layer (`phoneMapsforgeRenderThreads`); a
compared offline map has its own two. Each worker holds its own tile bitmap while drawing, so
this costs a little memory; compare `tilesPerSec` before and after on the device.

### Comparison rendering

Tiles of both maps stay in Mapsforge's 16-bit format while two maps are compared. Only the
comparison view needs transparency, so it draws into its own 32-bit frame buffer
(`PhoneMapsforgeAlphaFrameBuffer`). Mapsforge's process-wide 32-bit switch is not used: it
halves how many tiles of both maps fit in memory, and Mapsforge cannot reuse a 16-bit bitmap
to decode a 32-bit tile, so it drops that stored tile and renders it again.

Changing the comparison's map or theme reuses its view, so the previous layer stays visible
until the replacement is prepared. A new layer gets the current blend before it is attached.
The map that follows the other one takes position and bearing in a single update; as two
updates, Mapsforge could draw a frame with labels and symbols turned to the wrong bearing.

### Upright names (experimental)

By default Mapsforge draws names, peak and hut symbols into each tile, so they turn with the
map. "Keep offline map names upright (experimental)" in the map display settings
(`PhoneMapSettings.offlineUprightLabelsEnabled`, off by default) switches the base map to
Mapsforge's own label layer instead. The setting reaches the renderer as
`PhoneOfflineThemeConfig.uprightLabels`, so turning it on or off reloads the base layer like a theme
change, without a restart. Off, the tile layer, cache key and layer list are exactly as before.

On (`PhoneMapsforgeLabelPlacement.LABEL_LAYER`), the tile layer renders tiles without names and
keeps them in its label store, and a `LabelLayer` sharing that store sits just above the tiles.
Hillshade and relief go between the two; GPX tracks go above the names. With
`Parameters.ROTATION_MATRIX` (Mapsforge's default), layers draw unrotated and the frame buffer
turns the whole image. The label layer draws each point name counter-rotated by the bearing of
that frame, and turns each road or river name so it reads left to right, so names end up
upright. Collisions are resolved for the whole view with the bearing taken into account.

What to expect:

- Names are upright only as of the last layer redraw. During a two-finger rotation the
  displayed frame is turned to the live bearing, so names lean slightly until the next redraw.
- Which names fit is worked out again only after the map has turned by more than 5 degrees
  (`PhoneUprightLabelLayer`). Mapsforge itself repeats this comparison of all visible names for
  every bearing change, on the drawing thread, which made heading-up slow. Between two choices
  names stay upright but may briefly touch, and they can appear and disappear while rotating. The density can differ from the in-tile names, which are resolved per tile.
- Tiles without names have their own disk bucket (`:upright-labels` in the theme part of the
  cache id): the first use of each map renders cold. A tile read from disk has no names in the
  label store yet, so Mapsforge reads its names again from the map file (a labels-only job), and
  they can appear a moment after the tile.
- The comparison map keeps names in its tiles, so they fade with its opacity.

It has not been validated on a device. Things to check: point and road names while rotating,
smoothness, first-render delay and memory.

### Memory tile cache

Each phone renderer keeps decoded tiles in a first-level memory cache ahead of the disk
bucket. Mapsforge pins the visible tiles and evicts every other tile beyond the first-level
capacity. The heap budget is 1/16 of the maximum heap, capped at 32 MiB (1/20 and 8 MiB on
constrained devices). Phone tiles scale with density, to about 672 px on a 1080x2400 phone and
768–896 px on denser screens. That budget held about one screen of tiles or less. Panning back
or zooming out and in then read the tiles from disk or rendered them again.

On devices that are not memory-constrained, the capacity is at least two screens of tiles
(`PHONE_MAP_SCREENS_RETAINED`). The floor is limited to 64 MiB of tile pixels
(`PHONE_MAP_SCREEN_FLOOR_CAP_BYTES`) and never lowers a larger heap-based capacity. One screen is
the worst-case tile count over the display diagonal times the overdraw, plus one tile per
axis (`phoneMapsforgeTilesPerScreen`): 25 tiles for 1080x2400 at 672 px. The display size is
used because the base layer can be prepared before the view is laid out. Constrained devices
keep the heap budget only. `tile_cache_created` logs `tiles` and `tilesPerScreen`. "Configured
cache memory budget bytes" in the runtime report includes the floor.

Tile bitmaps live in native memory on every supported Android version (API 26+), so the Java
heap does not limit them. When the device reports its total RAM, a regular phone keeps six
screens instead (`PHONE_MAP_SCREENS_RETAINED_WITH_RAM`), about the levels of a zoom out and back
in. Those pixels are limited to 1/32 of total RAM and 96 MiB, never below the 64 MiB two-screen
cap, and the tile maximum of 256 still applies. A December 2026 capture on a Galaxy S8 Active
(4 GB, 25 tiles of 512 px per screen) held 50 tiles, so returning to an earlier zoom decoded its
tiles from disk on the draw thread; it now holds 150 (75 MiB). Constrained devices and an
unknown RAM size keep the earlier capacity. `PhoneMapsforgeTileCacheMemoryPressure` drops the
cache back to the two-screen capacity (`pressureFirstLevelTiles`) the first time Android reports
memory running low in the foreground, the app reaches the background list, or `onLowMemory`;
hiding the UI alone keeps it. The evicted tiles stay in the disk bucket. The cache stays at that
size until the renderer creates a new one. `tile_cache_created` adds `pressureTiles` and
`totalRamMb`, and a shrink logs `tile_cache_shrunk fromTiles toTiles reason`.

`PhoneMapsforgeTileCacheRetention` registers live buckets and runs one low-priority
cleanup per process, using the same limits as the watch renderer. It deletes buckets
unused for 14 days. Above 150 MiB in total, it deletes the oldest buckets first, keeping
the 5 most recently used where possible, until the total is at most 100 MiB. Open
buckets are never deleted. Hillshade buckets (`phone-hillshade-*`) are outside this
policy.

### Hillshade

`PhoneMapsforgeTerrainLayers` draws hillshade in its own transparent layer directly above the
base tiles, so it also covers roads, contours and in-tile names. The base layer gets no hills
config, so a theme's own `<hillshading>` element draws nothing. The layer can only darken: black
at up to 50% (Mapsforge's default magnitude), light from the north-west.

`phoneHillshadeAlgorithm` sets the asymmetry factor to 1. Mapsforge's default of 0.5 darkens
slopes facing the light by half as much as shaded ones (24% against 47% on a 60% slope), a grey
veil over mountain maps. With 1, flat and sunlit ground keep the map's colours. Tiles stay on
disk between runs, so the factor is part of the cache id; add any other shading change to it.
The watch still uses the default.

Mapsforge treats a shading that failed or was stopped halfway as finished: a blank one. It then
saved the tile, and an unshaded square came back from disk for good. The layer stops whenever the
map closes, hillshade is switched off or another map opens, so a few tiles could be lost each time.
Three parts prevent it (`PhoneHillshadeShading.kt`, `PhoneHillshadeTileCache.kt`):

- `PhoneHillshadeAlgorithm` reports a shading that was cut short as an error, and drops it so that
  it is computed again;
- `PhoneHillshadeTileSource` counts the shadings missing where there is elevation, and does not
  try again for 10 seconds. Ground without elevation is not a failure: it is saved unshaded;
- `PhoneHillshadeTileCache` saves only complete tiles. An incomplete one is asked for again after
  10 seconds, when the map is next drawn, so a broken elevation file cannot redraw the map endlessly.

`PHONE_HILLSHADE_BUCKET_PREFIX` holds the version of the saved tiles. Raise it when tiles on disk must
be drawn again; buckets of other versions are deleted when a hillshade layer opens.

The watch had the same fault and has the same three parts (`WearHillshadeShading.kt`,
`WearHillshadeTileCache.kt`), with these differences:

- the watch keeps one shading source while layers come and go. A layer that is removed therefore stops
  saving by itself (`stopSaving`, called before Mapsforge interrupts its tiles), and being stopped does
  not count as a failure, so the next layer is shaded at once;
- the pause doubles with every failure, from 10 seconds up to about 11 minutes, so that elevation that
  stays unreadable is not read over and over on the watch's battery;
- the version is `HILLSHADE_TILE_CACHE_SCHEMA_VERSION`, part of the bucket's hashed name. The watch's
  normal cache cleanup removes buckets of other versions (unused for 14 days, or over the size limit).

### Slope overlay

`PhoneReliefOverlayLayer` draws the watch-compatible slope bands over the offline map,
one bitmap per map tile, computed on a single low-priority worker from the phone's DEM.
The bands' thresholds, colours and opacity are the watch's and stay unchanged.

Slopes show from zoom 11 (`PHONE_RELIEF_MIN_ZOOM`, about 4 km across the screen) and
stay off below it, where a screen pixel is coarser than the DEM and the bands would be
noise. The phone used the watch's zoom-13 limit until December 2026; the watch keeps it.

A tile reads one slope sample per block of 8 px at zooms 11 to 14, 4 px at 15 and 16,
and 2 px from 17 (`phoneReliefSampleStepPx`). Zooms 11 and 12 keep the zoom-13 step:
a 512 px tile always costs 4,096 samples there, and a screen holds the same number of
tiles at every zoom, so a screen of slopes at zoom 11 costs what one at zoom 13 does.
Building zoom-11 tiles from cached zoom-13 tiles was ruled out: one zoom-11 tile covers
16 zoom-13 tiles, so it would mean 16 times the work for every tile not already cached.
A zoom-11 screen spans about half a degree, so it touches up to four 1-degree DEM
tiles, against mostly one or two at zoom 13. The capture's `dem_misses` shows whether
the three-tile DEM cache reloads tiles there.

A 720x1336 view needs at most 16 tiles of 512 px in any rotation (see "Tiles per screen
and render order"), within the cap of 20 drawn tiles (`PHONE_RELIEF_MAX_VISIBLE_TILES`).
The cache keeps 24 tiles (`PHONE_RELIEF_CACHE_ENTRIES`). A 512 px ARGB tile is 1 MiB, so
the cache holds at most 24 MiB of bitmaps, plus one tile's 1 MiB pixel array while the
worker computes it; these limits did not change with the lower zoom. A tile with no
pixel in the first band is cached without a bitmap, so a flat area or one with no DEM
is computed once; before, it was computed again after every redraw and asked for
another redraw. A queued tile of a zoom no longer on screen is dropped before it is
computed, so a pinch through several zooms does not delay the tiles now shown.
The `[PhoneRelief]` capture summary is described in `docs/architecture/phone-debug-capture.md`.

## Elevation cache

Phone local elevation, 3D terrain, relief and Mapsforge hill shading reuse unpacked
compressed HGT files in the app cache. Copies are keyed by source path, size and
modification time, published via temporary files, and trimmed to the existing
512 MiB budget. Cache writes and trimming are serialized within the process.
Hill shading falls back to reading the original archive if a copy cannot be opened;
its existing downsampling and source selection remain unchanged. Plain HGT files
continue to be read directly.

## Downloading in the background

The bundle popup can be hidden while a download runs, with **Hide** or Back. The
download itself always ran in `PhoneOfflineBundleDownloadService`, so hiding the popup
changes nothing about pausing, resuming or the saved partial files.

While a bundle is downloading, paused, stopped or failed, a round button under the map's
menu button shows its progress ring and reopens the popup. Tapping the download
notification opens the app on the map with the popup open
(`PhoneOfflineBundlePopupRequests`). When a download the screen saw running finishes
with the popup hidden, a short message names the installed bundle. A state restored after
the app was closed does not repeat that message; the notification already said it.

## Bundle downloader files

`PhoneOfflineBundleDownloadService` drives `PhoneOfflineBundleDownloader`, which owns the
stage order (map, POI, routing, elevation, Refuges.info), the recovery checkpoints, the
failure context and the update check. It delegates to:

- `PhoneOfflineBundleHttpClient`: resumable GET downloads into `.part` files, HEAD metadata
  checks, and the open connections that a cancel disconnects;
- `PhoneOfflineBundleArchiveInstaller`: map and POI archive download, saved-archive reuse,
  and streaming the one expected archive entry into the map or POI store;
- `PhoneOfflineBundleDemDownloader`: the run's single elevation check, tile builds (`PhoneMapterhornDem.kt`)
  and tiles the source does not serve;
- `PhoneOfflineUnavailableTiles`: files the servers do not have, shared by all maps;
- `PhoneOfflineBundleFileChanges`: whether an operation changed any installed file;
- `PhoneOfflineBundleRemoteFiles.kt`: pure helpers for remote file requests, repair names,
  the update status and known-unavailable routing and elevation tiles.
- `PhoneOfflineBundlePoiStage`: the POI stage, described below.

### POI source

Each item of the Bundle contents page is a card holding its switch and, while it is on, its options
(`PhoneOfflineBundleContentRows.kt`). The POI card offers **All places** from OpenAndroMaps, the default and the
only behaviour before the choice existed, or **Choose types** from OpenStreetMap, with a chip per import category
(`OsmPoiImportCategories.kt`: huts, water, toilets, food, parking, peaks, camping, viewpoints, climbing, free-flying
takeoffs and landings), starting from the Essentials set (huts, water, peaks). The last chip left on cannot be turned
off. The line under POI sums the choice up ("3 of 11 types"). Refuges.info adds its places to either choice and also
works with POI off, so it keeps its own switch in the card just below; another site that adds places belongs there as
one more row.

Each elevation option says how far apart its heights are and how its files compare with Standard. The sizes are
rounded from 1° tiles in and near the Alps: about 2 MB for Standard, 11 to 17 MB for Detailed and 25 to 40 MB for Fine.

The choice (`PhoneOfflineBundlePoiSource`) travels with the selection, the saved operation
(`poi_source` in `phone_oam_download_operation`), the recovery checkpoint and the bundle record
(`<area>.poi_source`, stored as `oam` or `osm:huts,water,peaks`, and `<area>.poi_fetched_at`). Bundles
and recoveries saved before the choice existed have no key and read as OpenAndroMaps. Reopening the
contents page for an installed bundle shows its saved choice until the user changes it; a paused
download shows the paused choice.

The stage (`PhoneOfflineBundlePoiStage`) first looks for a file to reuse, counting a recorded file only
when it was made from the same choice: with OpenAndroMaps that is the earlier candidate list unchanged;
with OpenStreetMap only the bundle's or the interrupted run's `<region>-osm.poi`, and only for the same
categories. Otherwise:

- **OpenAndroMaps** downloads and installs `<area>-poi.zip` exactly as before (saved-archive reuse,
  resume, integrity checks).
- **OpenStreetMap** never downloads the zip. It needs the installed map, whose bounds it gives to
  `OsmOverpassPoiImporter.importBundleArea`. That entry point takes an area of any size: it skips the
  import's count preflight and 10,000-POI cap and the import's 5 x 4 degree limit, and cuts the area
  into the import's own tiles (`splitBboxForOverpass`: at most 2 x 1.5 degrees and 3 square degrees
  each), fetched one after another. Each tile keeps the import's three attempts with backoff, waits for
  the free slot Overpass announces on 429 and timeout answers, and when a tile still fails with a
  timeout, a busy or server error, or an answer over 8 MB, cuts it in four (halving both sides), up to
  four times (`OsmOverpassRetryPolicy`, `splitBboxForOverpassOverflow`). Progress shows as "Downloading POI" with the importer's
  percentage and status. The file is written as `.<region>-osm.poi.part` in the POI folder, checked to
  be a readable POI database, then renamed over `<region>-osm.poi` in one step, so the map reads either
  the old file or the new one. A failure, Stop or Pause deletes the temporary file and keeps the
  installed one. A resumed run starts the POI build again from the first tile: a half-written SQLite
  file is never kept. A failure shows the importer's message; it counts as a network failure when a
  network error caused it, otherwise as an unusable POI file (for example when the chosen categories
  have no POI in the area).

Switching between OpenAndroMaps and OpenStreetMap on an installed bundle fetches only the POI: the map,
routing, elevation and Refuges.info files are reused, and `PhoneOfflineBundleFileChanges` sees only the
POI change, so the map screen re-reads POIs without reloading the map. Once the bundle record names the
new file, the previous source's file is deleted so the map does not show both. Changing only the OSM
categories rebuilds and replaces `<region>-osm.poi` in place.

### Bundle updates and the POI source

With OpenAndroMaps nothing changed: the update check compares the POI zip's server metadata. An
OpenStreetMap file has no server copy with a date, so the check does not ask about the zip and instead
lists the POI file as changed once it was built 30 days ago or more
(`PHONE_OSM_POI_REFRESH_AFTER_MILLIS`), or when no build time is known; the bundle then shows "Update
available" and is preselected. An OpenStreetMap bundle can be switched on in the update list even when
up to date, and its row shows when its POIs were fetched. Updating such a bundle always builds its POI
file again from the same area and categories (`refreshForces`), replacing it atomically as above. A
missing OpenStreetMap file counts as a repair of that file.
