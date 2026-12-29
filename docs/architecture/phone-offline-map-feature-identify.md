# Phone offline map: tap to identify

On the phone's offline (Mapsforge) map, a plain tap on a named feature drawn by the
map, such as a peak, pass, hut, lake, trail or road, opens the place card (see `phone-map-popups.md`) with its name,
type and, when the map file has it, elevation. Points can be added as a hike checkpoint
from the card. The card can also prefill the POI creation form, or create a route from the
current location and start phone turn-by-turn guidance. Navigate first opens a small dialog
(`PhoneMapNavigationDialog`) with the place's name and Hike | Bike, starting on the last new
route's choice; while guidance runs, the same dialog asks whether to replace it. The route uses
the configured online or offline BRouter source and Balanced hike or Touring bike, is saved in
the Library with that choice, and reports routing failures with download guidance. The existing
session continues until the new route has been created successfully. Online (MapLibre raster) maps are not covered: their tiles carry no data.
Display settings has a "Tap offline map features for details" switch, on by default
(`PhoneMapSettings.offlineFeatureTapEnabled`). Turned off, `PhoneOfflineMapsforgeView` publishes no feature query,
so a tap does everything else it did (closing a card, tools, toolbar toggle) but opens no place card.

## Flow

1. `PhoneOfflineMapsforgeView` keeps an invisible `PhoneOfflineMapFeatureTapLayer` at
   the bottom of the Mapsforge layer stack. Mapsforge calls layer `onTap` only on a
   confirmed single tap, top layer first, so a double-tap zoom never identifies and a
   tap on one of your POI markers stays with the marker. The layer never consumes the tap.
2. The layer converts a 24 dp finger tolerance into metres from the current ground
   resolution and publishes a `PhoneOfflineMapFeatureQuery` (map file, point, zoom,
   tile size, tolerance) through `onMapFeatureTap`.
3. The touch-up path still sends `onMapTap` first, as before. `CompanionMapScreen`
   records a `PhoneMapIdleTap` only when no tool claimed that tap (weather point,
   checkpoint, discovery, distance measurement, POI creation, route tools). The later
   feature query is honoured only when it matches that idle tap: within 1.5 s and
   within the tolerance. Tool modes therefore keep their existing tap behaviour.
   `PhoneMapInteractionState.kt` owns this matching lookup and the screen's existing selection slots.
   While a place card is open, the next map tap only closes it: `handlePhoneMapTap` returns before
   any tool, checkpoint or toolbar handling and records no idle tap, so that tap identifies nothing.
   The tap after that identifies again, so every second tap opens a card.
4. The lookup runs on `Dispatchers.IO`. It opens its own `MapFile`, so it never shares
   the renderer's file across a map swap, reads `readNamedItems` for the tiles that
   cover the tolerance at the current zoom, and closes the file. Only items the map
   file stores for that zoom are considered, which approximates what is drawn.
5. `pickPhoneOfflineMapFeature` ranks hits: the nearest point within tolerance, else
   the nearest line within tolerance, else the smallest closed area containing the
   tap. Items without a name are skipped (a line may use its `ref`), as are
   `boundary`/`admin_level` outlines. Closed highways, barriers, waterways and similar
   loops count as lines, not filled areas.

### Road and house numbers

`PhoneOfflineMapHouseNumber.kt` adds two values to the card. **Road no.** is a named road's or
track's own `ref`. **House no.** comes from `addr:housenumber`: the building under the tap, else the
nearest number within the finger tolerance and at most 15 m. Buildings whose outline was clipped open
still count. A named point shows only its own number, because a neighbour's would look like its
address. With nothing named nearby, the number itself is the feature (`HOUSE`).

Map files do not link a number to a street, so the card never combines the two into an address.
OpenAndroMaps reuses `addr:housenumber` for motorway exits, emergency points and hiking nodes; items
with `highway`, `hike_node` or `peak_dist` are therefore not houses. Coverage depends on the map and on
the zoom: around one point of the Andorra OpenAndroMaps file, 163 nodes and 91 ways had a number at
zoom 17.

A green pin (`PhoneMapPointSelectionMarkerKind.SELECTED_PLACE`) marks the identified spot:
the point itself, the nearest point on a line, or the tap inside an area. By default the pin
stays after its card closes, by hand or by the POI popup timeout, until the next map tap, a
POI selection or a map source change. The POI setting "Remove the map pin when its popup
closes" (`PhoneMapPoiSettings.tapPinClosesWithPopup`) removes it with the card instead.

The pin is drawn in dp at the device density, twice its drawn height with the tip at its
centre, so renderers that centre marker bitmaps put the tip on the spot. On the offline map,
Mapsforge stretches its frame buffer up to 2x at fractional zoom, which made a plain marker
grow and blur. `PhoneOfflineScreenMarker` counter-scales it like the location marker,
draws it on the displayed frame so it stays sharp, and keeps it upright when the map rotates.
A plain tap clears the current card. If a feature is found and the tap also toggled the
toolbar (tap-to-toggle setting), the toggle is undone, so naming a feature keeps the
toolbar as it was. Selecting a POI replaces the card. The card follows the POI popup
auto-close setting and clears when the map source changes.

## Limits

- Map makers clip and split large polygons. In the Freizeitkarte Andorra map a lake
  outline arrives as open pieces, so a tap near its shore names it but a tap in the
  middle may find nothing.
- Map makers use their own tag values (for example `natural=water_tiny`). Types not
  recognised show as "Map feature".
- Visibility follows the map file's zoom levels, not the render theme's rules, so a
  rarely hidden feature can still be identified.

A local probe on that Andorra map (desktop JVM, not a phone) read 35–3133 candidates per
tap in 2–11 ms once warm. The first cold read took 224 ms. Phone timings are logged
as `event=map_feature_identify` in debug captures.
