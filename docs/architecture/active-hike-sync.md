# Active-Hike Synchronization

This document describes the compact watch-to-phone state used to make the companion useful while
a hike is in progress.

## Ownership

- The watch owns GPS acquisition, route matching, off-route detection, progress, ETA, and
  elevation calculations.
- The companion owns the larger-screen briefing and dashboard presentation.
- The companion does not use an active-hike snapshot to make navigation decisions or issue
  guidance back to the watch.

## Contract

`transfercontract/src/main/kotlin/com/glancemap/shared/transfer/ActiveHikeSnapshot.kt` defines a
versioned, dependency-free payload at `/glancemap/active_hike_snapshot`.

It contains the current phase, route identity, remaining and completed distance, progress, ETA,
remaining ascent/descent, off-route state, and a wall-clock timestamp. Version 2 also carries
recording-only active duration, speed, and altitude. Optional metrics are explicitly encoded as
empty fields. Version 1 remains decodable so an updated companion can show routed TBT progress
from an older watch app; unknown versions or malformed fields are discarded.

A watch build with dashboard support adds optional `dash_*` lines without changing the version, so
older phones, which ignore unknown keys, keep working (`ActiveHikeDashboard.kt`):

- `dash_rec_pages` and `dash_tbt_pages` are the watch's recording and turn-by-turn dashboard
  pages: metric ids in slot order, four per page, for the watch's current Hike or Bike profile.
- `dash_recording` is `RUNNING` or `PAUSED` while a recording runs, also during navigation, and
  `dash_profile` is that recording's activity profile.
- `dash_values` holds the raw value of every recording metric the watch records for the profile,
  not only its dashboard tiles (metres, seconds, m/s with pace ids carrying their speed, bpm,
  steps, cadence, watts, hPa, kcal), with its Bluetooth mark. The dashboard's ids come first. It
  comes from the watch's own dashboard calculation (`recordingMetricPhoneValue`), and a value is
  empty whenever the watch would show "--". Turn-by-turn tiles use the snapshot's route fields.
  Both senders build it from the recording view model's full `uiState`: the guidance host's push and
  the listener's reply to a phone request. `recordingPresentationState` drops heart rate, pressure,
  steps, cadence, power and Bluetooth speed/distance, so a push built from it alternated on the
  phone with the request replies and those tiles came and went.

A malformed dashboard is dropped on its own and the rest of the snapshot is kept. The phone skips
ids it does not know, so a newer watch can add metrics.

The phone's live recording view is not limited to the watch's dashboard layout: it shows the
dashboard's tiles first, in the watch's order, then every other metric that has a value, four per
page (`liveRecordingMetricPages`). A missing or empty value means "not available". A metric that
had a value earlier in the same recording from the same watch keeps its tile, showing "—" as the
watch does, so a lapsed sensor reading does not remove a tile and shift the pages
(`keepingRecordingMetricsOf`, kept on each accepted update). A new recording, another watch or
another profile starts again from the metrics it reports. Watch builds
before this change send values for their dashboard tiles only, so the phone shows just those, and
older phones look up only their dashboard ids, so the extra values are ignored.

## Delivery semantics

The phone's two listener services name their own paths in the manifest, so these messages reach only a
running phone app and never start it.

The message is a latest-state hint, not a reliable event log:

- The watch sends immediately when phase, route, or off-route status changes.
- Between changes it refreshes active state at most once every five seconds, and only for 30 seconds after
  the phone last asked (`shouldPushActiveHike`). With Live Watch and the menu closed, a hike therefore
  costs no message per GPS position on either device.
- Lost or reordered messages are safe: the phone keeps the newest timestamp and a later snapshot
  replaces earlier data.
- The phone never persists this stream as hike history.

The watch calculates and pushes from `NavigateGuidanceHost`, which is composed above the watch's pages and
its ambient screen, so updates continue in ambient mode and on other watch pages. They stop when the
watch app is closed. The phone's requests keep the refresh going and cover what the push does not:

- **The phone asks.** While Live Watch or the phone menu is visible, the companion sends an empty
  `/glancemap/active_hike_snapshot_request`. With the menu open it asks every 10 seconds and not
  within 8 seconds of an update; with Live Watch open, every 5 seconds and not within 6 seconds of
  one, so a watch that stopped pushing is asked about every 6 seconds. Either way it asks every 30
  seconds when the watch is idle, paused or finished. "Of an update" is when the phone received it,
  on the phone's clock, since turn-by-turn values keep the time they were calculated and the two
  clocks can differ. Nothing is sent while the phone app is hidden, the screen is off, or the switch
  is off.
- **The watch listener answers** from process-wide state with one normal snapshot, sent once. It
  never creates the recording or GPX view model: a request that woke the process answers idle
  instead of restoring a recording. Older watch apps ignore the request path.

A requested **recording** snapshot is current. A GPS speed older than 60 seconds is left out, since
screen-off GPS may be sparse. **Turn-by-turn progress** is calculated only while the watch app is open, so a
request after it closed returns the last values with their original time and the phone shows them as old. If that
progress is over 60 seconds old and a recording is running, the watch answers with the recording. The phone counts the
age of a recording or a pause from when it received the update, so a watch clock that is off does not matter; for
route progress the watch's own time counts too (`measuredAtEpochMillis`).
The listener does not run guidance. An idle answer from one watch does not replace a session that
another watch reported in the last 60 seconds.

The menu calls this feature **Live Watch** (formerly Watch REC; code and protocol names keep
`LiveHike`/`ActiveHike`).
Its row only opens the screen: it shows the last reported status, with a red icon while a recording
update is at most 60 seconds old and the last update time after that. The switch that stops the
watch from sending lives on the screen. An idle watch shows the waiting screen, not an empty dashboard.

Between updates the phone keeps active and total time counting from the time it received the last
update (active time only while the recording runs), for at most a minute, so they do not jump. When
no update has arrived for 15 seconds while the watch should be reporting, Live Watch shows a small
"Waiting for the watch · last sync" line with the clock time of the last update received. A debug
log line gives how long after the last request each update arrived, for checking on a device.

When the same watch reports idle, or a dashboard with no recording, after a recording, the phone
keeps that recording's last update on Live Watch as "Recording ended at", with a Clear button. An
older watch app's navigation update has no dashboard, so it never ends a recording. A new recording
replaces an ended one, and turning the switch off clears it. It is kept in memory only.

The Live Watch screen is a presentation of this state and shows what the watch dashboards show.
Navigation comes first: route progress, then the watch's turn-by-turn pages. A recording follows
with the watch's recording pages; under navigation only its first page shows until "Show all
pages". Each tile is formatted in the phone's units and language, with the watch's Bluetooth mark,
and bike cadence in rpm. The status bar says how long ago the watch reported (the clock time after
an hour) and names the recording's Hike or Bike profile. A watch app without dashboard support gets
the earlier fixed tiles: completed and remaining distance, time left, ETA and remaining climb and
descent for a route, or distance, active time, speed, altitude and average speed and pace for a
recording. The watch prioritizes an active or paused TBT session over a simultaneous recording for
the snapshot's own fields; the dashboard still carries the recording.

## Companion Trail Intelligence

When the selected companion GPX matches the active watch route by transferred filename or route
title, the companion combines the live distance-from-start with its locally stored GPX profile.
It renders the next planned 30-minute window: distance, ascent/descent, and up to three GPX
waypoints in that window.

This forecast is route-planning information. It is hidden when the routes do not match and does
not alter watch guidance, calculate a safety decision, or make claims about terrain, weather,
water, or hazard conditions.

## Companion Weather Context

The companion loads route weather through a provider-neutral `WeatherForecastProvider` boundary;
the first provider is Open-Meteo. Route weather is shown in the Activity and Trip Plan (see
`todays-hike-weather.md`); the Weather page itself covers Here and map-selected points only.

- A forecast request is always explicit: the companion makes no background weather requests.
- Route forecasts send coordinates from the locally stored GPX route, not the phone's live
  location. GPX elevation is sent when available.
- The response contains current conditions, a near-term hourly outlook, and a 10-day daily
  outlook. It is fresh for 30 minutes in memory, then falls back to the latest locally saved
  snapshot when appropriate. A failed refresh may show that saved snapshot as stale.
- The companion keeps a bounded local forecast history (up to 12 snapshots per route-area and 96
  snapshots overall) in app-private storage. Every weather card shows the snapshot fetch time and
  saved-snapshot count so offline data is never presented as a live update.
- The UI identifies Open-Meteo, links to its site, and labels weather as context rather than a
  navigation, turnaround, or safety decision.
- The current public endpoint is appropriate for the present development integration. Before a
  commercial distribution, confirm the provider's terms or arrange a suitable commercial service
  without changing the companion's provider boundary.

## Companion Trip Plan

The companion can store one local, multi-day trip plan. Each day references an imported GPX
route by ID and can optionally bound it by start and end route distances. This supports both a
separate GPX for every day and multiple days drawn from one long GPX, without copying the original
route files.

- The day sheet's **Open in Activity** opens that day, cut to its GPX section, as a normal tab, so
  its Send to Watch button sends that day. The day sheet's own **Send day to Watch** (shown while
  the watch is used) sends the same cut of the GPX directly, through the same path as the
  Activity's button, and makes that day the Active activity (asking first only when phone guidance
  follows another route). The sheet no longer has a Today's activity button.
- Day distance, ascent, descent, and estimated duration are calculated from the shared trail
  profile over the saved distance range.
- The trip's **Split route by** preference is used when loading one GPX for the whole trip.
  It aims for equal estimated walking time (the default for new and older trips), distance,
  or elevation gain across hiking days and skips days off. Initial boundaries use GPX points.
  Elevation gain falls back to distance when there is no ascent. Editing the preference
  preserves the current stops until the hiker chooses to rebalance.
- The New trip popup can load one GPX (from the Library or phone storage, saved to the Library
  on pick without becoming its selected route, so the Activity does not also open it). Its days counter sits beside Start and End and starts at about seven hours of walking a
  day; **Split equally by** (Time / Distance / Climb) shows only once a GPX is loaded, at the bottom of
  the popup under hikers, start and breaks, as the stage split does when editing a trip. A new trip has
  no notes field; editing the trip offers "Add notes". Create saves
  the trip and splits that GPX across its hiking days. Drawing a new GPX stays on the overview.
- Its Load route picker can tick several GPX (and phone storage can pick several files); each is saved
  to the Library like one. Several GPX start in name order, numbers as numbers ("Stage 2" before
  "Stage 10"), and the popup lists them in trip order (`TripGpxFiles`, state in `TripEditorGpx`). A long
  press on a row drags it to another place (`PhoneReorderableColumn` in long-press mode, as the online
  map order works); the GPX keeps its days and the days renumber. A "Day" column starts each row with
  its day number ("2" or "2–3"), whose menu sets how many days that GPX covers, which changes the trip's
  length. Each row's stats fit one line: distance, ↑ climb, ↓ descent and walking time ("6h52").
  Each starts with one day, and the days counter adds a day to the GPX with the most walking per day or takes one from
  the one with the least (`tripFitDays`), never below one each. Create gives each GPX its next hiking
  days (`planNewTripRoutes`): one day uses the whole file, several are split there by the chosen
  split, shown only then, as linked stages of that file. Days never cross from one GPX to the next.
  The trip is saved before its GPX are planned, so Create first checks that the GPX cover its hiking
  days exactly and that each GPX has a point for every stop between its days (`checkNewTripRoutes`).
  A failed check saves nothing, where it used to leave a trip without its GPX behind. An end date
  picked before each GPX has a day moves to the first that gives one each, as the days counter
  stops there (`TripEditorGpx.endDate`).
- **Breaks per day** is the trip's default break. New hiking days start with it; changing it
  moves the hiking days still on the previous default, and a day given its own breaks keeps them.
  A new trip starts with 60 minutes of breaks and a 09:00 start; a trip made from an Activity keeps the
  start chosen there. Saved trips keep their values, so one saved without breaks still has none. A day off
  switched to a hiking day takes the trip's default breaks.
- A full-route day sends the original GPX. A bounded day is exported as a disposable GPX in the
  companion cache immediately before transfer; it is not added to the route library.
- The watch receives a normal GPX through the existing transfer flow. No watch navigation logic or
  watch-to-phone contract changes are required for this milestone.
- The trip recap's header keeps ← (back to the trip list) and ✕ (closes Trip Plan), with
  the dates, days and hikers on one line ("7 – 9 Dec · 3 days · 1 hiker"). **Update weather** is the
  header's weather icon, like the Activity header: a cloud with ↻ and when the forecasts were
  fetched (red when an older saved forecast stands in), a spinner while any day loads. It refreshes
  every day that has a date in forecast range and a weather location; it is user-triggered and is
  the recap's only bulk network action.
- The header keeps the same layout whatever is filled in. The top bar holds back, the trip name on
  one line, the weather icon, ⋮ and close; the dates, days and hikers sit on their own full-width
  line under it, so the icons never cut them short. Then come the totals line (distance, up/down,
  walking time), a full-width **Plan on map** button and always three equal tiles: **Meals**
  (amber "N to plan" while any meal is unplanned, opening the first such day; green with a check
  once all are planned, showing "N to pack" or "Nothing to pack" and toggling the meal split),
  **Nights** (amber "N to plan", then "N to book", opening the first day with a night to plan or
  book; green "All booked" when done, toggling a line of nights by kind, "Nights · Bivouac 3 · Refuge 2")
  and **Food** (neutral, energy per hiker; tap for hiking +
  resting). Every day's unplanned night counts toward "to plan", the last day's included. Hiking
  days still without a GPX show as a small warning line under the totals.
- It then lists one plain row per day, separated by dividers: the day with a fixed-size weather
  badge (worst sky and temperature range from the saved forecast, "—" without one; the list loads
  nothing itself), a name, stats, meals, night and the day's food energy per hiker. The name line
  shows a name the hiker gave the day, "Day off", a route still to choose, or the GPX's title only
  when the day uses another GPX than the trip's main one (the GPX shared by most hiking days). A
  day name that is only a GPX timestamp (such as "26 11:20") is ignored. The row of the day dated
  today (local date; not the Active activity) is tinted, has a **Today** chip and adds its planned
  start → arrival; with no day dated today, no row is marked. Tapping a row opens a bottom
  sheet for meals, lodging, booking, start time and day actions.
- Only days off can be reordered: long-press and drag one between hiking days (screen readers get
  move earlier / later actions). Hiking days keep the GPX order, and moving a day off keeps linked
  stages linked; dates follow the new slot.
- The trip ⋮ menu edits, duplicates, resets or deletes the trip. **Duplicate as scenario** copies
  the trip and its days under new IDs (linked stages get a new group, so the copy edits
  independently) and can drop meals/nights/bookings or notes. **Reset food and nights** asks first,
  then clears every day's meals and night (type, booking, place name) through the normal day edit,
  so the Library day files and nights follow as after any edit; start times, breaks, notes, done
  marks, days off, stops, GPX and weather places stay. Delete removes the trip and its days only.
  Duplicate and Delete keep GPX files in the route library.
- **Plan on map** opens the trip as a Trip tab in the map's Hike panel. Opening the whole trip
  (no day named) also turns on the trip's Library day GPX files and nights POI file and the GPX and
  POI layers, then fits the camera to every hiking day once the map has a size. This only turns
  things on: other files keep their switches, and nothing is turned off when the map is left. Picking
  a day then moves the camera to that day as before. The hike workspace
  stores only the trip ID, its title and whether the tab is selected; while it is selected no
  single route is selected, so the single-route overlay, plan and guidance camera stay out of the
  way. The Active activity and phone guidance are not changed by opening or closing it.
- The Trip tab's content comes from the Trip Plan state: one coloured map overlay per hiking
  day (its GPX section, at most 1,500 points), its stops, day chips and
  the whole trip's elevation profile. The map shows one S at the trip's start, a moon with the day's number
  at each night ("2–3" when a day off follows at the same place) and one E at the finish. A day that starts
  300 m or more from the previous finish keeps its own S. The selected day's line shows a name the hiker
  gave, "Day off" or a route still to choose, never the GPX's name. Picking a day moves the map camera once. **Open Day N** opens
  that day in its own hike tab, cut to its GPX section, without making it the Active activity.
  **Move nights** opens the existing stage planner.
- On the trip profile, a night shared by two linked stages of the same GPX can be dragged sideways.
  The drop snaps to 50 m, keeps both days at least 500 m long, and saves on release through the
  normal day-edit path, so the next day's start follows and a planned stay is flagged for review.
  The two days' lengths preview while dragging; climb, time and burn update after the save.
  While a night is dragged the map keeps the dragged point centred at the user's zoom, like the
  Hike cursor (at most one camera move every 120 ms; `TripMapCameraEffects`).
  **Undo night move** restores the previous finish, one move at a time, back through the last 20 moves,
  whether the night was dragged on the profile or moved by tapping the map
  (`TripNightUndoHistory`). Ticking a day done, rebalancing or switching trip clears that
  history. Days with their own GPX have no handle.
- A long trip's profile can be zoomed with a pinch (down to a 2 km window), or with the graph's zoom
  actions in a screen reader; one finger pans when it does not grab a night, and a day picked elsewhere slides into view. Holding a
  dragged night in the outer 12% of the zoomed profile pans the view that way and carries the night
  with it (`ProfileEdgeAutoScroll`).
- A trip day opened in its own tab has a back arrow in front of its times and **All days** at the
  bottom. Both reopen the Trip tab even after it was closed. The tab gives the day's number and
  date. **Finish day** is at the bottom too. Finish day opens the Trip tab on
  that day with the same "day done" dialog. A done day shows a tonal **Day N done** instead, and a
  tap on it sets the day back to not done (`TripDayFinishButton`).
- The same night can be moved from the map: a long-press on its moon (within the checkpoint
  tap reach) selects it and draws it in the selection colour, then a tap on the track drops it
  there. The tap is placed on the GPX between the same limits as the arrival slider (both days at
  least 500 m long) and saved through the normal day-edit path; a tap more than 150 m (or the
  long-press reach, if larger) off that stretch asks again. Back or Cancel ends the move.
- A long-press on a Trip tab day chip removes that day. For a linked stage the dialog asks where
  its stretch goes: to the day before, to the day after, or split at the middle between both;
  the first or last stage can also be removed so the trip covers less of the GPX. A done neighbour
  never takes the stretch. Linked stages stay linked, a neighbour whose night moved is flagged
  for review, and dates close up so the trip is one day shorter. Other days are simply removed.
- On a hiking day with its GPX section, **Day off** in the day sheet inserts a new day off in that
  slot and moves that stage and every later day back one day, so no trail is lost and the trip is
  one day longer; a dialog says so. A hiking day without a GPX just changes type.
- A hiking day can be ticked as done (Trip tab's **Finish day**, or the day sheet's menu). The Trip tab's
  actions are one row of equal tiles (`TripOverviewActionTiles`): **Open Day N**, **Finish day** (or
  **Day N done**, which reopens it), **Trip Plan** and **Rebalance**. A tile that does not apply, such as
  the first two on a day off, is left out and the others widen. The tick is a
  `completed` flag on the day; no recording is needed and the day keeps showing its plan. When the
  hiker stopped before or after the planned stop, the dialog's arrival slider corrects the day's
  finish (50 m steps). A linked next stage starts there and absorbs the difference; later nights do
  not move. The last stage of a linked set can only be ticked. A day with its own GPX can stop
  anywhere on that file, and the tab warns when the next day's GPX starts more than 300 m away.
- A done day's night can no longer be dragged, and it is drawn faded on the map and profile. The
  recap and the tab show done versus remaining hiking days and distance.
- **Rebalance remaining days** is available when at least two linked, unfinished stages can
  move between fixed stops, including before the hike starts, from the trip overview (Trip tab)
  and the Trip Plan screen alike. Its confirmation holds a **Rebalancing split** picker with the
  same choices as the creation popup (walking time, distance, elevation gain), starting from the
  trip's saved split. After confirmation, rebalance uses the chosen split within each adjustable section and saves it as the
  trip's split preference in the same write. Completed days and booked
  nights stay fixed, including a day off booked at the previous day's stop. Other moved
  nights with a planned stay are flagged for review. A section with no increase in the chosen
  metric is split by distance. Rebalance normally snaps stops to 50 m. An elevation split can
  keep its exact stop if snapping would empty a stage. A hiking day without a GPX beside the
  linked stages joins in, for example a day switched to a day off and back: it first joins the stages after it,
  then those before it (`rebalanceRuns`). When only fixed stops surround it, the confirmation names the day as
  left out. Until then such a day can sit between linked stages without breaking their link; giving it a GPX of
  its own ends the link.
- Planned burn per hiker runs the shared recording calorie model (`estimateRecordingCalories`)
  over the day's GPX section, as the route's own Hike | Bike in the Library, timed by the same pacing estimate as
  the day's walking time and using the phone profile's body and pack weight, plus luggage and bike for a ride.
  The day need adds a 24-hour resting baseline at the model's 1 MET resting rate, or the resting energy per day the hiker set in the
  phone profile (General settings, under body and pack weight). The day sheet shows that total per
  hiker in the Food header; tapping it shows "hiking + resting". The trip total adds each routed
  hiking day's need and a resting day's need per day off. Both are estimates for food planning.
- The day sheet opens at full height, so swiping between days of different lengths never resizes it.
- The day sheet's title is the day and its date (the tab and overview name the route; a name the
  hiker gave the day stays under it, its GPX's title does not), with a
  small **Hiking day ▾ / Day off ▾** chip under it whose menu switches the type. The schedule is the
  Activity's time span: start (tappable), walking time with breaks, and arrival, with a breaks chip
  beside it ("+ Breaks", or "Breaks" and their length, in words without an icon) and distance and up/down on one small line under it.
- Under it, the day's forecast is one line of fixed height (`TripDayWeatherLine`), so loading,
  refreshing or editing never moves the sheet: the worst condition, the temperature range, then rain
  and gusts, or one warning in their place (wet weather and when it starts, gusts of 50 km/h or more,
  or a feels-like at or below 0 °C, as in the Activity), then when it was fetched (red if older
  saved) and refresh. A refresh keeps the values with a spinner; while the day reloads after an edit
  of its date, start or section, the last values stay, greyed. Without a forecast it says "tap to
  load", "Forecast from <date>" beyond the forecast's reach, or asks for a date. Tapping the line
  (not its refresh button) opens or closes the hourly row under it, shown by a small chevron; the
  Activity opens from the sheet's bottom row. Opening a day still loads its forecast when none is held: a forecast
  saved nearby shows at once, even an old one, and only one over 30 minutes old is asked for again, and
  only while the phone has a validated internet connection (`tripDayForecast`); refresh always asks
  (`TripDayWeatherSummary.kt` folds the samples). Under the line, one row that scrolls sideways shows each
  hour from the planned start hour to one hour past the planned arrival as the weather screen's hourly row shows it (time, sky,
  temperature, wind, a notable rain chance and the rain amount, with the same `WeatherHourTile`), each from the
  point the hiker is planned to be nearest to then (`TripDayWeatherHours`). A day two or more days ahead shows only
  every third hour, and from five days every sixth (`coarserFurtherAhead`), as the Activity graph does; the line's
  numbers still use every hour. A sample's planned-time forecast reads rain, gusts and the weather code from the
  hour it falls in (`hourlyOutlookNear`, see todays-hike-weather.md); a day without planned times
  has no row, and while a day reloads its last hours stay. The row is closed by default, so forecasts
  loading while days are swiped never move the sheet; once the hiker opens it, it stays open for every
  day and across restarts until closed again (`TripDayWeatherHoursPreference`, kept in General settings'
  file so a reset closes it). While open, a day whose hours are still loading keeps the row's last
  height empty, so nothing under it moves. Each sample's planned time spreads the day's breaks over the
  day in proportion to its walking time, so the finish sample lands at the arrival the schedule shows
  (start + walking time + breaks, `tripArrivalTime`); the breaks are part of the day's weather key, so
  changing them reloads its samples. A hiking day is sampled where the hiker is expected about every
  1.5 hours of the day (walking and breaks), two to six points always including the exact start and
  finish (`tripDayWeatherTargets`). Each point sits where the same climb-aware pacing that gives the day's
  walking time puts the hiker after that share of the walking (`windowFromDistance`), not at a share of
  the distance, and keeps its elevation for the forecast. Each hour of the row, and the line's summary,
  use the point the hiker is expected nearest to at that hour. The same samples feed the Live Hike
  weather (nearest by distance), the trip plan's sample list and the `samples=N/N` diagnostics.
- Meals are three tiles: a tap moves a meal to the next choice (Pack, Provided, Not) and a
  long-press sets it back to "to plan"; the (i) next to the energy explains this. A meal or night edit (type, booking,
  place name) shows on the tap, before its save ends (`TripPendingDayEdits`): each tap computes its next
  choice from the day it is applied to, edits still saving are applied again to every plan published
  meanwhile, and one whose save fails is rolled back with the usual error. Because such an edit changes
  nothing a day's GPX section, timing, energy or forecast reads, the plan update after it reuses the
  route list and every built day (`TripPublishedPlan`); only another kind of edit, or a refresh, reads
  the route library and rebuilds the days. The Library folder sync still follows every saved plan. The night, once
  chosen, is one row with its type, place and booking; its pencil reopens the five one-tap tiles
  (bivouac, refuge, campsite, other, none) with the place's name typed in place (saved shortly after
  typing stops) and, for bookable places, the booking. The bottom shows the note's first line, then
  Notes and Open in Activity, then Send day to Watch.
- Planned meals (Pack, Provided) and the chosen night tile use `primaryContainer`, the trip header's green,
  with its on-container content colour; unplanned meals and the other night tiles stay neutral
  (`surfaceContainerHigh`). Both follow the dark theme.
