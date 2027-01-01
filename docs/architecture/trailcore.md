# Trail Core Architecture

`:trailcore` is a Kotlin/JVM module for trail calculations that must behave consistently on the
phone and watch. It deliberately has no Android, Compose, Mapsforge, or MapLibre dependency.

## Current Scope

The first extraction is `com.glancemap.trailcore.geo`:

- `GeoPoint`: a validated, platform-neutral coordinate.
- distance and initial-bearing calculations.
- cumulative route distances.
- route projection with continuity-aware matching at route crossings.

`com.glancemap.trailcore.profile` now adds:

- `TrailPoint` and `TrailRouteProfile`, which preserve GPX track-segment boundaries.
- distance, ascent, descent, and a transparent initial hiking-time estimate.
- a distance-anchored time window, used for the first 30 minutes of a Library route summary.

`com.glancemap.trailcore.recording.estimatePlannedCalories` replays an untimed section of a
`TrailRouteProfile` through the validated recording calorie model, using the profile's pacing
estimate as the timeline. Gaps between GPX points longer than 300 s are split so the model's 600 s
segment cap does not distort sparse routed GPX. `plannedDayEnergyKcal` adds a 24-hour resting
baseline for food planning. The recording model itself is unchanged.

`com.glancemap.trailcore.recording.RecordingHeartRateStatistics` is the time-weighted heart-rate
average over active, per-source windows (each sample holds until the next or at most 15 s). It moved
unchanged from the watch, which keeps typealiases in its recording package and its JSON draft codec;
the phone uses it for its Bluetooth strap
(see [recording sensor pipeline](recording-sensor-pipeline.md#phone-heart-rate-strap)).

`com.glancemap.trailcore.poi` holds what a POI is (`PoiSemantics`) and the folders both apps show for
OpenAndroMaps `.poi` files: the list itself (`PoiFolder`, `PoiSubfolder`), the sorting of a file's own
categories into it (`oamPoiFolders`), and `PoiPlaceCounts`, which counts different places over any set of
categories. The rules are in
[phone POI library](phone-poi-library.md#folders-of-openandromaps-files). Labels and icons stay in the apps.

`com.glancemap.trailcore.oam` holds the OpenAndroMaps bundle catalog (`OamDownloadCatalog`) and,
since change 12, its coverage lookup (`OamDownloadAreaCoverage.kt`): bundled, simplified OAM clip
polygons and `OamDownloadCatalog.areasForLocation`, which returns at most three areas whose polygon
contains a coordinate, smallest first, and none for an invalid coordinate. It moved unchanged from
the watch's download feature. The watch's nearby-bundle suggestion calls it as before, and the
phone's offline bundle dialog uses it to list the areas covering the map's current location above
the country and region folders. Without a location fix or permission the phone shows no
suggestion, and its manual list is unchanged.

`com.glancemap.trailcore.download` tells whether a partly downloaded file still belongs to the
server's version (`HttpURLConnection.isNewerThan`). The resumed downloads of both apps use it.

The watch guidance layer adapts its Mapsforge `LatLong` values at its boundary, once per guidance
session, and delegates geometry calculations to `:trailcore`. The companion uses the profile layer while importing its
private GPX route library. The phone library also calculates profiles for selected-folder and received
GPX files on a background dispatcher, reusing in-memory results for unchanged sources and pacing settings.
Folder and received files keep their original storage; unreadable received files retain their file-size
fallback. Results are cached by file identity (a received file's name, size and time; a folder GPX's
point count, end points and recording statistics), not by its points. Summaries already shown stay
while a pass recalculates, and new results publish together when it finishes. Map loading reads managed GPX points directly rather
than building the full planning profile and waypoint projection. Recording metadata supplies recorded
time where available, while planned files use a pacing estimate.
When a managed route is on a removable volume outside Android FileProvider’s configured roots,
the phone stages a private cache copy for its content URI; the original route stays on the SD card.

The phone map reuses parsed GPX data in memory across library reloads only after hashing the full
bounded file contents. A changed file is parsed again even when its name and metadata are unchanged.
The cache retains at most 16 entries, 100,000 points and waypoints, and 8 MiB of source data as a
retention budget; files over either budget are parsed but not retained. The source-byte budget is
not a measurement of heap use. Files are still read on every reload.

`PhoneGpxParsedStore` keeps the parsed files between starts of the app, in `parsed-gpx` in the app's cache folder,
so a file is still read and hashed but its XML is not parsed again. A stored file is found by the checksum of the GPX
contents and belongs to one installed version of the app; a damaged one is ignored and written again. The least
recently used files go above 48 MB.

MapLibre retains prepared features for unchanged overlays for the life of a style; the full source
is still submitted on each overlay update.

The phone's Routes Library shows a Trips section with a folder for each trip with an
available hiking GPX. Days link to their existing GPX source and distance range. Opening a day uses
the existing trip-stage GPX path and opens a Hike tab. The library does not copy the source GPX.

The POI Library's Checkpoints section also shows overnight stops from trips. Every hiking day
with a GPX has a night at its finish, named after its stay or "Night N", so a new trip shows its
nights before any stay is chosen. Days marked as having no stay, rest days, days without hiking GPX,
and each trip's last hiking day without a chosen stay are omitted. A night whose stop awaits
review shows as "Night N" until it is reviewed. Checkpoint coordinates come from the planned stage finish
used by the Trip map. Reviewing an edited stay, moving a stage finish, or deleting a trip
updates the library without writing POIs. Reusing a night starts a checkpoint draft in the open hike.

## Health Connect activity sharing

The phone companion has a Health Connect page in General settings, under Data & offline, and a send action in
the details of a recorded activity, also one received from the watch. It only writes: when the user sends an activity,
or when automatic sending is on (see below). GPX files are not changed. The code is in the companion's `health`
package.

`parseHealthConnectActivity` reads the fields `TraceGpxEncoder` writes, and the totals are those of
`RecordedActivityStatistics`, as the activity's details show them. Each is sent only when the recording has it:

| Data | Record | Permission |
|---|---|---|
| Workout, title, pauses | `ExerciseSessionRecord` with `PAUSE` segments | Exercise, the only required one |
| GPS route with altitude | `ExerciseRoute` in the session | Exercise route |
| Distance, elevation gain | `DistanceRecord`, `ElevationGainedRecord` | Their own |
| Active and total calories | `ActiveCaloriesBurnedRecord`, `TotalCaloriesBurnedRecord` | Their own |
| Heart rate, speed, power | `HeartRateRecord`, `SpeedRecord`, `PowerRecord` series | Their own |
| Cadence, walking | `StepsCadenceRecord` series | Steps |
| Cadence, `BIKE` profile | `CyclingPedalingCadenceRecord` series | Exercise |

`cadenceSpm` holds steps a minute, except on a bike: there the watch takes cadence only from a paired sensor, whose
value is crank turns a minute. Step count, descent, pressure and GPS diagnostics are not sent. A total of zero counts
as not recorded.

- **Time.** The session runs from the first usable point to one millisecond after the last, so that the route lies
  inside it. Points without a valid place or time are skipped, and so are repeated and backwards times, as in GPX
  playback: the longest run of increasing times is kept. A file where those are more than half is refused.
- **Pauses.** `MANUAL_PAUSE` and `AUTO_PAUSE` mark the time since the previous point as a pause. `GPS_GAP` and the
  other reasons do not. Health Connect has no mark for a break in the track, so other apps may draw a line across it.
- **Permissions.** Data the user does not allow is left out, and the app lists it after sending.
- **Sending again.** Each record has an identifier made from the recorded times and places plus its kind, so it is
  updated rather than added. Allowing more data and sending again adds the missing records. A changed track is a new
  activity.
- **Limits.** Health Connect refuses large records and requests. Series are split into records of 10,000 samples, and
  a route over 15,000 points is thinned evenly; nothing else is.

### Automatic sending

The Health Connect page (`HealthConnectSettingsPage`, opened from the Health Connect row of General settings) shows
the connection row, which connects or opens Health Connect's own permissions, and **Send new recordings
automatically** below it. The switch is off by default and can be turned on once exercise access is allowed. Right after the first connection the app asks once; any answer but yes leaves it off.
`HealthConnectAutoSend` owns the switch and the pending sends, which `HealthConnectAutoSendStore` keeps in
SharedPreferences as Library ids with their tries, never activity data.

- **What.** A phone recording when `RouteLibraryRepository.saveRecordedGpx` has stored it, and a watch recording when
  `importWatchRoute` has added it or the user imports a received copy that was kept for a manual import. The
  repository reports this through `StoredRecordingUpdates` after the save is complete; the listener, set in
  `PhoneGlanceMapApp`, only adds the id and schedules the send, and cannot fail the save. Planned routes, imported
  GPX, GPX-folder files and routes from the watch are not recordings there, so they are never sent.
- **Only new ones.** Turning the switch on starts from that moment and clears what was pending, also when it was on
  before. A phone recording is new because it was saved while the switch was on. A watch recording can arrive late,
  so its last recorded time must be after the switch was turned on; a watch file without usable times is skipped.
  Recordings with less than a minute of active time are skipped.
- **Sending.** A unique, appended WorkManager task sends with the same records as the send action, so a later send
  of the same recording, by hand or after a repeated save, updates it, also after a rename. Health Connect's
  documentation restricts only reading in the background and suggests WorkManager for writing later, so no
  background permission is asked for; a write refused in the background waits for the app to open. If a send fails:
  the app retries pending sends when it opens, at most once every 10 minutes. After 5 tries, a try cut short by the
  app ending included, the recording is dropped with one message. Missing access, an unavailable Health Connect or
  an unreadable Library do not use up tries, and the setting shows that it is paused; a send waiting for 30 days is
  dropped. A deleted recording is dropped quietly, and at most 50 sends wait.
- **Messages.** Success is silent. The setting lists what the last recording had that was not allowed. Turning the
  switch off, or Reset to defaults, clears the pending sends.
- **Diagnostics.** With diagnostics capture on, `HealthConnect` lines log started, sent with the record count and the
  number of data types not allowed, skipped with the reason, failed with the error type, retried and gave up, for
  manual (`trigger=manual`) and automatic sends. They hold no values, places, times, file names or titles. Capture
  only runs in a process the app's screen started, so a send while the app is closed may not be logged.

`docs/GOOGLE_PLAY_RELEASE_PRIVACY_CHECKLIST.md` lists the permissions to declare. Real-device validation is required
before release.

## Ownership Rules

- Add reusable geometry, GPX analysis, ETA, guidance, and trail-intelligence calculations here.
- Keep map rendering, Android services, storage, Data Layer transport, notifications, and UI in
  their platform feature modules.

The phone's route parser accepts GPX files up to 32 MiB and rejects XML document-type
declarations before building the document. An unreadable route-library index is reported and
preserved rather than replaced with an empty library; an absent index starts a new library.

Canonical recording snapshots share immutable 256-point chunks. Appending and revising a
smoothing tail leaves previously published snapshots unchanged; smoothing and segment rules are
unchanged. Both phone and watch use this shared representation.

The phone checkpoints recording drafts using an atomic index and individually durable point
chunks. Unchanged chunks are reused, and the previous index remains readable until its replacement
is committed. Chunks the committed index no longer references, including ones left by an
interrupted checkpoint, are deleted after each successful checkpoint, so a long active recording
keeps only its current chunks. Existing single-file drafts are read and migrate on their next
checkpoint. A draft that cannot be read is reported when the map opens and stays where it is; starting
a recording moves it to `phone-rec-draft-unreadable` (only the latest one is kept) and records normally
(`PhoneRecordingDraftRecovery`). If Android 12 or later refuses to restart the recording service in the
background, the recording stops, its draft is kept and a notification (id 4205) asks the user to open
GlanceMap, which resumes it. The time in between is not recorded. The phone
checkpoints ordinary guidance position progress on accepted fixes at most once every 30 seconds;
route direction, start, pause, off-route, alert and dismissal changes still save immediately.
After a process loss, recovery can omit roughly 30 seconds of accepted guidance progress, or more
if writes fail.

Phone guidance stores route-start, reverse-suggestion, turn and off-route alert choices locally.
The shared start-decision engine receives those choices on each fresh fix; nearest-point start
still requires the engine's stable, accurate fix confirmation. The phone applies the selected
off-route threshold to guidance and its existing confirmation gate. Disabling off-route alerts
suppresses off-route and recovery feedback while retaining route status and arrival feedback.
Defaults preserve the previous phone behavior: go to the start, suggest reversal near the end,
40 m off-route distance, and 60-second alert repetition.
The optional phone recording-with-guidance setting is off by default. On successful new guidance
start, the service starts or recovers recording only when there is no active or saving recording;
stopping guidance does not stop or save the independent recording. Restoring an existing guidance
session does not start a new recording.

The phone recording panel caches distance and fastest-speed prefixes across sequential point
revisions and rebuilds them after missed revisions. Elevation and calorie statistics still run
their full existing calculations because their filters can depend on the complete recording.
The phone recording dashboard stores hiking and cycling metric rows separately, using stable
metric names. The storage keeps the watch's page encoding (1 to 5 rows of 1 to 4 metrics); the
phone UI calls them rows. Default rows lead with active time, distance and ascent and leave out
heart rate and cadence, which the phone cannot measure. A row lays out by its metric count: one
metric large, two or three across, four as two by two. "Show" chooses all rows stacked or one row
at a time with a pager. Rows and their metrics are reordered by dragging in General › Recording
settings, which also resets them to the defaults. An open row shows layout tiles (1, 2, 3, 2 × 2)
that set its metric count: fewer keeps its first metrics, more adds metrics not yet on the dashboard
(`resizePhoneDashboardRow`). Add row asks for the new row's layout first, shows the metrics it
starts with, and opens it; closed rows show only their small layout sketch. Unsupported readings display a dash; dashboard
selection does not change recording, sensor-source or GPX calculations.
The Record panel shows only the dashboard: its header holds the status chip, the hike/bike chip
(locked while recording), pause/resume, stop and a gear that opens General › Recording settings at the
panel's current height; Back from there returns to the Record panel, and the header's General settings shortcut opens General settings. When the Record panel is closed during a recording or pause, a pale chip
(`PhoneRecordingMapChip.kt`) sits at the bottom right of the map: a green button that pauses or
resumes at once, a red stop button beside it that opens the same save recap as the panel's stop, and the
elapsed time, dimmed while paused. Tapping the time opens the panel. Its buttons are 32 dp circles in 36 dp touch
targets and it has no status dot, so up to 9:59:59 it fits beside the centre button on a 360 dp wide phone (it
was about 170 dp wide and rose above that row). While the full-screen button is on the map the chip moves above
it, and above the comparison slider when it shows, since both do not fit beside the centre button.
During a recording, only auto-pause and progress vibration can be changed in Recording settings; the
service takes them from `PhoneRecordingSettingsState` (`PhoneRecordingSettings.withLiveRecordingSettings`)
and saves them in the draft at once, so a recovered recording keeps them. GPS timing, smoothing and the elevation source stay as the recording
started, because the track and elevation depend on them. Turning auto-pause off while auto-paused
resumes at once, since GPS no longer watches for movement then; turning it on starts a new stop
window. During a manual pause the recording stays paused: turning auto-pause on starts GPS to watch for
movement, and turning it off stops GPS unless guidance needs it. Phone diagnostics log the settings a recording runs with (`recording_settings` lines at
start, recovery and each change, and a "Recording settings" section). With auto-pause on, the stop
check logs bounded `auto_pause_evidence` lines (reason counts, window restarts, stop-window length,
distance to the last saved point and to the stop anchor, radius, accuracy and speed), at most every
30 s, 10 s after the last one when a running stop window restarts, and when a stop is confirmed.
Guidance dashboard pages use the phone's current route state and preserve the default remaining
distance, time, ascent and descent. Turn instructions and off-route warnings stay outside the
configurable metric pages. Page preferences are phone-local and reset with guidance settings. Hike and
bike keep separate guidance pages; pages saved before the split apply to both until one is edited.
Current elevation, speed, pace and barometric pressure are opt-in recording metrics read from the latest
recorded point. They never change recording calculations.

The phone settings follow the watch's order and names, with phone-only rows after a divider. Guidance GPS
timing defaults to the shared activity and adaptive policy; fixed choices replace only the guidance
interval, and the shorter of guidance and recording still wins. The screen-off saver asks for delivery up
to two intervals late with the screen off, only when no recording needs location, and freshness checks use
the longer delivery interval. It is off by default and needs real-device validation.
Hiding the guidance popup applies only while following the route normally; paused, off-route, pending
decisions, start, finish, missing-location and permission states always show it, and the notification
keeps its pause and end actions. Elevation progress bars replace the watch's elevation ring.
The popup keeps its narrow width beside the centre button. Collapsed, it shows a turn icon, the distance
to the turn and the turn alone (path names and the route name are left out), or "Off route" in the error
colour. Tapping it grows it upward at the same width: a "Then" line when the following turn comes within
150 m of the next, the first guidance dashboard page of the activity profile, elevation progress when
enabled, and pause and end.
The GPX elevation filter applies to guidance sessions and hike plans. Library and GPX analysis totals
still use the route profile, and recording totals keep their fixed filter.
Route tools settings are the route builder's defaults, stored per activity in `phone_route_tools`.
- Do not expose Mapsforge or MapLibre types from this module.
- Keep public units explicit in names, for example `distanceMeters` and `initialBearingDegrees`.
- Preserve existing behavior with focused unit tests whenever extracting watch logic.

## Planned Extensions

The next additions should define platform-neutral GPX enrichment, shared guidance state, and the
inputs needed for live “Next 30 minutes” and turnaround advice. Phone and watch adapters remain
responsible for their own file I/O, storage, and platform lifecycles.
