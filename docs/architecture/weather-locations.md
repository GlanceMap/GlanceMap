# Weather locations

The companion Weather page has three sources: the explicitly requested current location (Here),
a map-selected point (Map) and a typed place (Search). Route weather lives in the Activity (`todays-hike-weather.md`),
which forecasts several route points for the planned arrival at each; the Weather page's former
Route source, which forecast one route point from now, was removed. Choose on map opens the retained
main map: tap/long-press a point, choose a POI or search result, or use the map centre.
Selection returns to Weather and loads that point. Cancel returns without replacing the
previous weather target. The forecast page needs no imported route.

Search opens a field under the source chips. It runs the map screen's own place search
(`PhoneMapSearchController` over `PhoneMapSearchRepository`, the same Photon/BAN lookup and live
typing pause) in `LocationWeatherViewModel`, without downloaded POI files, ranked around the shown
or remembered weather point. It follows the general Online search setting; with it off, the field
says so. Picking a result loads its forecast under the result's name.

`LocationWeatherController` owns the Weather page forecast. It does not write Trip Plan,
Activity or Live Hike weather. Debug capture logs `event=weather` requests and outcomes
(source or failure reason only). Changing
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

## Place names

For Here and map-picked points, Weather names the town or area with Photon's reverse lookup
(`WeatherPlaceNameLookup`), only while online search is enabled. The point is rounded to three
decimals (about 100 m), the lookup runs alongside the forecast request, and failures leave the
point unnamed. The name is stored as `placeName` on the forecast location and saved with the
snapshot, so cached and history forecasts keep it offline, and a refreshed forecast of the same
point reuses the previous snapshot's name instead of looking it up again. The header
shows the name before the coordinates (or after a picked place's own name); History uses it as
the entry title. Older saved route forecasts keep their point label ("Route start").

The Details tiles are laid out in rows of two with equal heights, and an odd last tile spans the
row. Choose on map uses the compact top prompt, clear of the pointer and the bottom panel.

## Units and forecast model

Weather text follows General settings > Units. Forecasts are always requested and saved in metric
(°C, km/h, mm, cm, m); only the shown text is converted (`WeatherUnits.kt`) on the Weather page,
in the Hike planner and in Trip Plan. Warnings and thresholds keep comparing the metric values,
so a gust warning means the same in both unit systems. `PhoneGeneralSettingsPreferences` publishes
the units at app start and on every save, like the clock format.

General settings > Weather (`GENERAL_WEATHER`, `PhoneWeatherSettingsContent`) has the Weather forecast choice
(`WeatherForecastModel`), which used to sit in User profile. The gear left of History on the Weather page opens
the same settings in a bottom sheet (`WeatherSettingsSheet`); it saves only the model over the stored General
settings and, when the model changes, reloads the shown place (not a History snapshot). The model is published as
snapshot state (`WeatherForecastModelSelection`), and the map's copy of General settings follows it
(`rememberPhoneGeneralSettingsSlot`), so a later General change on the map never saves the old model back. The
choices: Automatic, ECMWF
(`ecmwf_ifs`), Météo-France (`meteofrance_seamless`), DWD ICON (`dwd_icon_seamless`) and
MeteoSwiss (`meteoswiss_icon_seamless`), all from Open-Meteo, so nothing new is sent and the
privacy policy is unchanged. Automatic sends no `models` parameter. Any other choice asks for
`<model>,best_match` in one request; Open-Meteo then suffixes each hourly and daily series with its
model, and `mergeOpenMeteoModels` keeps the chosen model's value wherever it has one and Automatic's
otherwise. Measured for the Alps on 2026-11-28: Météo-France covers 4 days with no rain chance,
freezing level or snow depth, MeteoSwiss 5 days, ICON 8, and ECMWF has no freezing level or
700 hPa data, so those come from Automatic and every model still shows ten days. Current
conditions come from the chosen model. The forecast saves its model, the credit line names it
("Weather data by Open-Meteo.com · Météo-France"), and a cached or saved forecast from another
model is fetched again instead of reused; the stale fallback after a failed request may still show
the previous model's forecast, credited to it.

## Saved forecasts

Weather reads the existing app-private forecast cache when the page opens. History lists
saved forecasts newest first, with their place, coordinates and fetch time. It includes
snapshots from route and hike weather because those flows share the cache. Opening an
entry displays that exact snapshot offline, with hours and dates anchored to the fetch
time. Refresh is explicit and uses the saved coordinates and elevation. The existing
limits of 12 snapshots per location and 96 overall apply.

Each snapshot is its own JSON file in the weather folder (`FileWeatherForecastStore`), named
`forecast_<lat>_<lon>_<elevation or n>_<fetch time>.json` after its place bucket (about 100 m)
and fetch time. Finding a place's latest snapshot lists the folder and parses one file; saving
writes one file and deletes those beyond the limits, oldest first. Earlier versions kept every
snapshot in one `snapshots-v2.json` file of up to several MB, rewritten on every save; the store
splits that file into snapshot files and deletes it the first time it finds one, including one
brought in by a storage move. Reads and writes run on the IO dispatcher, never the caller's
thread; every store instance shares one lock and the parsed snapshots, held softly while each
file's modification time and size are unchanged, so a file rewritten elsewhere is parsed again.
Each read and write logs its duration to the capture (`event=store`). Trip Plan loads a
day's points in parallel, at most 6 weather requests at once across the plan.

Leaving and reopening Weather keeps the last forecast shown (place or saved snapshot);
opening the menu entry no longer resets it. The last source used is saved
(`WeatherSourcePreferences`: Here alone, or Map/Search with the point and its label). When there is
nothing to show, such as on the first visit after the app restarts, Weather opens on that source:
Here asks for the current location again, Map and Search reload their place. Without a saved
source it opens the newest saved forecast as a saved snapshot, as before.

History's Clear history button asks for confirmation, then deletes every shared snapshot
file, the forecasts saved for the map (`weather-map-overlay.md`) and the location repository's in-memory cache. Because Trip Plan and Activity
weather share those files, they need a fresh load before they work offline again. A displayed
saved snapshot is cleared with it; a live forecast on screen stays. If deletion fails, a toast
says so and the history is unchanged.

## Page layout

The page is kept to what matters outdoors, in this order:

1. One row of Here / Map chips picks the source; neither is selected before a place is chosen.
   Below it the place (a map-picked name, the town or area, or coordinates) with its height: the
   saved point's elevation when it has one, otherwise the terrain height Open-Meteo used
   (`placeElevationMeters`). The app's elevation icon stands before the height, and TalkBack
   reads it as the word "Elevation". One muted line gives the update date and time ("Updated Fri 27 Nov,
   09:48") and the cached state.
2. Today at a glance (`WeatherTodaySummary.kt`): temperature now, feels-like and condition;
   today's low and high, sunrise and sunset, and daylight left while the sun is up (not for a
   saved snapshot).
3. Warnings for the next 12 hours, the current hour included, only when there is one
   (`WeatherWarnings.kt`): the first wet stretch (an hour with a rain, snow or storm code, or
   at least 50% rain chance) with its highest chance, total mm and end; the strongest gust from
   50 km/h; the lowest feels-like at or below 0 °C; and the first hour with medium or high storm
   risk. Gust and cold thresholds match the Hike warnings. This replaces the old
   "Rain chance rises…" hint.
4. Next hours: current conditions (labelled Now, or the update time once the forecast is older
   than the current hour) and then 24 hours ahead across midnight. Under each tile's icon is the
   same short condition word as in the parts of a day (item 6). Each tile adds the wind speed with
   an arrow pointing where the wind blows to and, when any hour of the row has at least 0.1 mm, the
   rain amount under the rain chance.
5. Details for the selected hour ("Details now" or "Details at 10:00"), as two-column tiles
   (`WeatherDetailsGrid.kt`). Rain (chance, mm, feels-like) and wind (speed, direction, gusts)
   are always shown. The others appear only when the forecast has their data:
   - 0° level, and whether it is above or below the point;
   - Higher up: the 700 hPa level (about 3000 m) with temperature and free-air wind, only when
     it is at least 300 m above the point, so it disappears in high mountains and is kept for
     valleys and towns below it;
   - Storm risk from CAPE: low below 300 J/kg, medium from 300, high from 1000, and always high
     with a thunderstorm code;
   - Visibility: poor below 1 km, moderate below 5 km, otherwise good, with low cloud cover;
   - Snow, only with snow on the ground or falling that hour;
   - UV with its WHO band, and that day's peak when it is higher.
   Saved forecasts from before these fields existed simply show fewer tiles.
6. Days from today (`dayNote`): rain chance from 10%, icon, one note and the low/high. The note
   is storm risk, else snowfall from 1 cm, else rain from 1 mm, else "Dry", then gusts from
   40 km/h. Tapping a day opens morning, afternoon, evening and night (06–12, 12–18, 18–24,
   00–06 of the next day), each with its most severe WMO code, temperature range and highest
   rain chance. Parts without hourly data are omitted. Under each part's icon a one-line short
   condition word (`route_weather_part_*`, grouped like the icons; rain showers keep their own
   word) names it, so drizzle dots are not mistaken for snow; screen readers get the full
   condition name instead.

The request adds wind direction, UV, CAPE, low cloud, snow depth, snowfall and the 700 hPa
height, temperature and wind to the hourly data, wind direction to current conditions, and
the daily snowfall sum. Open-Meteo counts a request with more than 10 variables as several
calls (34 variables now instead of 22), so each forecast location counts as about three and a
half calls instead of about two; the free non-commercial limits stay far above one person's use.

Fixture tests cover fresh-fix validation, missing permission/fix, selected location and refresh,
cache display, source changes, cancellation and late replies. Compose tests cover no-GPX
entry actions, hour selection, day parts, generic location labels, refresh and the map-centre/cancel controls. Real-phone
verification remains necessary for permission denial, GPS availability, selecting points and
search results on both map renderers, returning/cancelling, and cached/offline forecasts.
