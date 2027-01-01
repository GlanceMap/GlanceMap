# Weather on the map

The Layers panel's **Weather forecast** overlay draws rain, snow and storms over the phone's 2D map, colours the open
activity's route by the weather met on it, and adds a time bar. It answers "will I get wet, where and when?", so it
draws only what falls: clouds would grey the whole map, and stay on the Weather page.

Code: `map/weather`, drawn by `map/maplibre/MapLibreWeatherOverlay.kt` (online maps) and
`map/mapsforge/PhoneWeatherOverlayLayer.kt` (offline maps). The 3D view has no weather,
so its tile is greyed there.

It is not the live **Rain radar** of `live-conditions-investigation.md`: that shows what was measured minutes ago and
needs internet, this shows what is forecast for a chosen hour and also works from a saved forecast. Their colours would
mix, so turning one on turns the other off (`ShowRadarOrForecast`). The same goes for **Snow cover**, which shows snow
lying on the ground in violet, where the forecast shows snow still to fall.

`WeatherMapLayer` holds what is drawn. The map screen reads only the route and the marker from it; the areas are read in
the map's own slot and the bar in the bar, so sliding, playback and moving the map do not compose the screen again.

## When it asks for a forecast

`PhoneMapSettings.weatherOverlayEnabled` is not saved, so every start of the app begins without weather.
`WeatherMapController` loads only when the user turns the layer on, opens, changes, closes or hides an activity while it
is on, or presses refresh. Closing or hiding one loads the middle of the map instead. Moving the map or waiting never
sends a request; off the loaded area the bar says so instead. So without a walk the area takes the map's zoom when the
layer is turned on or refreshed. Turned on again after zooming well out of the loaded area (`isLargeEnoughFor`), it keeps
that area on the map while a larger one loads.
A saved forecast shows first. A new one is requested when that is older than 30 minutes, like the app's other
forecasts, or does not reach the whole time. A failed request keeps the saved forecast with its age, in the error colour
once it is over three hours old, about how often the models start afresh.

## The forecast

- **Area**: the route's bounds plus 8 km, at least 24 km a side, so weather coming towards it shows. With no planned
  walk ahead, as much as the map shows around its middle, from 24 to 100 km a side (`weatherMapSpan`); beyond that the
  points would lie so far apart that showers fall between them. The whole window counts, also what a panel covers, since
  the panel closes again. Areas over the 180° meridian or near a pole are refused.
- **Points**: evenly spaced, at most 256 (`WEATHER_MAP_MAX_POINTS`) and at least 1.5 km apart, since the finest
  models step 1 to 2 km: about 1.6 km apart over 24 km and 6.7 km over 100 km. One request to Open-Meteo carries them
  all, and counts as one call for each point (two with a chosen model, which is asked together with Automatic as
  elsewhere). The free limits are 600 a minute and 10,000 a day, so more points would fail with a chosen model. The
  privacy policy names the maximum, in every language.
  Checked on 29 December 2026 on two rainy half days in the Alps, whole hours: wet or dry differed from a finer grid
  for about 1 % of the places with points every 2.4 km, 4 % every 5 km and 7 % every 10 km.
- **Time**: from now to an hour after the arrival, or from an hour before a departure more than six hours away; a day
  with no walk, the longest that still comes in quarter hours (10 to 100 kB sent, more with a chosen model). Quarter
  hours up to two days ahead and for at most a day, whole hours otherwise. Open-Meteo has real quarter-hour data for
  Central Europe and North America and interpolates hours elsewhere.
- **Stamps** describe the step before them, as in `todays-hike-weather.md`. A forecast ends at the first step any point
  has no value for, so unknown weather is never drawn as dry.
- **Kinds**: a storm code wins, then snow (its code, or at least half of the water), else rain. Levels start at 0.2, 2.5
  and 10 mm/h; the last two are the German weather service's limits for moderate and heavy rain.

`FileWeatherMapForecastStore` keeps the last 12 forecasts as `map_<fetched at>.json` in the weather folder, for offline
use. They move with the data storage, and **Clear history** on the Weather page deletes them.

## Drawing

`WeatherMapShapes.kt` turns one time step into outlines: the grid is refined four times, traced with marching squares and
its corners rounded. Outlines need no tile cache and stay sharp at every zoom. Between a wet and a dry point the rate
falls evenly, so the drawn edge is a guess within one cell, never a precise boundary. Rain and snow meet without
overlapping.

Areas are solid but see-through (`WeatherMapStyle.kt`), because place names are part of the picture on offline and raster
maps. On vector maps, and with upright names on offline maps, they go under the names. They always lie under the route
and markers. A thin grey line marks the
edge of the forecast: beyond it the weather is unknown. Between zoom 14 and 16 the areas fade out, since one cell then
fills the screen; the time bar still names the weather.

## Route and time bar

The route's colours show the weather at the planned arrival at each part, whatever the slider's time. They come from the
map's forecast where it reaches, so the route agrees with the areas around it, else from the activity's own forecasts,
which are often on the phone when the map's is not. The activity's graph and warnings keep using only the activity's own
forecasts at up to eight places, so they can differ a little from the map.

The bar looks like the map comparison slider, which it sits above when both are on: a small card between two round
buttons, refresh at its left and close at its right (`WeatherMapTimeBar.kt`; the comparison slider keeps its own code).
Above the slider are the picked time with its weather and how much falls (`amountText`), where the hiker plans to be
then, or in the middle of the map without a walk ("21:15 · Light rain · 1.2 mm/h"). Off the loaded area the same line
says there is no forecast here. Rain is in mm an hour, snow in cm of fresh snow an hour by Open-Meteo's rule (10 mm of
water make 7 cm), or both in inches. Below the slider are the names of all three colours, also while it is dry. So the
card has one height whatever the weather, and it keeps that height while a first forecast loads. Just under the refresh
button is when the forecast was made, in the error colour once it is over three hours old. A docked panel hides none of
it. Open-Meteo's credit stands with the map's own credits while the layer is on (`weatherMapAttribution`).

Times are the plan's, as on the graph, and do not follow a hiker who is early or late. The slider
moves the areas and a marker to where the hiker plans to be. Moving the graph's cursor moves the map's weather to that
time and takes over from the slider; using the slider ends the graph's inspection, so only one marker shows. While the
activity's playback is open the weather follows its marker in steps of five planned minutes, and the slider moves the
playback instead (`WeatherMapPlayback.kt`).

## Checks

Unit tests under `map/weather` cover the grid, request, parsing, storage, loading rules, outlines (random grids compared
with the forecast) and route stretches. On a phone, check both map engines, a map comparison, dark names under heavy
rain, the slider while sliding fast, airplane mode with a saved forecast, the credit line above the scale bar, and the
recording chip above the bar.
