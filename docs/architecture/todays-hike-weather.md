# Today's Hike: planned weather along the route

Today's Hike uses the route's saved guidance ETA configuration and TrailCore's cumulative
walking-time projection. A checkpoint's arrival is before its own stop; a stop before the finish
occupies time at the same route position. The profile is a planned timeline, including while live
guidance is active. Existing live checkpoint estimates remain separate.

The whole hike fits the graph width; tap or slide on the graph only inspects. The time axis always shows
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
eight locations with at most two requests at once. Each location uses the existing 30-minute
cache and stale fallback. The visualization uses the nearest expected route sample and nearest
hourly forecast, as an approximation, not spatial or temporal interpolation. A missing sample,
missing condition, or uncovered forecast time produces an uncolored region. Colored regions and
condition-change markers are approximate and do not imply a precise boundary. The textual weather
and freshness state remain available. The warnings card flags the first wet stretch, gusts of at least 50 km/h, feels-like
temperatures at or below 0 °C, a finish after sunset, and a finish with under 60 minutes of daylight
left (`PhoneHikeWeatherAlerts.kt`). "Find best start" scores a start every 30 minutes between 05:00 and
15:00 for three days from the already loaded forecasts and lists the best of each day
(`PhoneHikeBestStart.kt`); it makes no request. The Stops list shows start, checkpoints, breaks and finish
with the forecast on arrival, and "Share plan" sends that as text through the system share sheet.

## Tabs

Open activities are tabs in the panel's first row; Today's activity is starred and first. A Library tap makes
the route Today's activity and the previous one stays open as a tab; "+" chooses Today's activity or a new tab.
Every tab can close, Today's included (confirmed only while phone guidance follows it). Closing never
deletes a plan. At most six tabs stay open. The old single "Route preview" slot is folded into the tab
list when a saved workspace loads (`PhoneHikeTabs.kt`).

**Send to Watch** sits at the bottom of every activity tab that shows a Library GPX, while the watch is enabled. It sends
what the tab shows: the whole GPX, or the planned mission day cut from it (`PhoneHikeWatchSend.kt`). A day
is recognised by its route, start and length; tabs from other sources, or from a day outside the selected
adventure, have no button. The old briefing card that held this button is gone: live progress is in the
guidance card, and watch progress is on its own screen.

Weather-colored GPX is deferred. A future implementation can derive contiguous route-distance
intervals from this same planned forecast, intersect them with the original GPX segment geometry,
and pass explicitly colored render segments through the shared phone map overlay boundary. Both
Mapsforge and MapLibre already render colored segments. The design must preserve gap styling,
direction arrows and route visibility, define precedence or an explicit user choice between
weather and existing solid/elevation coloring, avoid rebuilding geometry on cursor movement, and
cover both renderers and stale/unavailable areas. It must not color unsampled sections as known.
