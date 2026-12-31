# Activity: planned weather along the route

## Activity playback (flyover)

The Activity panel plays any GPX from a Play icon at the left end of the start strip (`▶ [‹ Start 22:24 ›] ✨`: the quarter-hour arrows sit inside the track at its two ends, Play and Find best start 4 dp
away at the row's ends, and the track takes the rest of the width; every control has a 48 dp touch target), in the
style of Find best start (✨) at its right end. It shows whenever the activity is open, also during guidance and on a
trip day; with no departure set there is no start strip, and Play sits alone on that row. It becomes Pause while
playback plays. `rememberActivityPlayback` owns it and gives the panel one `PhoneHikePlayback`: that button, the
time under the profile, one row of controls under the start strip (`[15 s | 30 s] [3D] … [×]`) and the profile graph's
link. The panel adds no explanation text; it shows a note only when the user can act on it: 3D loading or missing, a
map that misses the track, or recorded times lost from an old tab.
`activityPlaybackTimeline` picks the times, and is built on the first Play:

- **Recorded**, when at least half of the track's points have usable times. These are the longest run of strictly
  increasing times, so a repeated, backwards or far-off time skips that point instead of disabling the recording.
  Positions are interpolated only between consecutive usable points in one GPX segment no more than five minutes
  apart, taking the short path across the antimeridian. The marker is hidden between segments, across untimed or
  invalid points, across recorded segment-start reasons (including joined pauses), and across longer intervals. A
  pause is not always identified in a GPX, so positions between samples are estimates. A recording runs in its
  recorded direction, also when the plan is reversed.
- **Estimated** otherwise: the planned timeline, with the activity profile, pace, terrain and planned stops. The
  panel labels it "Estimated". It shows a clock time only when a departure is set, and elapsed time otherwise.
  `PhoneHikeTimeline.atSeconds()` searches in 40 steps per call, so `PlannedPlaybackTimeline` samples `secondsAt`
  at 2,000 distances when playback opens and looks frames up in that table. At a stop the marker waits.

The flyover lasts 15 seconds (the default) or 30 seconds, whatever the activity's own duration; a length no longer
offered, such as an earlier 1 or 2 minutes, is 15 seconds. Play,
pause, seek and length do not affect recording, guidance or the planned timeline. Playback holds while the app is in
the background or 3D is loading, and closes with its button or the Activity panel; rotation keeps its position. The
screen stays on while it plays. Its date and time use the phone clock setting and the route's time zone.

`ActivityPlaybackController`, owned by `PhoneHikeViewModel`, holds what is playing. Its clock state changes only on
play, pause, seek or a new length; each map works out its own position every display frame in `drive`, so the map
screen is not recomposed. The times under the profile and the profile graph update ten times a second.

The profile graph is the slider. While playback is open its purple cursor is the marker, as a planned time
(`PhoneHikeGraphPlayback`): an estimate's own times, or for a recording the planned time at the distance it reached,
also across a gap. Tapping or dragging the graph seeks there, playing or paused, so the cursor and the marker share one
clock and a frame never moves a cursor being dragged. Seeking into a recording gap shows the gap note, as before. Only
the graph reads the clock, so the rest of the panel is not recomposed. The cursor card above the graph still describes
the inspected place. With playback closed, the graph inspects planned times as before. The 2D drivers are
`DriveOnlinePlayback` (MapLibre, so also MBTiles maps) and `DriveOfflinePlayback` (Mapsforge); the 3D one is described in
[experimental-phone-worldwind-3d.md](experimental-phone-worldwind-3d.md).

The camera keeps the marker in the middle of the visible map above the panel. Dragging the map, the location button
or a search result pauses the flyover as well as following (`stopFollowing`), so the marker never runs off a map the
user is looking around; zooming keeps following. There is no follow button: Play resumes and brings the camera back to
the marker, and so does a tap or drag on the profile graph, which leaves playback paused. While playback moves the
camera, its place is not reported to the map screen, so the scale, the live pointer and the POIs of a new area
update when it pauses. Two compared maps are the exception, because the second one follows the reported camera.
The first Play detaches live-location following and auto-recenter waits until playback closes.
On an online map the marker is a MapLibre symbol moved on every frame. MapLibre keeps a symbol's fade only while
it moves less than about 12 pixels between updates; farther, it treats it as a new symbol that waits for the next
placement, up to 300 ms, and fades in. So a flyover fast enough on screen, as on a long route, made the marker blink
while a short route did not. While playback is open, placement fades are turned off for that style
(`PhoneMapLibrePlayback.kt`), so labels appear at once instead of fading, and they are restored when it closes.
The marker's source is also updated synchronously (`playbackMarkerSourceOptions`). MapLibre otherwise converts new
data and rebuilds the marker's tile on background threads, so the marker reached the screen a varying number of frames
after the camera and trembled around the middle of the map.
On a Mapsforge map the marker is drawn over the last rendered picture, which is only as large as the view and stays
until the next one is ready. A flyover that outran the rendering carried the marker past that picture's edge, where it
was skipped until the next one. The playback marker is now drawn there too (`phoneOfflineScreenMarkerIsDrawn`); the map
under it can still be blank until its tiles are ready. How smooth both are on the Galaxy S8 still needs checking.

The first Play of a route opens 3D at the marker. The 3D chip, shown where the base map has 3D (`phoneMapSupports3d`: Mapsforge maps, raster MBTiles
maps and online raster tiles), switches between 3D and 2D during playback; later Plays keep the view chosen.
On vector MBTiles maps and online vector styles, or when 3D fails to start, the flyover plays in 2D and the panel says so, as it does on an offline map that misses the track. Closing restores the earlier 2D or 3D view, camera, tilt and map mode (`PhoneMapPlaybackView`),
unless the location button was pressed meanwhile: the map then stays on the location.

The companion GPX parser retains point times and playback-only discontinuities without changing track
geometry. The Activity route ID deliberately retains its earlier point representation, so saved plans and tabs keep
their identities. Tabs saved before point times were retained can be reopened from the Library to
load their source GPX again. Invalid, missing, duplicate or out-of-order times are never filled in: the
flyover either skips those points or plays the whole route on the labelled estimate.

The Activity screen (once called Today's Hike) uses the route's saved guidance ETA configuration and TrailCore's cumulative
walking-time projection. A checkpoint's arrival is before its own stop; a stop before the finish
occupies time at the same route position. The profile is a planned timeline, including while live
guidance is active. Existing live checkpoint estimates remain separate.

The line and the altitudes on the graph are the route file's own heights, not smoothed; only climb and descent go
through the user's elevation filter. `ElevationLineScale` keeps half a line of room under the lowest height, and
`elevationLineStroke` rounds the corners, so the line rests on the bottom edge at any zoom and never crosses it. The
cursor, stops, live position and freezing line use the same scale, and so does the trip overview profile. A route
calculated by BRouter can show a short dip at a bridge, because its elevation data gives the river or the bank.

The graph's horizontal axis is distance along the route (`PhoneHikeGraphAxis`), so the terrain has the same shape
for a hike and a ride; what happens in time (forecast hours, rain bars, sky tints, night, sunset, the freezing line,
the cursor's planned time) is placed at the distance the plan reaches at that time, and a stop takes no width. The
whole hike fits the graph width at first; tap or slide on the graph only inspects. A tap puts the cursor
under the finger, and a slide keeps it under the finger (1:1 at the current zoom) while the map keeps it
centred; on a stop's distance the cursor reads the arrival there (the screen reader's progress still steps through a
stop in time). Holding
the finger in the outer 12% of the plot keeps the cursor going that way (`ProfileEdgeAutoScroll`), so it
reaches either end without lifting. A walk longer than the narrowest view zooms with a pinch, or with the graph's zoom
actions in a screen reader (the same rule for both), down to 10 minutes of the walk at its average speed (`PhoneHikeGraphZoom`, the trip profile's
`TripProfileWindow` on the distance axis); the view follows the cursor, and only the marks inside it are drawn. A second finger landing during a slide ends the slide, so a pinch never also moves the
cursor. The default view is the whole walk filling the width; away from it (zoomed in, or out past the walk) a small
fit pill at the graph's bottom left (above the lowest altitude label) animates back to it without moving the cursor, and the trip
overview profile has the same pill. Once
a forecast is loaded, a single
route or a trip day also zooms out past the walk over the forecast already loaded around it, up to the last
loaded hour (`PhoneHikeForecastAround`): the start point's forecast before the start and the finish point's after
the finish, with sky tints, rain bars, freezing level and night, but no profile. The nearest *loaded* forecast stands in for a start or
finish point whose forecast failed, and every axis change is logged (`event=graph_axis`, with where its ends come
from and `build_ms`, how long building it took) so a graph that cannot zoom out can be told apart in the
diagnostics. It is built off the main thread: a December 2026 capture showed a 2.2 s freeze as it was built on a
Galaxy S8 Active, so the graph now shows the walk first and widens a moment later. Opening an activity logs how long it took to
reach its first drawn frame with its point count (`event=open_frame`), and any building step on the main thread
slower than a frame is named with its duration (`event=slow_step step=…`, `PhoneHikeOpenTiming.kt`), so a freeze
on opening a long trip points at its step. While the start is dragged, the
hours around the walk catch up a moment after the walk's own. Before 0 km and after the finish
there is no distance to show, so the axis goes on in time there at the walk's average speed: an hour before the
start is as wide as an average hour of the walk. Nothing more is fetched, and the
walk does not move: only the start slider moves it, and the cursor stays on the walk. The top row shows each
forecast icon at the distance reached at its hour, with the hour above it ("23:00") and a faint dotted line down into
the plot; when two icons would overlap (a fast descent on a bike) the later icon is left out but its line stays.
Past the walk the icon row
keeps to about seven round hours (every 1, 2, 3, 4, 6 or 12 hours, then one a day at noon, labelled with the day
instead of the hour: `phoneHikeThinnedMarks`). The bottom axis shows round distances of the view, with 0 and the total
(with its unit) when they show (`phoneHikeDistanceSteps`, about five intervals: 0 / 2.5 / 5 / 7.5 / 10.4 km); past the
walk it shows none. Start and arrival are in the header, and the cursor line reads time · distance · altitude. The freezing level (the height where the air is at 0 °C) is a dashed blue line, shown only with
Settings → General → Weather → **Freezing level on graphs** (off by default, `WeatherSourcePreferences`). Its label
goes under the line when the line is near the top, so the highest-point label and the edge never hide it; where the
level is above the route's heights a "0 °C ↑" marker sits at the top edge, and where it is below a "0 °C ↓" marker at
the bottom edge, so the gaps do not read as missing data. A faint band 400 m deep under the line
(`PHONE_HIKE_SNOW_BAND_METERS`) shows where snow is possible: the snow line is commonly 200–400 m below the 0 °C
level (MeteoSwiss), lower in dry air. On the walk the top row's icons are hourly for a start under two days away,
every third hour up to five days, then every sixth (`weatherDetailStepHours`), and a line above the warnings says so
("4 days ahead: 3-hour steps, less reliable"; from day five "a trend only"). Hours
after sunset are shaded deep navy from the distance reached at sunset, and a sunset during the activity gets an
orange full-height line with its time in orange on the bottom axis when it does not cover a distance. A route opened from the Library (recordings included) starts now when it has no
start or one on a day already over; a start later today or on a future day is kept, and a trip day keeps
its planned date and start (`phoneHikePlanStartingNow`). The start moves from one
control, the handle under the graph (slide, or the arrows for 15-minute steps; saved on release). One slide moves it
by up to half the strip, ±4 hours; holding the finger at either end keeps it moving that way like a jog dial
(`PhoneHikeStartJog`): 15 minutes every half second at first, then 30, then an hour, with a light haptic tick at each
hour and the start and arrival label following. Sliding back off the end stops it and the slide goes on 1:1; the
whole shift stays within a day either way. The pace
follows the route's own Hike | Bike in the Library, or the switch in the header once it was used: a per-plan
choice, kept with the plan. "Arrive by" works the start back from the planned
duration and saves it as the start. Tapping the departure or arrival time opens one untitled time dialog
(`PhoneHikeScheduleDialog`): a Start at / Arrive by segmented control, Now, Today, Tomorrow and a calendar
button in one row, the hour and minute fields, a line with the picked day and the computed other time, and a
Time zone link beside Cancel and Save that opens the optional zone field. With no start saved yet, it opens
as if Now were tapped: a start now, in Start at mode. A start on an earlier day, or a hike ending after the last loaded
forecast hour, is reported with the reason (`PhoneHikeScheduleIssue.kt`) instead of a generic message.
Inspection stores the canonical route position for the
map marker and an in-memory planned time, so a pause can be inspected without moving the marker.
Changing departure shifts the timeline against the already-loaded forecasts without a request.
Date and zone handling reuse the saved schedule and forecast time zone fallback.

Weather is explicitly requested at the start, the finish, the highest and the lowest point (each left out when it is
within 250 m of the start or finish), then the midpoint and checkpoints spread evenly in the room left, up to
eight locations (`phoneHikeWeatherPositions`), with at most two requests at once (`PhoneHikeWeatherSample.kt`).
The high point is where cold, wind and snow matter most, so it is never thinned away. A location that fails is
left out and the forecast is marked partial. Each location uses the existing 30-minute
cache and stale fallback. When a tab's route shows and it has no forecasts yet, the forecasts already saved
near those locations fill it without any request (`savedPhoneHikeWeatherSamples`), so a trip day whose weather
was downloaded in its plan shows it as soon as it opens; older than 30 minutes, they show as stale. "Near" is
`WeatherForecastRepository.savedNear`: within 250 m and, when both heights are known, 30 m of height
(`SAVED_NEAR_MAX_METERS`, `SAVED_NEAR_MAX_ELEVATION_METERS`), because a trip day samples the nearest GPX point
and the Activity a point between two. One preview reads the saved history once for all its locations
(`savedNearReader`), not once per location. A trip day opened in its plan likewise uses a fresh forecast saved nearby,
from the Activity say, before asking the network; its refresh button always asks. The visualization uses the nearest expected route sample, never a blend of two:
showers are patchy and a model cell is 1–13 km wide, so averaging places or hours would smear a shower into
drizzle. Each value comes from the hour it describes (`weatherOutlookAt`, shared with trip days): temperature,
wind, cloud, visibility, freezing level and the 700 hPa values are the model's at their stamp, so the nearest stamp
within 90 minutes is used; rain, snowfall, rain chance, gusts and the weather code describe the hour *before*
their stamp, so a moment at 13:20 reads them from the 14:00 hour (13:00–14:00). Only the temperature and feels-like
are then moved to the trail's height at that moment from the forecast's own height, at Open-Meteo's 0.65 °C per
100 m (`atTrailHeight`), so a summit between two forecast places reads colder than either; rain, wind and the
freezing level are not height-corrected, and valley inversions are not modelled. A missing sample,
missing condition, or uncovered forecast time produces an uncolored region. Colored regions and
condition-change markers are approximate and do not imply a precise boundary. The textual weather
and freshness state remain available. The warnings card flags, as effects on the walker rather than verdicts:
a storm window, whole hours from the first to the last moment with a medium or high storm risk (a storm code, or
CAPE of at least 300 J/kg; "likely" from a storm code or 1000 J/kg), because storm timing is only known to within
hours; the first wet stretch, "possible" below a 40 % rain chance and "likely" otherwise; wind of at least 50 km/h
on exposed ridges, read from the 700 hPa level (about 3000 m) where the trail comes within 1000 m of it, since the
10 m wind under-reads ridges; gusts of at least 50 km/h ("unsteady on exposed ground"); feels-like
temperatures at or below 0 °C ("in the wind"); a finish after sunset; and a finish with under 60 minutes of daylight
left (`PhoneHikeWeatherAlerts.kt`). A warning's time and place only say what the start or the finish does not, by one
rule for every type (`phoneHikeAlertWhere`, `PhoneHikeWeatherAlertWhere.kt`): a stretch or storm window over the whole
walk reads "the whole way", one from the start "until 16:40 · start → 1.8 km" (storms "until 17:00"), one to the
finish "from 17:10 · 4.2 km → finish" (storms "from 17:00"), and one in the middle keeps both ends; a single moment at
the start or the finish reads "at the start (16:00)" or "at the finish (18:07)", elsewhere its time and distance.
Within 100 m of the start or the finish counts as there (`PHONE_HIKE_ALERT_EDGE_METERS`); storm windows, already whole
hours, count when they cover the departure or the finish. Only the wording changed, not what is detected. The cursor card's daylight left is counted to sunset from the finish, or from
sunrise when the hike finishes before it, and is hidden after sunset (`phoneHikeDaylightMinutes`). "Find best start" scores a start every 30 minutes inside the
hiker's start window for up to three days from the already loaded forecasts and lists the best of each day
(`PhoneHikeBestStart.kt`); it makes no request. The dialog searches once when it opens and again only when the
timeline, the forecast, the time zone, the planned start's time of day or the preferences change
(`PhoneHikeBestStartInputs` compares by value), never because the screen redraws or the clock ticks; the last list
stays shown while a new search runs.

**Best start preferences** (`PhoneHikeBestStartSettings.kt`, saved in `phone_hike_best_start`) live on a Best start
page of the Guidance settings (`MapToolFeatureSettingsSection.HIKE_BEST_START`, whose row sums them up, such as
"From sunrise · Balanced · 3 days"). The same page opens from General settings → Guidance settings (the guidance
page, `GENERAL_TURN_BY_TURN`), whose Back returns there, and the dialog's Preferences button edits them in place and reruns the search:

- **Earliest start**: sunrise (default; 05:00 when the forecast has no sunrise) or a fixed hour, 03:00 to 10:00.
  **Latest start**: 09:00 to 18:00, 15:00 by default.
- **Daylight**: *Hike in daylight only* (default) never starts before sunrise, even with a fixed earliest hour;
  *Allow a dark start* keeps earlier starts; both still weigh a finish after sunset (25) or within an hour of it
  (5). *Ignore daylight* drops those two.
- **What matters most** sets the weights (`PhoneHikeStartPriority`). *Balanced* is the original ranking: 10 per mm
  of rain, 0.2 per km/h of gusts above 20, each wet warning 1 per 10 minutes (×4 for a storm), gusts warning 6,
  cold warning 3, ridge-wind warning as the gusts warning, storm window 5 (possible) or 15 (likely). *Stay dry* counts rain 25 per mm and wet warnings twice; *Avoid wind* counts gusts 0.5 per km/h
  above 10 and the gusts warning 15; *Avoid cold* adds 1.5 per degree the coldest feels-like is below 5 °C and
  doubles the cold warning; *Avoid heat* adds 1.5 per degree the warmest feels-like is above 24 °C.
- **Days to check**: 1 to 3.

Equal scores keep the start closest to the plan's departure time of day, else the earliest. Each suggestion shows
rain, gusts, the feels-like temperature that matters (the warmest for Avoid heat, else the coldest), the number of
warnings and "ends after sunset". The Stops list shows start, checkpoints, breaks and finish
with the forecast on arrival, and "Share plan" sends that as text through the system share sheet. Each row
puts arrival, distance and the gain and loss from the row above in fixed columns under the stop name
(`PhoneHikeStopsProgress.kt`, from the timeline's cumulative ascent and descent).

With a position on the route, or while live guidance follows it, a next-stop card sits above the list: the
next stop (the finish included) in large type with distance, walking time, gain and loss and arrival. A "You"
row sits before that stop with the distance so far, and passed stops are muted. The card always has three
lines, so the layout does not move as the fix comes and goes. A fix is fresh by the map location marker's rule
for the map's expected GPS interval (`isPhoneHikeFixFresh`, `phoneMapMarkerFreshnessMaxAgeMillis`: three
intervals, 10 to 30 s), so the card does not blink between two normal fixes. Older, the card and the row turn
grey and keep the last fix's values, marked "~", with the fix's age and time, with or without phone guidance;
they leave only when the position leaves the route. With no position at all, the card says it is waiting for one. This replaces the "Next: …"
line and the long "estimate needs a fresh position" note.

## Tabs

Open activities are tabs in the panel's first row. Every route opens as a plain tab (Library tap, Open in activity
screen, "+", a trip day's Open in Activity); "+" opens a Library GPX in a new tab, imports a GPX or opens
[Find trails](route-discovery.md), a tab of its own placed after the Trip tab. There is no manual
"Today's activity" any more: one tab at most is the **Active activity**, set automatically
(`PhoneHikeActiveActivity.kt`) when phone guidance starts on it (from the Activity, the Library or the map: the
guidance session is matched to its tab) or when it is sent to the watch from the Activity or a trip day sheet. The
Active tab is shown first, with a small green navigation arrow (Material `Navigation`, primary colour, read out as
"Active activity"); the other tabs keep their order, and nothing is marked when no activity is Active. The phone
guidance panel and the live camera follow the Active tab only. Making another activity Active while phone guidance
follows a different route asks "Stop phone guidance?" first (`PhoneHikeActivationDialog`, shown by the app shell so
the Trip screen asks too); Start on that tab asks the same and starts once the old session has ended. Sending to the
watch never waits: only the Active switch does. The three-dot menu after it, placed like the Library's list menu,
always shows. It holds, on the Trip tab, Show GPX and checkpoints, which hides or shows the trip's own
map layer (its stage lines, start and night markers), since the Library's Hide all does not reach it
(`TripMapState.shownOnMap`). The Layers GPX switch also hides that layer, lines and markers alike; and Close all tabs, disabled while no route tab is open.
On the Find trails tab it first offers Search a place and Pick on map (see [Find trails](route-discovery.md)).
Every tab can close, the Active one included (confirmed only while phone guidance follows it), which leaves no
Active activity. Closing never deletes a plan. Opening or selecting a tab shows its route: the Layers GPX switch
comes on and so does the route's Library track (the Library switch, `PhoneMapGpxViewModel`). Closing the tab turns
that track off again when showing it is what turned it on, once no other open tab showed it; a track that was already
shown stays shown, and a recording's track is left as it is (`PhoneMapHikeTrackReveal`). This is kept for the
session only, not across a restart. At most six tabs stay open; the oldest one that is neither selected nor
Active closes first. The old single "Route preview" slot is folded into the tab list when a saved workspace loads
(`PhoneHikeTabs.kt`). A workspace saved with an older version's Today's activity (`todayId`, `todayPlan`) is migrated
on load (`migratedToday`): that route becomes the first tab, selected if it was, with its plan kept among the others;
it becomes the Active activity only if the saved phone-guidance draft shows guidance was following it
(`phoneHikeGuidedRouteId`), otherwise it is a normal tab.

A tab is named by its GPX, except a trip day's: "Day 1 · 8 Dec", or "Day 1" and the name the hiker gave the day
(`PhoneHikeTripDayTab.kt`). The day is saved with the workspace (`tabDays`) when the day opens, and follows the trip
while its tab is open; opening the same GPX from the Library names the tab by its GPX again.

Every GPX tab gets the same header and chip, whatever the GPX's source: a Library route, a GPX from the folder picked
in storage, or one received from the watch. The tab key tells them apart (`phoneHikeGpxFile` reads `gpx/folder:` and
`received/` keys), so the Activity does not need the Library list.

The Activity is laid out so the half-open panel reaches the profile, with the same two rows above the graph for a
trip day and any other activity. The first is the plan: departure, walking time and arrival ("22:41 | 3 h 14 min |
01:54⁺¹") taking the width left, then the phone-navigation icon, then the Hike / Bike switch with a small chevron.
Departure never shows a day, and arrival never shows a weekday: an arrival after midnight gets a small grey
superscript "+1" (or "+2"), read out as "next day" (`phoneHikeArrivalDayOffset`). A trip day only adds a back arrow to
its trip in front. The buttons keep their size on a narrow phone: the walking time folds onto two lines instead. The
second row is the cursor card (`PhoneHikeProfile.kt`): the weather icon, the position (time · distance · altitude,
then the daylight left at the finish with a sun icon when the hike ends before sunset and the line has room for it;
on a narrow line that part is left out rather than wrapped) and its forecast, with the weather refresh ⟳ and the forecast's age ("22:42" or "Sat 22:42", never cropped:
`PhoneHikeWeatherRefresh`) at the card's right, then **+**, a round 40 dp button that never changes size, so the
weather keeps its room (it reads "Add"). The card keeps one height, so the graph does not
move while the cursor slides. Poor visibility (under 5 km) shows its distance after a fog icon, like the rain drop
and the gusts' wind icon, and reads "Visibility 1.1 km". The forecast stays on one
line: when the full one does not fit, feels-like and the rain amount drop out, and anything still too long is cut
at the end. Weather is for a planned day and time, so with no departure set the refresh opens the departure picker
instead of loading.
**Add** adds a checkpoint or break at the cursor, or a
checkpoint on the map, right above the profile used to place it (`PhoneHikeStopAdd.kt`). The route's
distance, climb and descent are in the Stops list's Finish row (there is no line of route numbers under the graph);
Find best start sits at the end of the start slider's row (an icon, once a forecast is loaded); the warnings sit under it. The header ends with the Hike / Bike switch (`PhoneHikeActivitySwitch.kt`): its icon shows
the pacing the times use, a tap switches to the other, and it reads out the activity with its pace.

**Send to Watch** is a button at the bottom of every GPX activity tab, beside Plan as a trip, while the watch is
enabled; it shows a spinner while a trip day is cut for the watch (`PhoneHikeBottomActions.kt`). It sends
what the tab shows: the whole GPX, the planned trip day cut from it, or the folder or received file itself
(`PhoneHikeWatchSend.kt`). A day is recognised by its route, start and length. The old briefing card that held this button is gone: live progress is in the
guidance card, and watch progress is on its own screen.

**Start phone guidance** is a navigation icon in the header row, before the Hike / Bike switch. It hides while this route is guided, and while
another route is guided or being prepared, whose guidance card then shows its own Pause and Stop
(`PhoneHikePlanHeader.kt`, `phoneHikeStartState`).

With no activity open, the header says so and the panel offers four tiles of the same size, two by two, in this order: **Open route from Library**
(the GPX picker), **Create a new route** (the route builder, as New > Route > Create a new route), **Trip Plan** (its trip list) and
**Find trails** (its Activity tab) (`PhoneHikeEmptyState.kt`, `PhoneHikeEmptyActions`). A tile is 72 dp high, enough for
its icon and two lines of text, so that both rows fit the panel's opening height on a short screen (168 dp on a Galaxy S8).

**Plan as a trip** is a small chip at the bottom of a tab showing a whole GPX, after Send to Watch. A folder or received GPX is
saved to the Library first, without becoming its selected route, because a trip's days point at Library routes; a received copy
keeps its export id, so the Library lists it once. On a trip day the bottom shows **All days** and **Done** instead;
All days opens that trip's Trip tab with all its days. The Plan as a trip
dialog asks for the name (the route title), the hiking days (about seven planned hours each to start, 1 to 30),
the start date (the activity's date), and how to split the GPX (estimated walking time by default, distance,
or elevation gain). Create adds a one-hiker trip with those dated days and the activity's start time to
Trip Plan, then splits the GPX using the saved preference, just as when loading one GPX for a whole trip
(`TripPlanViewModel.createTripFromRoute`), then opens its Trip tab. A failure is shown under the chip.

Sunrise and sunset are kept apart from the weather (`PhoneHikeSunTimes`), so they need a departure but no forecast.
They are those of the finish day at the route end, also for a finish after midnight. The forecast's times are used
where it has them. Missing ones are calculated on the phone (`phoneHikeSolarTimes`) with NOAA's fractional-year
equations for a flat horizon, around the solar noon of that day; in a far northern summer that sunset can fall after
midnight. A polar day or night has no times. Nothing is calculated either when the plan's time zone is more than 3.5
hours from the sun's time at the route: without a forecast the zone falls back to the phone's, which is wrong for a
route planned far away.

A calculated sunset is marked everywhere it shows: a line under the start slider that also says terrain can bring
darkness earlier, the after-sunset and low-daylight warnings, the daylight left in the cursor card, the profile's
sunset line (dashed) and time, and the shared plan. It is not a terrain, cloud or safety prediction. Without a
forecast no other warning or forecast note shows, and the profile's night shading still needs a forecast. Best start
and `phoneHikeWeatherSummary` use only the forecast's own sun times, so its suggestions do not change. See
[NOAA solar equations](https://www.gml.noaa.gov/grad/solcalc/solareqns.PDF) and
[calculation limitations](https://gml.noaa.gov/grad/solcalc/calcdetails.html).

The weather icon shows when the loaded forecasts were fetched (the oldest of them) under the cloud: the clock time
today, only the weekday within the last week, else the day and month, so it always fits under the icon
(`phoneHikeWeatherUpdatedLabel`); in the error colour when an older saved forecast is shown; the
footer keeps the full date and time with the Open-Meteo credit.

The map colours the route by the weather met on it, and draws rain areas around it, while the Layers panel's Forecast
layer is on: see `weather-map-overlay.md`.
