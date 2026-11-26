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

## Delivery semantics

The message is a latest-state hint, not a reliable event log:

- The watch sends immediately when phase, route, or off-route status changes.
- It refreshes active state at most once every five seconds.
- Lost or reordered messages are safe: the phone keeps the newest timestamp and a later snapshot
  replaces earlier data.
- The phone never persists this stream as hike history.

The watch pushes these updates only while its map screen is composed, so they stop in ambient
mode, on other watch screens, or when the app is in the background. Two things cover that gap:

- **The phone asks.** While Watch REC or the phone menu is visible, the companion sends an empty
  `/glancemap/active_hike_snapshot_request`. It asks every 10 seconds, every 30 seconds when the
  watch is idle, paused or finished, and not at all within 8 seconds of an update. Nothing is sent
  while the phone app is hidden, the screen is off, or the switch is off.
- **The watch listener answers** from process-wide state with one normal snapshot, sent once. It
  never creates the recording or GPX view model: a request that woke the process answers idle
  instead of restoring a recording. Older watch apps ignore the request path.

A requested **recording** snapshot is current. A GPS speed older than 60 seconds is left out, since
screen-off GPS may be sparse. **Turn-by-turn progress** is calculated only by the map screen, so a
request returns its last values with their original time and the phone shows them as old. If that
progress is over 60 seconds old and a recording is running, the watch answers with the recording.
The listener does not run guidance. An idle answer from one watch does not replace a session that
another watch reported in the last 60 seconds.

The menu calls this feature **Watch REC** (code and protocol names keep `LiveHike`/`ActiveHike`).
Its row only opens the screen: it shows the last reported status, with a red icon while a recording
update is at most 60 seconds old and the last update time after that. The switch that stops the
watch from sending lives on the screen. An idle watch shows the waiting screen, not an empty dashboard.

The companion's **Live Hike Dashboard** is a presentation of this state. Routed TBT sessions show
completed and remaining distance, time left, ETA, remaining climb/descent, progress, and off-route
status. REC sessions show only measured distance, active duration, speed, altitude, and the
average speed and pace derived from that distance and duration, because a recording has no planned destination or defensible ETA. The watch prioritizes
an active or paused TBT session over a simultaneous recording; standalone recording metrics need
a version-2 watch build.

## Companion Trail Intelligence

When the selected companion GPX matches the active watch route by transferred filename or route
title, the companion combines the live distance-from-start with its locally stored GPX profile.
It renders the next planned 30-minute window: distance, ascent/descent, and up to three GPX
waypoints in that window.

This forecast is route-planning information. It is hidden when the routes do not match and does
not alter watch guidance, calculate a safety decision, or make claims about terrain, weather,
water, or hazard conditions.

## Companion Weather Context

The companion can load a short weather context for the selected route through a provider-neutral
`WeatherForecastProvider` boundary. The first provider is Open-Meteo.

- A forecast request is always explicit: the companion makes no background weather requests.
- It sends a coordinate from the locally stored GPX route, not the phone's live location. For a
  matching active hike, the coordinate is the GPX point nearest the watch-reported route progress;
  otherwise it is the route start. GPX elevation is sent when available.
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

## Companion Mission Plan

The companion can store one local, multi-day mission plan. Each day references an imported GPX
route by ID and can optionally bound it by start and end route distances. This supports both a
separate GPX for every day and multiple days drawn from one long GPX, without copying the original
route files.

- Selecting **Set today** selects the corresponding route in the companion library and opens that
  day as Today's activity, so its Send to Watch button sends that day.
- Day distance, ascent, descent, and estimated duration are calculated from the shared trail
  profile over the saved distance range.
- A full-route day sends the original GPX. A bounded day is exported as a disposable GPX in the
  companion cache immediately before transfer; it is not added to the route library.
- The watch receives a normal GPX through the existing transfer flow. No watch navigation logic or
  watch-to-phone contract changes are required for this milestone.
- The adventure recap lists one compact row per day (stats, saved weather, meals, night, planned
  burn). Tapping a row opens a bottom sheet for meals, lodging, booking, start time and day actions.
  **Update weather** refreshes every day that has a date in forecast range and a weather location;
  it is user-triggered and is the recap's only bulk network action.
- Only days off can be reordered: long-press and drag one between hiking days (screen readers get
  move earlier / later actions). Hiking days keep the GPX order, and moving a day off keeps linked
  stages linked; dates follow the new slot.
- The adventure ⋮ menu edits, duplicates or deletes the adventure. **Duplicate as scenario** copies
  the adventure and its days under new IDs (linked stages get a new group, so the copy edits
  independently) and can drop meals/nights/bookings or notes. Delete removes the adventure and its
  days only. Both keep GPX files in the route library.
- **Plan on map** opens the adventure as a Mission tab in the map's Hike panel. The hike workspace
  stores only the adventure ID, its title and whether the tab is selected; while it is selected no
  single route is selected, so the single-route overlay, plan and guidance camera stay out of the
  way. Today's activity and phone guidance are not changed by opening or closing it.
- The Mission tab's content comes from the Mission Plan state: one coloured map overlay per hiking
  day (its GPX section, at most 1,500 points), a numbered marker at each day's finish, day chips and
  the whole trip's elevation profile. Picking a day moves the map camera once. **Open Day N** opens
  that day in its own hike tab, cut to its GPX section, without making it Today's activity.
  **Move nights** opens the existing stage planner.
- On the trip profile, a night shared by two linked stages of the same GPX can be dragged sideways.
  The drop snaps to 50 m, keeps both days at least 500 m long, and saves on release through the
  normal day-edit path, so the next day's start follows and a planned stay is flagged for review.
  The two days' lengths preview while dragging; climb, time and burn update after the save.
  **Undo night move** restores the previous finish. Days with their own GPX have no handle.
- A hiking day can be ticked as done (Mission tab, or the day sheet's menu). The tick is a
  `completed` flag on the day; no recording is needed and the day keeps showing its plan. When the
  hiker stopped before or after the planned stop, the dialog's arrival slider corrects the day's
  finish (50 m steps). A linked next stage starts there and absorbs the difference; later nights do
  not move. The last stage of a linked set can only be ticked. A day with its own GPX can stop
  anywhere on that file, and the tab warns when the next day's GPX starts more than 300 m away.
- A done day's night can no longer be dragged, and it is drawn faded on the map and profile. The
  recap and the tab show done versus remaining hiking days and distance.
- **Rebalance remaining days** is optional and asks first: per set of linked stages it spreads the
  days that are not done yet by equal estimated walking time. Done days and booked nights are fixed
  points; other moved nights with a planned stay are flagged for review.
- Planned burn per hiker runs the shared recording calorie model (`estimateRecordingCalories`)
  over the day's GPX section, timed by the same pacing estimate as the day's walking time and
  using the phone profile's body, pack and bike weight. The day need adds a 24-hour resting
  baseline at the model's 1 MET resting rate. Both are estimates for food planning.
