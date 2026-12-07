# Today's Hike: planned weather along the route

Today's Hike uses the route's saved guidance ETA configuration and TrailCore's cumulative
walking-time projection. A checkpoint's arrival is before its own stop; a stop before the finish
occupies time at the same route position. The profile is a planned timeline, including while live
guidance is active. Existing live checkpoint estimates remain separate.

The whole hike fits the graph width; tap or slide on the graph only inspects. A tap puts the cursor under the
finger; a slide starts there and then moves the cursor 0.4 of the finger's travel (`PHONE_HIKE_SCRUB_RATIO`),
so the map, which keeps the cursor centred, does not jump on a small slip. The time axis always shows
departure at the bottom left and arrival at the bottom right, with hours between; round distances and the
total sit just inside the top of the plot at the time the plan reaches them (`PhoneHikeGraphTick.kt`), so
stops spread them unevenly. Hours after sunset are shaded deep navy, and a sunset during the activity gets an
orange full-height line with its time in orange on the axis. A route opened from the Library (recordings included) starts now when it has no
start or one on a day already over; a start later today or on a future day is kept, and a mission day keeps
its planned date and start (`phoneHikePlanStartingNow`). The start moves from one
control, the handle under the graph (slide, or the arrows for 15-minute steps; saved on release). The pace
follows a per-plan Hike/Bike choice, kept with the plan. "Arrive by" works the start back from the planned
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

Weather is explicitly requested at the start, midpoint, finish and checkpoint positions, up to
eight locations with at most two requests at once (`PhoneHikeWeatherSample.kt`); a location that fails is
left out and the forecast is marked partial. Each location uses the existing 30-minute
cache and stale fallback. When a tab's route shows and it has no forecasts yet, the forecasts already saved
near those locations fill it without any request (`savedPhoneHikeWeatherSamples`), so a mission day whose weather
was downloaded in its plan shows it as soon as it opens; older than 30 minutes, they show as stale. "Near" is
`WeatherForecastRepository.savedNear`: within 250 m and, when both heights are known, 30 m of height
(`SAVED_NEAR_MAX_METERS`, `SAVED_NEAR_MAX_ELEVATION_METERS`), because a mission day samples the nearest GPX point
and the Activity a point between two. A mission day opened in its plan likewise uses a fresh forecast saved nearby,
from the Activity say, before asking the network; its refresh button always asks. The visualization uses the nearest expected route sample and nearest
hourly forecast, as an approximation, not spatial or temporal interpolation. A missing sample,
missing condition, or uncovered forecast time produces an uncolored region. Colored regions and
condition-change markers are approximate and do not imply a precise boundary. The textual weather
and freshness state remain available. The warnings card flags the first wet stretch, gusts of at least 50 km/h, feels-like
temperatures at or below 0 °C, a finish after sunset, and a finish with under 60 minutes of daylight
left (`PhoneHikeWeatherAlerts.kt`). The route numbers' daylight left is counted to sunset from the finish, or from
sunrise when the hike finishes before it, and is hidden after sunset (`phoneHikeDaylightMinutes`). "Find best start" scores a start every 30 minutes between 05:00 and
15:00 for three days from the already loaded forecasts and lists the best of each day
(`PhoneHikeBestStart.kt`); it makes no request. The Stops list shows start, checkpoints, breaks and finish
with the forecast on arrival, and "Share plan" sends that as text through the system share sheet. Each row
puts arrival, distance and the gain and loss from the row above in fixed columns under the stop name
(`PhoneHikeStopsProgress.kt`, from the timeline's cumulative ascent and descent).

With a position on the route, or while live guidance follows it, a next-stop card sits above the list: the
next stop (the finish included) in large type with distance, walking time, gain and loss and arrival. A "You"
row sits before that stop with the distance so far, and passed stops are muted. The card always has three
lines, so the layout does not move as the fix comes and goes. A fix is fresh by the map location marker's rule
for the map's expected GPS interval (`isPhoneHikeFixFresh`, `phoneMapMarkerFreshnessMaxAgeMillis`: three
intervals, 10 to 30 s), so the card does not blink between two normal fixes. Older, the card and the row turn
grey and keep the last fix's values, marked "~", with the fix's age and time, with or without phone navigation;
they leave only when the position leaves the route. With no position at all, the card says it is waiting for one. This replaces the "Next: …"
line and the long "estimate needs a fresh position" note.

## Tabs

Open activities are tabs in the panel's first row; Today's activity is starred and first. A Library tap makes
the route Today's activity and the previous one stays open as a tab; "+" chooses Today's activity or a new tab,
or imports a GPX. The three-dot menu after it, placed like the Library's list menu, holds Close all tabs and
shows only while route tabs are open.
Every tab can close, Today's included (confirmed only while phone guidance follows it). Closing never
deletes a plan. At most six tabs stay open. The old single "Route preview" slot is folded into the tab
list when a saved workspace loads (`PhoneHikeTabs.kt`).

Every GPX tab gets the same header and chip, whatever the GPX's source: a Library route, a GPX from the folder picked
in storage, or one received from the watch. The tab key tells them apart (`phoneHikeGpxFile` reads `gpx/folder:` and
`received/` keys), so the Activity does not need the Library list.

The Activity is laid out so the half-open panel reaches the profile: a mission day's slim **All days** line, one
header row (departure, walking time and arrival; the weather button; the phone-navigation icon; a three-dot menu),
the cursor line with **Add** at its end, then the graph. **Add** adds a checkpoint or break at the cursor, or a
checkpoint on the map, right above the profile used to place it (`PhoneHikeStopAdd.kt`). The route numbers
(distance, climb, descent, daylight left) sit under the graph, and the weather warnings share one row with Find best
start under the start slider. The three-dot menu (`PhoneHikeActivityMenu.kt`) holds Make this Today's activity, on a
previewed route, and the Hike / Bike pacing with its pace.

**Send to Watch** is a button at the bottom of every GPX activity tab, beside Plan as a mission, while the watch is
enabled; it shows a spinner while a mission day is cut for the watch (`PhoneHikeBottomActions.kt`). It sends
what the tab shows: the whole GPX, the planned mission day cut from it, or the folder or received file itself
(`PhoneHikeWatchSend.kt`). A day is recognised by its route, start and length. The old briefing card that held this button is gone: live progress is in the
guidance card, and watch progress is on its own screen.

**Start phone navigation** is a navigation icon in the header row, before the three-dot menu. It hides while this route is guided, and while
another route is guided or being prepared, whose guidance card then shows its own Pause and Stop
(`PhoneHikePlanHeader.kt`, `phoneHikeStartState`).

**Plan as a mission** is a small chip at the bottom of a tab showing a whole GPX, after Send to Watch. A folder or received GPX is
saved to the Library first, as Save does there, because a mission's days point at Library routes; a received copy
keeps its export id, so the Library lists it once. On a mission day the bottom shows **All days** and **Done** instead;
All days opens that adventure's Mission tab with all its days. The Plan as a mission
dialog asks for the name (the route title), the hiking days (about seven planned hours each to start, 1 to 30),
the start date (the activity's date), and how to split the GPX (estimated walking time by default, distance,
or elevation gain). Create adds a one-hiker adventure with those dated days and the activity's start time to
Mission Plan, then splits the GPX using the saved preference, just as when loading one GPX for a whole adventure
(`MissionPlanViewModel.createAdventureFromRoute`), then opens its Mission tab. A failure is shown under the chip.

The weather icon shows when the loaded forecasts were fetched (the oldest of them) as a clock time under the cloud,
with the weekday added when it is not today, and in the error colour when an older saved forecast is shown; the
footer keeps the full date and time with the Open-Meteo credit.

Weather-colored GPX is deferred. A future implementation can derive contiguous route-distance
intervals from this same planned forecast, intersect them with the original GPX segment geometry,
and pass explicitly colored render segments through the shared phone map overlay boundary. Both
Mapsforge and MapLibre already render colored segments. The design must preserve gap styling,
direction arrows and route visibility, define precedence or an explicit user choice between
weather and existing solid/elevation coloring, avoid rebuilding geometry on cursor movement, and
cover both renderers and stale/unavailable areas. It must not color unsampled sections as known.
