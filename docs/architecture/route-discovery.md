# Find trails

**Find trails** lists the marked hiking trails of the area on the map. It is one tab of the Activity panel, beside the
Trip tab, and opens from the left menu, the Activity's "+" menu and its empty state. Trails are browsed inside that tab;
a trail gets a tab of its own only once it is opened in Activity. Trails come from one provider, Waymarked Trails, which
publishes the hiking routes of OpenStreetMap. The Route Library stays the only store for saved routes: nothing else is
kept on the phone.

> **Before a release:** the operator has not been asked whether an app may use the hosted service this way. That has to
> be settled first. The privacy policy and the Play privacy checklist name `hiking.waymarkedtrails.org`, which receives
> the area shown on the map.

## Parts

| Part | Where |
| --- | --- |
| Provider requests and parsing | `discovery/Waymarked*.kt`, `TrailLines.kt`, `TrailSign.kt`, `TrailTerrain.kt` |
| Recent results and time limits | `discovery/TrailDiscoveryRepository.kt` |
| When to ask, what to list | `discovery/FindTrailsViewModel.kt`, `TrailSearchArea.kt` |
| The tab itself | `hike/PhoneHikeTrailsTab.kt` |
| Length, climb and time of listed trails | `discovery/TrailSummaries.kt` |
| Where a trail starts, and whether it is a loop | `discovery/TrailEnds.kt` |
| Filters | `discovery/TrailFilters.kt`, `TrailFiltering.kt`, `TrailFilterPreferences.kt`, `TrailFilterBar.kt`, `TrailFilterMenuState.kt`, `TrailFilterChoices.kt`, `TrailFilterPresets.kt` |
| Saving, opening and planning | `discovery/TrailLibrary.kt` |
| Panel | `discovery/FindTrailsPanel.kt`, `TrailList.kt`, `TrailRow.kt`, `TrailDetails.kt`, `TrailFacts.kt`, `TrailHeightGraph.kt` |
| Map side: live area, framing, taps | `map/PhoneMapFindTrails.kt`, `PhoneMapFindTrailsTaps.kt` |
| Pick on map | `discovery/TrailPlacePick.kt`, `map/PhoneMapTrailPlacePick.kt` |
| Signs and picked trails | `discovery/TrailsOnMap.kt`, `map/overlays/PhoneMapTrailSignBitmap.kt` |
| Trail lines | `map/overlays/PhoneFindTrailOverlays.kt`, `map/gpx/PhoneMapTrailLook.kt`, `map/mapsforge/PhoneOfflineTrailLine.kt` |

The lines are on the map while the Activity panel is open with the Find trails tab selected (`showsFindTrails`). The tab
is saved with the other tabs, the opened trail is not. `PhoneMapBackNavigation` goes from the expanded panel to
the trail, then to the list (first the trails of one place, when those were picked), then to the map.

An opened trail shows its numbers and height graph. **More info** below them fills the screen with the panel and shows
the rest; it stays in place as **Less info**, which brings back the short view from its top.

## On the map

- Every listed trail is a thin purple line on a white casing. Its **sign**, the same as in its row, stands where it
  starts. Starts that would hide each other (22 dp, at the scale the map came to rest at) share one sign with a small
  count, at a start that really exists.
- A **dashed** line has no sign: the trail starts outside the searched area, is in several pieces, or its start is not
  known yet. It gets its sign once its details are read.
- A tap opens the closest line. Where lines run together, or on a sign with a count, the panel lists only those trails
  ("4 trails here") and the others turn thin and grey (`TrailsOnMap.pick`). A small ring marks where a picked A to B
  trail ends. Back returns to the whole list; a filter or a move that takes them all off the list does too.
- An opened trail is a wide line with direction arrows, S and E. A loop has one green and red S/E marker instead. The
  other lines are grey and have no signs.

Online, all lines share one source in drawing order, and dashed ones have a layer of their own, as MapLibre has no
dashes per line. Offline, new lines always enter under the others, so `orderPhoneOfflineTrailLines` restores the order
afterwards. Mapsforge stretches its drawing up to 2x between two zoom levels; `PhoneOfflineTrailLine` scales the width
back, so the thin lines are as wide as online. Saved tracks still get wider that way.

## Live search

The list follows the map, but the provider is asked as little as possible:

- A search starts 0.6 s after the map comes to rest, only while the panel is open with no trail opened. Movements under
  about a twentieth of the map's width do not count, so following a walker still lets the map settle.
- The search covers 1.3 times the visible half-width (1 to 25 km). While the map stays inside it, the trails already
  found are only filtered and sorted again. Zooming in does not ask again either, unless the area had more trails than
  the provider lists.
- Above a half-width of 15 km nothing is asked and the panel says to zoom in.
- There, and where no trail is found, **Pick on map** closes the panel and takes the next map tap, on a place or a POI
  alike. The panel then opens again and the map zooms in on that place. The close button and Back only bring the panel
  back; opening another tool or the search ends the pick.
- **Search a place** and **Pick on map** are also in the tab row's three-dot menu while the Find trails tab is
  selected (`findPlaceOption`), so another place can be chosen from a list of results. The menu only leaves its wish in
  `TrailPlacePick.asked`; the panel, which has the map's actions, leaves an opened trail and carries it out.
- When there is no list, the title and its sentence come first and the buttons share one row that wraps
  (`FindTrailsMessage`). The panel is often under 200 dp high, so the icon is left out below 210 dp.
- After a failure, or while offline, nothing is asked until **Try again**. There are no automatic retries.
- Searches are kept for five minutes (24 of them), details with heights for the last eight trails, and the length and
  difficulty of 400 listed trails, all in memory.

A row says what is known, most useful first: length, time, climb, loop or A to B, a ride or the difficulty, distance
away. Unknown facts are left out. The facts always take two lines, so the list stays still when they arrive; what does
not fit is cut at the end. The distance away and most loops are known at once. The rest needs the trail's details and
heights, **two requests per row**, only for rows on screen for 0.4 s and two at a time. With a filter on, these rows
also get what the filter did not need. Long-distance trails (`INT` and `NAT` networks) are skipped, as they can be
several megabytes. A trail whose only name is the number on its sign is called "Trail 22".

Up to 40 trails are listed: named ones first, then nearest first, by how close the line passes to the middle of the
map. A trail whose mappers gave no name, number or places comes last, as "Unnamed trail".

## Filters

One row of chips, after a button that clears them all once one is on, opens the ready-made ranges of a filter
(`TrailFilterPresets`). Ranges side by side combine, and a tap on a selected end takes it off. The pencil opens a small
window for the hiker's own From and To, in the units of the app's settings; it is a window because the keyboard would
cover the half-screen panel. Nothing is selected until the hiker chooses it, and what the former sliders had stored is
dropped once. The number of trails is in the tab (`trailTabCount`), not in a row of its own.

**Loop or A to B** comes first; choosing neither shows both. It is mostly settled by the search itself (33 of 40 trails
around Innsbruck on 2026-12-23), so only the trails left open are read.

All filters narrow the list and the lines on the map together, and are kept between uses. The provider's list has no
distance, time, climb or difficulty, so while one of those is on **every listed trail is read** (at most 40), nearest
first and two at a time. This sends the provider clearly more requests than browsing without filters, which matters for
the agreement still to be made with its operator.

- Distance and difficulty need one request per trail. Time and climb need a second one for the heights, which is
  skipped when distance or difficulty already rules the trail out.
- What was read is kept with the summaries, so changing a filter asks only for what is missing.
- Long-distance trails and trails too long to open are never read; they count as longer than any limit.
- A trail that lacks a needed value (no grade, gaps in the line, a ride for the loop filter, a failed request) is listed
  under "Not enough data to filter" instead of being hidden. A failed request is tried again when the filters change or
  the tab is opened again.
- Leaving the tab stops the reading.

## Waymarked Trails

`list/by_area` returns up to 100 relations in a Web Mercator box, most important networks first, and drops the rest,
which are the local walks. A full list is therefore requested again for half and then a quarter of the radius. One
`list/segments` request then gives simplified lines, which are drawn on the map, measured and tapped. A search makes
one to four requests (twice that across the date line). Without the lines the trails are still listed.

Opening a result loads `details/relation/{id}` and then `way-elevation`, on demand
(`WaymarkedGeometry.kt`, `WaymarkedElevation.kt`). The result is **one walk from start to end**:

- Variants and approaches (`appendices`) are left out, and where the two directions differ only the
  forward one is used. This is how the provider measures its own length; on 13 real trails checked on
  2026-12-17 the two lengths agreed within 0.2%.
- Cable cars, ferries and trains (`TrailTransport.kt`) are left out of the line, distance, climb, time
  and GPX. The walk resumes in a new segment and the details name the ride.
- A jump of more than 25 m between ways, other than a ride, marks the trail as having gaps. Smaller
  jumps are mapping joins. Either way the jump is a new segment and is not walked.
- Heights are placed along each way in whichever direction fits its sampled positions. They are
  averaged over 50 m either side and ups and downs still under 10 m are flattened, because the terrain
  grid wobbles on slopes and would overstate the climb. All heights are dropped if any walked way has
  none. The climb stays an estimate that leans high: the Tour du Mont Blanc comes out about 10% above the
  highest commonly published figure (10,600 m), against 25% without averaging. A wider average understates
  short trails.
- **Climb and hiking time are shown together, and only with complete heights and no gaps.** The time
  is the TrailCore estimate, so it would be far too short without the climb.

**Ends from the search.** The simplified lines are cut exactly at the edges of the searched box. A line in one piece
whose first point is not on an edge therefore begins at the trail's real start; on four trails compared with their
details it was the same point. When its last point is not on an edge either, it also tells whether the trail is a loop
(`endsWithin`). The details go before the search once they are read. OSM's `roundtrip` tag is not used: it was on 11 of
100 trails and is not in the list. Some trails called "Rundweg" are not closed in the data and show as A to B.

**Difficulty** is the hardest `sac_scale` of any walked way, however short, and is labelled "Hardest part". The easiest
grade is only shown when at least 80% of the length is graded. **Surfaces** are shares of the walked length, hidden when
more than half is not recorded. A trail is a **loop** when it ends within 200 m of its start
and within a tenth of its length, so a 130 m path with ends 120 m apart is not one (`isTrailLoop`, the only such rule);
a trail with a gap or a ride gets no type. Conditions are never checked and the details say so.

The **sign** (`TrailSign`) is read from `symbol_id`: background colour, stripes and label. It is a likeness, not the
provider's artwork. Unknown shapes are left out.

A failed elevation request never fails the trail; it is asked for again the next time the trail is opened. Trails over
40,000 points or 4 MiB, such as the whole of the E2, are reported as too long to open, without a retry.

The hosted API is an external dependency with no established SLA or permission agreement. Its open server code does
not establish a hosted-service guarantee. Production deployment must confirm acceptable use with the operator or use
an approved compatible backend.

## Requests and failures

HTTP uses HTTPS, no redirects, an 8-second connect timeout, a 22-second call timeout, a 25-second limit per step and a
4 MiB decompressed response limit. Cancelling cancels the call. URLs, response bodies and exception messages are never
logged or shown. External text is shown as text, never as HTML. A malformed record or line only loses its own trail;
invalid geometry makes a trail impossible to save rather than connecting across the missing part.

## Saving

**Save to Library** writes escaped GPX 1.1 with the trail's source, ID, operator, licence, attribution and address, and
goes through `RouteLibraryRepository.saveGpxRoute`. `publishedTrailId` in the Library index makes saving idempotent and
tells the panel which trails are already saved; a trail deleted from the Library can be saved again. Saving selects the
route. **Open in Activity** and **Trip Plan** save the trail first if needed. Open in Activity opens it in its own tab
(`PhoneHikeViewModel.openNewTab`) and starts nothing: the Active activity stays, and navigation starts from that tab.
Trip Plan asks for the days in the Activity's own Plan as a trip dialog, then creates that trip. A trail left while it
is still being saved is kept but not opened. **Send to Watch**, offered once the trail is saved, goes through the
Activity's own path. Saved trails work offline because they are ordinary Library routes.

## Removed sources

Overpass, Geotrek, Wanderer and DATAtourisme, their settings page, the merging of sources and the separate Downloaded
list were removed on 2026-12-17: they were never offered to users, and most needed an endpoint, key or agreement that
the app does not have. The `DATATOURISME_API_KEY` build property is no longer read. A test phone that used the hidden
screen may keep an unused `route-discovery/offline.json`; its saved routes are still in the Library. To add a source,
implement `PublishedTrailProvider` with bounded HTTPS requests, complete geometry, its attribution and fixture tests.

## Validation

Unit tests use local fixtures, never live endpoints. `WaymarkedTrailDataTest` and `WaymarkedNearestTrailsTest` cover the
Waymarked rules, including a captured real trail; `FindTrailsViewModelTest` when a request is made; `TrailEndsTest`
starts and loops; `PhoneMapFindTrailsTest` taps, zoom limits, lines and signs. Live service behaviour, map readability
outdoors and saving to a real watch need checks on devices.

References: [Waymarked Trails API source](https://github.com/waymarkedtrails/waymarkedtrails-api),
[OSM attribution and ODbL](https://www.openstreetmap.org/copyright),
[`sac_scale`](https://wiki.openstreetmap.org/wiki/Key:sac_scale).
