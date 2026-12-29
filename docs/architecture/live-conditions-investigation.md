# Companion imagery and live conditions: provider investigation

Provider research began 10 December 2026. Provider terms and operational
endpoints must be checked again before release.

## Existing sources

The phone already offers MapTiler Satellite (when configured), IGN aerial for
France and supported overseas areas, SWISSIMAGE for Switzerland, USGS imagery
for the US, and Esri World Imagery. See [online map providers](online-map-providers.md)
for the catalog, attribution, and the unresolved Esri licensing qualification.
They are online basemaps or comparison maps, not current satellite observations.
The existing online map feature does not offer a planned offline imagery download;
an incidental cache hit is not an offline availability guarantee. MapTiler requires
the configured key and applicable service agreement.

The companion also has explicitly requested Open-Meteo point and route forecasts,
including bounded saved snapshots, as described in [weather locations](weather-locations.md)
and [Today's Hike weather](todays-hike-weather.md). Forecast snapshots are not
radar observations.

## Companion live overlays

The Overlays row of the Layers panel has a tile for **Rain radar** (NOAA/NWS in the US, EUMETNET OPERA in Europe), one for
**Lightning** (EUMETSAT, Europe and Africa), one for **Snow cover** and one for **Heat hotspots** (both NASA GIBS). One of them can be on at a time, and the Weather forecast overlay (`weather-map-overlay.md`) turns Rain radar
and Snow cover off, and the other way round: they show now in the colours it uses for a chosen hour. They draw on the 2D base map, online or offline, below the
app's own layers; a compared map can cover them, and once it hides the whole offline base map the
requests stop and the line over the map says so. A tile is greyed out, with the reason when tapped, in 3D,
without internet and, for radar and lightning, when the visible map is outside the area they cover. The choice
lasts until the app closes and starts off. There is no download or prefetch; MapLibre may keep incidental
cached tiles, which is not offline availability.

**On which maps.** `MaintainPhoneConditions` runs for the base map of either kind and holds the one state
(region, age limit, internet, lifecycle) that both drawing paths read:

- MapLibre draws online maps and MBTiles files: `PhoneConditionsRenderer`, below map labels and tile overlays.
- Mapsforge draws `.map` files and No map: `PhoneConditionsTileLayer`, above the base map with its names,
  hillshade, slope and tile overlays. It downloads through `phoneConditionsHttp`, an OkHttp client with the
  same `OperaRadarTiles` interceptor as MapLibre's, so one path serves both radar services and the hotspots, and
  the decoded parts of the European file are shared. Drawing only reads tiles in memory; downloads and decoding
  run on the client's threads. Tiles that leave the view are cancelled, a failed one is asked for again after
  30 seconds, and at most 48 tiles (12 MB) or two screens of them are kept.

**Which radar.** `PhoneRadarRegion` picks the service from the visible map; with both in view, the one
nearer the middle of the map. The user sees one overlay. Outside both, radar stays chosen but makes no requests and shows no image. Its
tile is greyed out, the line over the map says so, and it comes back when one of them is in
view again. The check uses the published boxes (US: 130°W to 60°W, 20°N to 55°N; Europe: the
corners of the OPERA grid), which are not masks of real radar reach.

**European radar.** OPERA publishes no map tiles, only a cloud-optimised GeoTIFF of all of Europe
every five minutes: maximum reflectivity (`DBZH`), 1 km cells, equal-area projection.
`OperaRadarFrames` lists the newest file, `OperaRadarLevel` reads its layout and decodes single
blocks, `OperaRadarGrid` does the projection, and `OperaRadarTiles` answers the map's tile
requests on a host that never resolves. Only the blocks and the resolution a tile needs are
downloaded, with range requests; the last twelve blocks stay in memory (about 3 MB). Colours follow
the US radar in steps of 5 dBZ from 10 dBZ. The file separates dry from "no radar", so areas
without a radar are light grey; the US images cannot show this. An unknown file layout is refused
rather than drawn. Italy and Greece had no radar in the file on 22 December 2026.

**Lightning.** `SatelliteLightning` shows EUMETSAT's picture of the accumulated flash area from Meteosat's
Lightning Imager (WMS layer `mtg_fd:li_afa`): 2 km cells of cloud that flashed within five minutes, from yellow (1)
to dark red (20 or more). It shows light from cloud tops, not strikes. The newest time comes from the capabilities of
that single layer (2 KB compressed; the whole service's are 280 KB). The service answers a time it does not have
with the nearest one, so only an advertised time is requested. The area is a box around Europe and
Africa, 40°S to 70°N and 25°W to 60°E. In 48 images from January to November 2026 flashes appeared
all over it; west of it coverage has gaps. Terms: the
[EUMETSAT Data Policy](https://www-cdn.eumetsat.int/files/2026-01/45173%20-%20Data_Policy.pdf) of 25 November 2025 lists
derived Lightning Imager products as Core data under CC BY 4.0 (articles 4 and 5) and sets the credit (article 6).
The texts say that it is delayed, shows cloud flashes and is not a warning; keep it that way.

**Snow cover.** NASA draws one picture a day of the snow index (NDSI) of the VIIRS sensor on NOAA-20 and on NOAA-21
(GIBS layers `VIIRS_NOAA20_NDSI_Snow_Cover` and `VIIRS_NOAA21_NDSI_Snow_Cover`, 375 m, tiles to zoom 8). Cloud hides
most of a single day: on 24 December 2026 the newest day left 95% of the Mont Blanc tile unseen, seven days 24% and ten
days 1%. So `SnowCoverTiles` answers the map's tile requests itself, on a host that never resolves: it downloads the same
tile of the last ten days from both satellites, five days at a time and only while a spot is still open, and
`SnowLookBack` fills each spot from the newest day backwards. This works because GIBS keeps cloud, bare ground, water
and night apart: they are all transparent in the PNG, but with different palette colours
([key](https://gibs.earthdata.nasa.gov/colormaps/v1.3/MODIS_NDSI_Snow_Cover.xml)). `readSnowPicture` reads the palette
itself, because Android's decoder may drop the colour of a transparent pixel, and refuses any other format.

- Dark violet: snow on the last two days with a clear view. Light violet: on the last one only. No colour: bare ground
  or water. Grey: no clear view in ten days, so "not seen" never looks like "no snow".
- If the two satellites disagree on a day, bare ground wins.
- A day is not used where the noon sun is lower than 10 degrees, which greys out the land north of about 56.5°N around
  the winter solstice.

The first two rules come from a comparison on 24 December 2026 with the snow depth of Open-Meteo's weather models, at about 30
to 100 points in each of 15 areas (bare: under 5 mm; snow: 3 cm or more). It is one day against a model, not a
validation. False snow, as spots of snow on bare ground:

| Area | Newest clear view | Last two agree (dark) |
| --- | --- | --- |
| Andalusia, Ebro (37 to 42°N) | 0 of 70 | 0 of 70 |
| Bordeaux, Loire, Paris (44 to 49°N) | 16 of 106 | 2 of 100 |
| Mont Blanc, Dolomites, Pyrenees | 27 of 111 | 6 of 108 |
| Rhine, Netherlands, Ireland, Denmark (50 to 56°N) | 49 of 130 | 5 of 105 |
| Scotland (57°N), now grey in midwinter | 21 of 27 | 8 of 22 |

The price is that real snow more often shows light or not at all: in the three mountain areas the dark colour left out
40 of 165 snowy points; the newest view alone left out 23 of 176. In the Tatras and Colorado nearly every point the model
calls bare is snow to both satellites on most days, so there the model may be the one that is wrong.

A tile takes ten or twenty downloads, about 200 KB in all over the Alps, and covers about 100 km, so a hiking-size view
needs one to four tiles. GIBS marks its tiles `no-store`, so the app keeps the last forty pictures in memory only, and none
of the last two days, which can still grow. A finished tile is good for an hour.

**Finer snow for Europe, not used yet.** The Copernicus Land Monitoring Service publishes a cloud-filled snow map every
night: 60 m, seven days combined, radar and optical satellites, with a quality layer (`GFSC`, dataset
`clms_wsi_gap-filled-fractional-snow-cover_europe_utm_60m_daily_v1`). On 24 December 2026 the map of the 23rd had been
published at 00:31 UTC. Its [data policy](https://land.copernicus.eu/en/data-policy) allows any use with the credit
"Generated using European Union's Copernicus Land Monitoring Service information" and the DOI. Reading the files needs a
free [Copernicus Data Space](https://dataspace.copernicus.eu/terms-and-conditions) account; without one the store
answers 403. Its [quotas](https://documentation.dataspace.copernicus.eu/Quotas.html) are per account: 12 TB of files a
month, or 10,000 map requests and 10,000 processing units a month through the ready-made map service. A key in the
app would therefore be shared by all users and readable by anyone, so a released app needs prepared tiles from our own
hosting instead.

**Why not radar and lightning together.** Both pictures use yellow to red for "stronger", so one drawn over the
other could not be read. It would also need two images, two age limits and two status lines in every place that
now holds one: the state, both drawing paths, the line over the map and the credits.

**Refresh.** `PhoneConditionsFeed` holds each provider's newest image time and when to ask
again: two minutes for radar and lightning, one hour for snow and hotspots and one minute after a failure, which is
the shortest retry the NWS asks for. The next time is set after a download, so one that was
interrupted is due again as soon as the overlay is active. Requests run only while the map is
visible, online and in the foreground: over online and offline maps alike, the update checks stop when the app
goes to the background and start again when it returns (`repeatOnLifecycle`, because Compose does not recompose in
the background).

**Age limits.** A US radar frame older than ten minutes, a European one older than twenty (it arrives about five
minutes after its time, and the next one five minutes later), a lightning image older than thirty (it arrives ten to
fifteen minutes after its time) and a snow or hotspot day more than seven days
old, or either in the future, are never shown. Within those limits the current image stays up
during a refresh and after a failed one. `PhoneConditionsRenderer` loads the new image under a
nearly transparent layer, then swaps; the old one goes when the map is idle, after ten seconds
or when it becomes too old, whichever comes first. Over a Mapsforge map `PhoneConditionsTileMemory` keeps the
same rule: the old image is drawn whole until every tile of the new one in view has loaded or failed.

**Status.** One short line over the map gives the radar or lightning time in the phone's time zone and
12/24-hour style, or the snow or hotspot day, marked as a UTC day (for snow in the details), because converting a day could name
another one. A tap opens the details: source, coverage, limits and a button to turn the overlay
off, which also works while its tile is greyed out. Provider credits stay visible while an
image is up.

The status cannot tell whether every tile arrived, so the details say that parts may be
missing and that an empty map does not mean dry or safe. Tile requests stop at zoom 9 (8 for snow) and
the map enlarges them beyond it, which limits requests and avoids a false impression of detail.
The URL includes the image time, so images do not share cache entries.

## Candidate sources

| Source | Coverage and time | Access and release constraints |
| --- | --- | --- |
| [RainViewer Weather Maps](https://www.rainviewer.com/api/weather-maps-api.html) | Coverage depends on participating radars. The returned frame time is when a composite was generated, not the observation time of every pixel. | The [free API](https://www.rainviewer.com/api.html) is for personal or educational use. Its [transition notice](https://www.rainviewer.com/api/transition-faq.html) says the retained service has past frames only, maximum zoom 7 and 100 requests per IP per minute. Do not ship it on an assumption that public access permits production use; obtain applicable terms first. |
| [NWS radar services](https://www.weather.gov/gis/cloudgiswebservices) | US regional products; the [NCEP directory](https://opengeo.ncep.noaa.gov/geoserver/index.html) lists separate regional layers. The selected CONUS product advertises frame times and a broad footprint. | Recheck current service capabilities, request and caching policies, and production reliability before release. No offline download right or availability is assumed here. |
| [EUMETNET OPERA](https://www.eumetnet.eu/observations/weather-radar-network/) | Composite of the radars most European countries share, German ones included, every five minutes. In use for Europe. | Public bucket at EUMETSAT holding the last 24 hours, without a key. The files state CC BY 4.0, credited on the map and in the details. No availability promise was found. |
| DWD `Niederschlagsradar` WMS | Germany and its surroundings, also 1 km and five minutes. | Not used: OPERA already contains the German radars, and a separate source would change colours and turn grey at the edge of its area. |
| [NASA FIRMS](https://firms.modaps.eosdis.nasa.gov/content/academy/data_api/firms_api_use.html) | Global polar-orbiting thermal detections are delayed and intermittent; each detection has its own acquisition time. Absence of a detection does not establish absence of fire. [NASA describes limitations](https://forum.earthdata.nasa.gov/viewtopic.php?t=5188), including cloud, canopy and non-fire heat sources. | A MAP_KEY is required for its API and map services and is rate limited. Check the applicable data citation, disclaimer, production service and caching terms before integration; do not embed a credential in the repository. |
| [NASA GIBS](https://nasa-gibs.github.io/gibs-api-docs/available-visualizations/) | Offers time-indexed imagery and thermal-anomaly visualizations. A selected date or composite is not necessarily the observation time at each place. | NASA requests a [GIBS acknowledgement](https://nasa-gibs.github.io/gibs-api-docs/) and publishes [bulk-use guidance](https://nasa-gibs.github.io/gibs-api-docs/map-library-usage/). Recheck the selected dataset's terms before release; offline use is not offered. |

## Research and remaining validation

Reuse the existing satellite basemaps rather than adding a duplicate. Investigate
one NWS regional radar layer and one NASA thermal-detection product separately:
their data, footprints, timing and service rules differ. A single generic tile
toggle cannot establish whether a blank area means no rain or fire, missing
coverage, stale data, a failed request, or an offline device.

On 10 December 2026 the NCEP WMS capabilities for
[`conus_bref_qcd`](https://opengeo.ncep.noaa.gov/geoserver/conus/conus_bref_qcd/ows?service=WMS&version=1.3.0&request=GetCapabilities)
advertised a time dimension with a default and a list of times, plus a bounding
box of approximately 130°W–60°W and 20°N–55°N. The bounding box is not a
radar-coverage mask. The service advertises `nearestValue=1`, so an arbitrary
requested time could silently select a different frame; select an advertised
time and confirm the response semantics before displaying it as the image time.
Capabilities alone do not prove that individual tiles were received or that a
blank tile represents a dry location. This is the endpoint used by the radar layer.

The current MapLibre resource diagnostics count tile failures by renderer, not
by source. A radar source inserted into a basemap therefore cannot use those
counts alone to claim that all visible radar tiles loaded. An implementation
needs source-specific delivery state, or an explicitly qualified incomplete-data
state, in addition to the advertised frame time.

The [NWS disclaimer](https://www.weather.gov/disclaimer) says NWS information
is generally public domain, subject to its stated restrictions on attribution,
endorsement and modified content; third-party products may have separate terms.
Its appropriate-use guidance asks clients to match request cycles to data
updates and wait at least one minute before retrying an unavailable service.
Confirm the particular radar product and service fall within these terms; do
not extrapolate the `api.weather.gov` API's terms to this WMS endpoint.
NOAA describes the [MRMS product suite](https://www.nssl.noaa.gov/projects/mrms/)
as publicly available while also documenting separate restrictions for
[Canadian raw radar data](https://www.nco.ncep.noaa.gov/pmb/docs/restricted_data/canrad/).
The app requests the published mosaic directly; it does not redistribute raw
radar feeds or provide a bulk archive.

On 11 December 2026 the GIBS EPSG:3857 WMTS capabilities listed VIIRS and
MODIS thermal-anomaly layers as Mapbox vector tiles. However, NASA's
[documentation](https://nasa-gibs.github.io/gibs-api-docs/access-advanced-topics/#vector-visualizations)
states that WMTS vector visualizations are not provided in EPSG:3857, despite
that listing. It documents rasterized WMS output through the EPSG:4326 endpoint
with an EPSG:3857 request. Verify the actual response, layer schema, acquisition
times and display before relying on either path. A WMS request for an EPSG:3857
area returned a PNG on 12 December 2026; this checks the response format, not
coverage or correctness of every tile. A daily tile date is not a detection
timestamp.

On 17 December 2026 both services still answered without a key: the NWS capabilities listed 60
frames, the newest three minutes old, and GIBS listed days up to 16 December. Radar and hotspot
tiles came back as 256-pixel transparent PNGs. The NWS disclaimer still places its information in
the public domain, with conditions on attribution and modified content, and still asks for
retries at least a minute apart. GIBS still asks for an acknowledgement: the map credits
"NASA GIBS / ESDIS" and the details give the full names. No
availability promise was found for either service.

On an Android emulator the same night, radar showed rain over Kansas and changed frames without
a blank map, and hotspots showed over central Africa. Going offline and back, leaving the US,
the 3D view, map comparison and leaving the app behaved as described above. A real phone has
not been tried yet.
