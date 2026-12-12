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

## Companion live layers

The Layers panel selects Off, NWS radar or NASA thermal hotspots. They render on
the 2D online base map only, below map labels and app overlays. Comparison can
cover them. They are disabled on offline bases, in 3D, when the map is hidden,
in the background and without a validated internet connection. Selection lasts
only for the app process and starts Off after restart. No download or
prefetch is offered; MapLibre may retain incidental cached tiles, but offline
availability is not promised. The status identifies the source, radar frame or
requested UTC day, coverage limitations and that blank tiles do not establish safety.
Connectivity is checked every 15 seconds while the layer is active, so an
offline transition may take up to one poll to clear the layer.

Radar reads the NWS capabilities response only when selected, polls it at most
once every two minutes, and uses an explicitly advertised frame. A frame older
than ten minutes or in the future is rejected; the displayed layer is removed
while a refresh is pending or fails, and polling is shortened near expiry. The
requested frame time is shown in UTC with seconds, following the profile's
12/24-hour preference. NASA
uses the latest UTC day advertised by the NOAA-20 VIIRS thermal-anomaly domain
service, refreshed hourly or after two minutes on failure. Days more than seven
days old or in the future are rejected; the day is not an individual detection
time. NOAA and NASA may miss events,
and the renderer does not confirm delivery of every tile. Provider credits stay
visible when a layer is installed. `PhoneConditionsState` owns selection,
foreground requests and their cancellation, scoped to the actual online base
renderer rather than the location-mode flag; `PhoneConditionsRenderer` owns the
MapLibre source and layer. The URL includes a time so frames do not share cache
keys. Requests stop at zoom 9 and the renderer overzooms beyond it, limiting
tile requests and avoiding a false impression of detail beyond the source data.

## Candidate sources

| Source | Coverage and time | Access and release constraints |
| --- | --- | --- |
| [RainViewer Weather Maps](https://www.rainviewer.com/api/weather-maps-api.html) | Coverage depends on participating radars. The returned frame time is when a composite was generated, not the observation time of every pixel. | The [free API](https://www.rainviewer.com/api.html) is for personal or educational use. Its [transition notice](https://www.rainviewer.com/api/transition-faq.html) says the retained service has past frames only, maximum zoom 7 and 100 requests per IP per minute. Do not ship it on an assumption that public access permits production use; obtain applicable terms first. |
| [NWS radar services](https://www.weather.gov/gis/cloudgiswebservices) | US regional products; the [NCEP directory](https://opengeo.ncep.noaa.gov/geoserver/index.html) lists separate regional layers. The selected CONUS product advertises frame times and a broad footprint. | Recheck current service capabilities, request and caching policies, and production reliability before release. No offline download right or availability is assumed here. |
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

Verify actual rendering, offline transitions, map comparison, lifecycle
cancellation and stale or missing responses on a device before release. The
status cannot identify individual failed tiles or coverage gaps; it explicitly
warns that data may be incomplete. Confirm the selected products' current terms
and service behavior before release.
