# Companion online map providers

The companion's provider selector is defined in `PhoneMapRendererCatalog.kt`.
New providers use the existing MapLibre renderer for both the base map and the
comparison layer. Existing source preference names and the OpenTopoMap default
remain unchanged. Utility pickers continue to use standard OpenStreetMap.

## Providers requiring no API key

| Source | Coverage | Connection |
| --- | --- | --- |
| OpenFreeMap | Global | `https://tiles.openfreemap.org/styles/liberty` |
| Open Waters: Seamap | Global, uneven community data | `https://tiles.openwaters.io/seamap/style.json` (not for navigational use) |
| IGN aerial | France and supported overseas areas | Géoplateforme WMTS, `ORTHOIMAGERY.ORTHOPHOTOS`, `PM_0_19` |
| IGN topo 1950 | France and the overseas departments, map of around 1950 | Géoplateforme WMTS, `GEOGRAPHICALGRIDSYSTEMS.MAPS.SCAN50.1950`, `PM_3_15` |
| swisstopo | Switzerland | `ch.swisstopo.pixelkarte-farbe`, Web Mercator XYZ |
| swisstopo 1:10 000 | Switzerland | `ch.swisstopo.landeskarte-farbe-10`, Web Mercator XYZ |
| swisstopo winter | Switzerland | `ch.swisstopo.pixelkarte-farbe-winter`, Web Mercator XYZ (ski and snowshoe routes) |
| SWISSIMAGE | Switzerland | `ch.swisstopo.swissimage`, Web Mercator XYZ |
| USGS Topo | US detailed mapping | National Map `USGSTopo` ArcGIS tiles |
| USGS imagery | US orthoimagery | National Map `USGSImageryOnly` ArcGIS tiles |
| Esri World Imagery | Global, variable imagery detail | Public World Imagery ArcGIS tiles |
| BKG TopPlusOpen | Germany detailed; Europe and world coarser | `wmts_topplus_open`, `web_scale`, `WEBMERCATOR` (`{z}/{y}/{x}`) |
| basemap.at, basemap.at aerial | Austria | `mapsneu.wien.gv.at` `geolandbasemap` / `bmaporthofoto30cm`, `google3857` (`{z}/{y}/{x}`) |
| ČÚZK topo, ČÚZK aerial | Czechia | ArcGIS `ZTM_WM` / `ORTOFOTO_WM` Web Mercator caches (`{z}/{y}/{x}`) |
| Bavaria topo, Bavaria aerial | Bavaria (Germany) | `wmtsod1.bayernwolke.de` `by_amtl_karte` / `by_dop`, `smerc` |
| GSI topo, GSI aerial | Japan | `cyberjapandata.gsi.go.jp` `std` / `seamlessphoto` XYZ |
| Kartverket topo | Norway | `cache.kartverket.no` `topo`, `webmercator` (`{z}/{y}/{x}`) |
| IGN MTN, PNOA aerial | Spain, including the Canary Islands | IGN España WMTS `MTN` / `OI.OrthoimageCoverage`, `GoogleMapsCompatible` |
| ICGC topo | Catalonia (Spain) | ICGC `mapa-base/wmts/topografic/MON3857NW` XYZ |
| Piedmont topo | Piedmont (Italy) | Regione Piemonte MapProxy `regp_sfondo_bdtre_epsg3857_wmts` (`{z}/{x}/{y}`) |
| South Tyrol topo | South Tyrol (Italy) | `geoservices.buergernetz.bz.it` `p_bz-BaseMap:Basemap-Standard`, `EPSG_3857` (`{z}/{x}/{y}`) |
| NSW topo | New South Wales (Australia) | Spatial Services ArcGIS cache `NSW_Topo_Map` (`{z}/{y}/{x}`) |

The national and regional providers live in `PhoneNationalOnlineProviders.kt`.
Each is a keyless mapping-agency service under CC0, CC BY 4.0 or equivalent terms,
has bounds for its published coverage, and caps its maximum zoom at the deepest
level the service returns. Spain's MTN series stops at zoom 17 because deeper
levels only upscale the 1:25,000 map. Bavaria's topographic map stops at 17 because the service
switches to a land register plan beyond. Piedmont stops at 17 because its zooms 18 and
19 are blank; the NSW cache ends at 16 and IGN's 1950 map at 15. The NSW server is slow:
sample tiles took 2 to 13 seconds on 2026-12-22 and 23. Finland (Maanmittauslaitos) and New
Zealand (LINZ) were left out because both require an API key; Norway's aerial
imagery (Norge i bilder) and the Austrian BEV map were left out pending
clearer terms.

Plan IGN V2, CyclOSM, OpenTopoMap and standard OSM were already configured.

The enum declaration order is the default picker order: worldwide maps first
(OpenTopoMap, OpenStreetMap, OpenFreeMap, CyclOSM, Esri World Imagery, TopPlusOpen,
Tracestrack Topo, Satellite, Open Waters: Seamap), then national maps by country in
alphabetical order. Regional maps (Bavaria, Catalonia, Piedmont, South Tyrol, New South Wales)
stay with their country.
TopPlusOpen comes from Germany's agency but covers the world, so it is a worldwide
map. OpenTopoMap stays the default map.
Settings → Online maps lists the maps under a heading per country
(`phoneOnlineMapGroups`), with country names and their order in the app's
language. Holding a row and dragging it moves a map among its country's maps.
Saved orders store source names and keep the user's arrangement. A worldwide map
missing from a saved order is appended; a missing national map goes right after the map before it
in the default order, so it joins its country (`normalizePhoneOnlineSourceOrder`). Because loading always saves the
normalized order, a saved order identical to an earlier default
(`LEGACY_DEFAULT_ONLINE_SOURCE_ORDER`, `LEGACY_GROUPED_ONLINE_SOURCE_ORDER`,
`LEGACY_ALPHABETICAL_ONLINE_SOURCE_ORDER`) was never rearranged and moves to the current order once.

A new install shows the worldwide maps except Open Waters: Seamap; that one and every
national map are off until the user turns them on (`DEFAULT_HIDDEN_ONLINE_MAP_SOURCES`).
Seamap and the maps in `NATIONAL_SOURCES_ADDED_SWITCHED_ON` first appeared switched on for
existing installs and are switched off once; the user's other choices are kept. A national map
missing from the saved order is new to that install and starts switched off, so later additions
need no flag of their own (`parsePhoneHiddenOnlineSources`).

The first time the map opens, `addCountryMapsOnce` switches on the maps of the phone's country and
puts them first, in the map picker and in Settings. The country comes from the mobile network, else the
SIM card, else the phone's region setting; no permission, position or request is involved. It happens
once, so later choices and trips abroad change nothing; a map added to the app later stays off
where it already happened. OpenTopoMap still opens first, because
national maps are blank abroad. The Swiss winter map stays off, and in Germany TopPlusOpen moves to the top.
A new national map needs an entry in `onlineMapsOfCountry`.

Regional maps (Bavaria, Catalonia, Piedmont, South Tyrol, New South Wales) wait until the phone is in their region.
`PhoneMapRegionalMapsEffect` compares the position the map already shows with rough outlines in
`PhoneOnlineMapRegion`; it adds no permission, location request or network request, so without location access they
stay off. The region's maps are then switched on and listed first (`addRegionalMapsOnce`), once per region and also on
trips abroad and on existing installs. If they are all on already, only the visit is remembered. Afterwards the user's
choices stand, and the open map never changes. The outlines are simplified from OpenStreetMap borders to about 0.1° at
most, because the providers' rectangles also hold neighbours (Bavaria's holds Stuttgart and Innsbruck). A new regional
map needs an entry there.

TopPlusOpen uses the `web_scale` layer because the plain `web` layer returns
blank tiles above its native detail outside Germany.
MapTiler satellite and Tracestrack remain optional, key-configured providers.
No credentials or paid subscriptions are introduced by these additions.

The Swiss sources include geographic bounds to avoid requesting tiles outside
their published coverage. ArcGIS endpoints use `{z}/{y}/{x}`; Swiss XYZ sources
use `{z}/{x}/{y}`. IGN's current capabilities advertise the `PM_0_19` matrix set.

## Vector styles and comparison

`OnlineMapProvider` describes exactly one of a raster URL template or a complete
style URL. OpenFreeMap loads its vector style directly; raster providers retain
the generated raster style. Credits for both displayed providers remain
available when maps are compared. The active online provider credits also appear
above the map search control; the renderer retains its own attribution control
for any additional credits supplied by a style or terrain source. When the credits wrap onto
more than one line, as with heat hotspots and sea marks both on a narrow phone,
the top controls, the search with its scale bar and the overlay status move down
by the extra lines (`phoneMapCreditsShift`) instead of being drawn under them. Rain radar, snow cover and
heat hotspots add their provider's credit the same way over online and offline maps, only while an
image is up.

The renderer captures the original basemap paint opacity before adding GPX,
POIs, location and other app overlays. Comparison opacity multiplies those
original paint values or expressions, rather than accumulating opacity changes
or fading app overlays. This supports the vector basemap as a comparison layer
without replacing the existing overlay ownership logic.

A heavy style can take MapLibre a long time to draw: on a Galaxy S8 Active, Open Waters: Seamap
(389 layers, relief and depth shading) kept MapLibre's render thread inside one frame for 10 seconds
or more each time it loaded, while the rest of the screen kept running. The main MapLibre surface
therefore shows "Loading map…" just under the map pointer (`PhoneMapLibreSlowLoadIndicator`) once a
style has been loading for two seconds without any tile of the map itself, or one frame has been
drawing for two seconds. The first tile of the map ends the wait, since the map can be used from then
on; tiles of the app's own tracks, overlays and relief do not count. A style load stops counting after 60 seconds, so a source that never finishes
(no network) does not leave the indicator up. Comparison and hidden surfaces show none.

The long frame comes from a MapLibre bug, found by reading its source on 2026-12-24. Since 13.7.0
`ImageManager::addImage` copies the whole list of icon names for every icon it adds, on the render thread, and
`removeImage` does the same for every icon it removes (13.6.1 did not). The time grows with the square of the number of
icons, and Seamap's sheet has 5,354. The same copying takes 1 to 2 seconds on a recent Mac, which fits 10 seconds or more on
that phone; it has not been profiled there. 13.8.1 and MapLibre's main branch still had it on that date, and 13.9.0 has the
same code. Avoiding it in the app would mean leaving chart symbols out or loading each one on demand, so it needs a fix in MapLibre.

Online maps normally replace each other's style in the same MapLibre view. Leaving a map that has its own style
(`styleUrl`) opens a fresh view instead (`rememberPhoneMapLibreShownStyle`). In the same view, MapLibre removes Seamap's
icons one by one, and it keeps the icon sheet requests of a replaced style and adds the icons to the next style each time
they arrive. Seamap's sheet is 1.8 MB, and its server marks it for revalidation on every use: in a Galaxy S8 Active
capture maps shown after it kept the render thread busy for 13 to 19 seconds with requests answered in under 0.4 seconds,
against about 1 second to draw in a new view. Destroying a view makes the UI thread wait for its render thread, so the old
map stays until that thread answers, for at most 30 seconds. In a capture of 24 December the maps opened after Seamap
drew completely within 0.1 to 1.4 seconds.

That server also answers a revalidation with the whole sheet instead of "not modified", so MapLibre downloaded it
again about every 30 seconds while Seamap was shown, even with the map still (about 190 MB an hour in a Galaxy S8
Active capture). `PhoneSeamapIconSheets` gives the sheet's image and index a lifetime of one day before MapLibre
reads the response; MapLibre keeps them in its own cache until then. Nothing else of the style is changed.

## Mapterhorn hillshade

The existing online hillshade control now uses Mapterhorn's 512-pixel,
Terrarium-encoded WebP DEM tiles, up to Mapterhorn's finest zoom, 17. Every area
has tiles through zoom 12; finer zooms exist only where high-resolution data does,
and the server answers 404 elsewhere. MapLibre leaves a hole for a 404 instead of
enlarging a coarser tile, so `PhoneMapterhornFallbackTiles`, an interceptor on
MapLibre's HTTP client, answers a missing tile finer than zoom 12 from the nearest
coarser tile the server has: the matching part is resampled bilinearly to a full
512-pixel tile and returned as a Terrarium PNG. Missing tiles are remembered
(`PhoneMapterhornMissingTiles`, shared logic with the online elevation repository),
so later requests under them go straight to the coarser tile, and the last four
decoded coarser tiles are kept so their children decode them once. The slope
overlay's elevation requests pass through the same interceptor. Finer zooms mean
more and larger downloads when zoomed in. Hillshade is inserted
above raster imagery or below the first vector label layer. This does not add a
new 3D terrain control. Live elevation readings, online 3D terrain and slope read the
same Mapterhorn tiles through `PhoneOnlineElevationRepository` (see
`experimental-phone-worldwind-3d.md`), and offline elevation downloads are built from
them (see `phone-offline-map-data.md`).

## Library previews

The Library's Maps tab shows each available online map as a square preview in a
horizontal list. The preview is one raster tile at zoom 12 (capped to the
provider's zoom range) under the current map centre, or under a regional
provider's area centre when the map is elsewhere. Tiles come through a separate
8 MB OkHttp disk cache (`online-map-previews`), cache first, with a
`GlanceMapCompanion/1` User-Agent. Tile URLs can contain API keys and are never
logged. Vector-style providers (OpenFreeMap, Open Waters: Seamap) have no single
tile and always show the lettered placeholder. Do not draw their style for a
preview: MapLibre's `MapSnapshotter` must run on the main thread and waits there
for its render thread, which a heavy style can hold for seconds, and an earlier
version redrew it each time the map centre reached another tile. A capture from a
Galaxy S8 Active with that version shows the whole app frozen for 6 to 10 seconds
at a time with the Library open.
The placeholder also shows until a tile loads or when it fails. A small caption under the
list (10 sp) credits OpenStreetMap contributors and the map providers; the previews carry
no credit of their own, so it must stay. The header
shows the number of online maps, and the right edge of the list fades while
more maps lie off screen.

## Access terms

Provider access and licensing remain distinct. Preserve visible attribution,
the identifying GlanceMap User-Agent, service caching and provider usage limits.
These sources are for interactive online display; this change adds no download
or prefetch feature.

Layers also offers an independent OpenSeaMap seamark overlay on the 2D online and
offline map renderers, including comparison maps. It is an online layer, not part of
the offline basemap, and is unavailable in terrain preview. MapLibre adds a raster
source to each style. Over an offline map, Mapsforge draws every tile overlay through one HTTP client with a 48 MB disk
cache (`PhoneOverlayTileHttp`, `overlay-tiles` in the app's cache folder), so reopening the map does not download the
same tiles again. It follows each service's own cache headers, as MapLibre does online: an expired tile is checked with
the server and one marked `no-store` is not kept. Rain radar, lightning, snow cover and heat hotspots use another client
(`PhoneConditionsHttp.kt`) that keeps nothing on disk. GPX and POI annotations
stay above it. Both renderers overzoom the last available tiles above zoom 18.
Credits are visible with the map. [OpenSeaMap's FAQ](https://openseamap.org/index.php?L=1&id=faq)
identifies chart tiles as CC BY-SA 2.0 and the underlying OSM data as ODbL. No published
terms for using its tile server in an app were found (checked 2026-12-17), so ask OpenSeaMap
before a wide release. The layer does not add an offline download or prefetch feature. Its
tile is in the Layers panel's Overlays row; see `phone-layer-panel.md`. The map credit and the
panel both say that it is not for navigation, as does Open Waters: Seamap in the map picker.

- [OpenFreeMap](https://openfreemap.org/) allows commercial online use without a
  key or stated request quota, on a best-effort service. The Names overlay uses its vector
  tiles and fonts over image maps (see `phone-layer-panel.md`), with the same credit, shown
  while names are drawn. The generated raster style names the font address (`glyphs`),
  because MapLibre reads it only when a style loads; fonts are fetched only when text is drawn.
  Its [terms](https://openfreemap.org/tos/) were checked on 2026-12-22.
- [Open Waters: Seamap](https://openwaters.io/charts/seamap/) is a complete online
  nautical-themed style, not an official chart and not for navigational use. It combines
  OpenStreetMap seamarks, Seascape bathymetry, a VersaTiles basemap and Mapterhorn elevation.
  The map shows Open Waters and OpenStreetMap credits; MapLibre's attribution control retains
  the style sources' additional credits. Its hosted tiles and style are offered with attribution,
  though the project website and repository describe the seamark tile license differently.
  The style is online only: the published Seamap PMTiles archive does not include all other
  sources, fonts and sprites needed for a fully offline chart. VersaTiles asks high-traffic
  commercial users of its hosted server to support the service or run their own.
- [Mapterhorn](https://mapterhorn.com/data-access/) publishes terrain tiles from
  open datasets; retain its linked source attribution.
- [IGN WMTS](https://cartes.gouv.fr/aide/fr/guides-utilisateur/utiliser-les-services-de-la-geoplateforme/diffusion/wmts/)
  documents the public imagery service. Restricted SCAN layers (SCAN 25, SCAN 100) are not added.
  The 1950 map is not one of them: its [record](https://cartes.gouv.fr/rechercher-une-donnee/dataset/IGNF_SCAN-50-HISTO)
  gives the Licence Ouverte and no constraints (checked 2026-12-23).
- [Regione Piemonte](https://www.geoportale.piemonte.it/) publishes the BDTRE map services under
  CC BY 4.0. That was read in the record of a BDTRE map edition, not of the background map itself.
- [South Tyrol's record](https://geonetwork1.civis.bz.it/geonetwork/srv/api/records/p_bz:BaseMap:Basemap-Standard)
  puts its base map under CC0; the credit shown is a courtesy.
- [NSW Spatial Services](https://www.spatial.nsw.gov.au/products_and_services/web_services/terms_and_conditions)
  offers its web services under CC BY with its own credit wording, which the map shows. The page now redirects
  elsewhere; the terms were read in an archived copy on 2026-12-23. The service may be stopped at any time.
- [swisstopo](https://www.swisstopo.admin.ch/en/faq-free-geodata) permits commercial
  use of its open data, subject to attribution and service fair use.
- [USGS](https://apps.nationalmap.gov/services/) lists the National Map services.
- [BKG TopPlusOpen](https://gdz.bkg.bund.de/) is free under
  [dl-de/by-2-0](https://www.govdata.de/dl-de/by-2-0) with no access
  restrictions. Attribution must name BKG with the year of last retrieval, the
  licence and the linked data-source list.
- Esri's public URL responds without a key, but its
  [linked licensing summary](https://goto.arcgis.com/termsofuse/viewsummary)
  conditions use on Esri software/subscriptions. Adding the requested source is
  not confirmation of a free production license for a MapLibre application.

OpenHikingMap/OpenTopoMap-R are not added: their public host limits free use to
non-commercial projects. Maptoolkit Community is also excluded because its
published terms restrict navigation and routing.
