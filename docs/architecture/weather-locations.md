# Weather locations

The companion Weather page supports the existing GPX route forecast plus explicitly
requested current-location and map-selected forecasts. Choose on map opens the retained
main map: tap/long-press a point, choose a POI or search result, or use the map centre.
Selection returns to Weather and loads that point. Cancel returns without replacing the
previous weather target. The forecast page needs no imported route for either new mode.

`LocationWeatherController` owns only the standalone location forecast. It does not write
`RouteLibraryViewModel.routeWeatherUiState`, Mission Plan or Live Hike weather. Changing
locations clears the old forecast immediately; refreshing the same location keeps its
forecast visible. Requests cancel when superseded or when the weather page stops, with
generation checks against non-cooperative late replies. A cancelled late location fix
cannot start a forecast request. Leaving the screen does not schedule a future refresh.

Current location uses the existing foreground fine/coarse permissions. It requests one
balanced-power Google Play services fix, accepts a monotonic fix age of at most two minutes,
and waits at most 20 seconds (15-second location acquisition request). Missing permission,
missing/stale/future fixes and invalid coordinates produce a recoverable error with map
selection still available. Cancellation cancels the location token. No recording, background
permission, navigation mode, GPS cadence or watch behavior is changed. The app requests a
new phone fix only when the user chooses Current location again.

Both modes reuse Open-Meteo, existing hourly/daily presentation, forecast timezone handling,
refresh, and the bounded shared app-private cache. Optional elevation is omitted for these
points so the provider can use its terrain model. Cached data retains its actual forecast
coordinates and gets the current requested display label. The cache/stale indicators remain
visible. The current and map-selected coordinates are disclosed in the companion/public
privacy policies; there is no new weather service, dependency, credential or automatic
background polling.

## Saved forecasts

Weather reads the existing app-private forecast cache when the page opens. History lists
saved forecasts newest first, with their place, coordinates and fetch time. It includes
snapshots from route and hike weather because those flows share the cache. Opening an
entry displays that exact snapshot offline, with hours and dates anchored to the fetch
time. Refresh is explicit and uses the saved coordinates and elevation. The existing
limits of 12 snapshots per location and 96 overall apply.

Leaving and reopening Weather keeps the last forecast shown (route, place or saved snapshot);
opening the menu entry no longer resets it. When there is nothing to show, such as on the first
visit after the app restarts, Weather opens the newest saved forecast as a saved snapshot.

History's Clear history button asks for confirmation, then deletes the whole shared snapshot
file and the location repository's in-memory cache. Because route, Mission Plan and Hike
weather share that file, they need a fresh load before they work offline again. A displayed
saved snapshot is cleared with it; a live forecast on screen stays. If deletion fails, a toast
says so and the history is unchanged.

## Page layout

The page is kept to what matters on a hike. One row of Here / Map / Route chips picks the
source (Route opens the GPX picker); below it a single place line (route and forecast point,
a map-picked name, or coordinates for generic points) and one muted line with update time,
today's sunset and the cached state. The hourly row starts with current conditions (labelled
Now, or the update time once the forecast is older than the current hour) and then looks 24
hours ahead across midnight. One detail line follows the selected tile: rain chance, wind with
gusts and freezing level, plus visibility only below 5 km. Rain chance is shown in the hourly
tiles, day rows and day parts only from 10%. The day list starts tomorrow; tapping a day opens
morning, afternoon, evening and night (06–12, 12–18, 18–24, 00–06 of the next day), each with
its most severe WMO code, temperature range and highest rain chance. Parts without hourly data
are omitted. The rain-increase hint is kept and now spans the next 24 hours.

Fixture tests cover fresh-fix validation, missing permission/fix, selected location and refresh,
cache display, source changes, cancellation and late replies. Compose tests cover no-GPX
entry actions, hour selection, day parts, generic location labels, refresh and the map-centre/cancel controls. Real-phone
verification remains necessary for permission denial, GPS availability, selecting points and
search results on both map renderers, returning/cancelling, and cached/offline forecasts.
