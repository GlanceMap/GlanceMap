# Phone debug capture: process ends and crashes

The phone's debug capture (`diagnostics/PhoneDebugCapture.kt`) is started by the user and survives the process
ending. This note explains how to read a capture whose process ended while it ran.

## What is written, and when

- Logged lines and section updates are persisted on a background writer, at most once a second, because each write
  rewrites the whole file (up to 4,000 lines). Before, a busy capture wrote without a pause, which also weighed on the
  battery and smoothness it measured. A process killed by the system or by a native crash can lose the last second; an
  uncaught exception, a start and a stop write at once.
- While the map is composed and a capture runs, `PhoneMapDiagnosticsEffects` checkpoints every five seconds,
  in the background too. That rewrites the capture file even when no new line is logged, so the file's last
  write time is within a few seconds of when the process ended.
- `[PhoneMapOrientation] event=map_orientation` lines (`PhoneMapOrientationDiagnostics`) are written per mounted
  renderer when the orientation state changes (`reason=state`: camera control, follow, orientation, manual
  bearing, compass pipeline, accuracy, renderable, calibration, interference, north reference, display rotation,
  marker observation, or a map or marker error crossing 10°), when the smoothed heading (`reason=heading`) or the
  map bearing (`reason=map`) moved 15° or more since the last line, at most two a second, and otherwise as a
  `reason=summary` every 10 seconds. Every line carries all angles, errors and sample ages. Before, any 1°
  change logged a line every 0.5 s and these lines filled about 40% of a capture.
- On an online (MapLibre) map, the marker's compass bearing is read from the location source only right
  after MapLibre's render thread has answered a question put on its queue (`PhoneMapLibreMarkerReader`,
  `PhoneMapLibreRenderThread`). That read makes the UI thread wait for the render thread, and a heavy map can hold
  that thread for 10 seconds or more on an older phone, which froze the whole screen during a capture. MapLibre's
  frame listeners were used for this before, but report such a frame too late: a Galaxy S8 Active capture still
  shows freezes of 11 to 18 seconds in this read. While the thread is busy, the line repeats the last reading and
  `markerAgeMs` gives its age; `markerObservation=render_busy` means no reading has been taken yet. A map with its
  own style (Open Waters: Seamap, OpenFreeMap) is never read and gives `markerObservation=heavy_style`.
- On the next launch within an hour, the capture resumes and logs
  `[PhoneDebugCapture] event=resumed_after_process_end gap_ms=…`. `gap_ms` is measured from the file's last
  write, not from the last line, so the process ended about `gap_ms` before the resume line. The export then
  says `Termination: process ended during capture`.

## Telling a crash from an OS kill

- A Java or Kotlin exception that reaches the default handler, on any thread including coroutines on the main
  thread, logs `[UncaughtException] class=… errno=… thread=… stack=…` (no message) (24 frames) and writes the capture
  synchronously before the previous handler runs (`installCrashCaptureHook`). No such line means the process
  did not end through an uncaught JVM exception.
- The same kind of crash is also kept when no capture runs: `PhoneCrashStore`, installed when the process starts,
  writes `files/diagnostics/phone-last-crash.txt`, replaced by the next crash. Every report exported afterwards,
  whichever capture it is for, has a `Last Crash` section with its time (`CrashedAt`, which can be long before the
  capture), the version and build that crashed, the thread, and the exception classes with their stacks and
  errno, without messages. Read a release stack with the `mapping.txt` of the build named there.
- A native crash (for example in MapLibre) or a low-memory kill leaves no line. Android 9 and older keep no
  exit reason, so `PhoneMemoryPressureDiagnostics` logs the memory warnings the app received:
  `[PhoneMemory] event=trim_memory level=NAME(n)` or `event=low_memory`, with Java heap, native heap and the
  device's available memory. `COMPLETE(80)` shortly before the end points to a low-memory kill; the kill can
  also come with no warning, so its absence proves nothing.
- Failures that used to reach only logcat also write a capture line with the exception class: watch delete and
  map list requests, service bind and restore, GPX selection parsing, network address lookups, unhandled transfer
  coroutine failures (`[PhoneTransfer]`), WorldWind start-up, DEM read/unpack and offline theme loading. The
  logcat line keeps its detail; the capture line leaves out file names, URIs and DEM tile ids.
- Nothing but that last crash is written outside a capture, and no line carries a location or personal data.

## What a capture line leaves out

A capture is meant to be shared, so its lines never carry file names, paths, URIs, the watch's name, a
bounding box, BRouter or DEM tile names, or exception messages (they can contain paths). The helpers in
`diagnostics/PhoneCaptureRedaction.kt` give stand-ins, and logcat keeps the real values:

- `captureErrno(error)`: only the errno code from an I/O message (`ENOSPC`, `EACCES`), used by the crash line
  and folder-source failures (`exception=… errno=…`).
- `captureFileRef(name)`: the extension and a 4-digit reference, such as `file=gpx#3f9a`. Lines about the
  same file in one run share a reference. The reference is salted per process, so it cannot be looked up from
  a list of likely names, and it changes after the app restarts.
- `captureWatchRef(nodeId)`: the first 8 characters of the Data Layer node id, as other transfer lines show it.
- `captureBboxSize(bbox)`: only the box's size, such as `bbox=0.50x0.25deg`.
- `captureReason(text)`: only the code before the first colon of a transfer result or retry reason, such as
  `HTTP_PAUSED`.
- `captureErrorClass(error)`: only the exception's class. `PhoneTransferDiagnostics.error` and
  `PhoneDownloadDiagnostics.error` add it as `exception=…`.

Release builds rename classes, so the shrinker keeps the names of exception classes
(`-keepnames class * extends java.lang.Throwable`) for these lines to stay readable. Lines that report a
result type log a plain label instead of a class name, such as `[WatchGpxExport] export imported
result=added|already_in_library`.

BRouter tile lines give the step (`step=3/12`) instead of the tile name. Overpass server status text is
kept because it describes the server, not the user.

## Map location summary

While a capture runs, the 2D map's location source (`PhoneMapLocationSource`) logs one line every 30 seconds with fixes, when its location request stops, and when the capture ends:

`[PhoneMapLocation] event=location_callback_summary generation=… window_ms=… accepted=… rejected_inactive_subscription=… rejected_invalid_timestamp=… rejected_older_fix=… acc_samples=… acc_median_m=… acc_max_m=…`

`acc_samples` counts the accepted fixes in the window that reported an accuracy; `acc_median_m` and `acc_max_m` are their median and largest accuracy in metres, to one decimal, or `none` when no accepted fix had one. They show how large the GPS accuracy circle should have been. The line has counts and metres only, never coordinates.

## Weather timing

Every forecast request through `WeatherForecastRepository` (route, location and trip weather) logs one
line, without coordinates or place names:

- `[Weather] event=forecast source=memory_cache|persisted_cache`: served from a fresh cache, no request.
- `[Weather] event=forecast source=network duration_ms=…`: the Open-Meteo request and how long it took.
- `[Weather] event=forecast source=stale_cache|failed duration_ms=… reason=timeout|dns|tls|response|unexpected`:
  the request failed; an older forecast was shown, or none.
- `[Weather] event=place_name_wait outcome=found|none duration_ms=…`: the weather screen waited for the place
  name lookup after the forecast arrived.
- `[Weather] event=store op=latest|record|history_place|history_all|clear outcome=ok|failed duration_ms=…`:
  one read or write of the saved forecasts (`WeatherForecastStore`), so a slow store shows apart from slow
  requests. A failure adds `error=<exception class>`, never its message, which can hold a file path.

The hike screen adds `[PhoneHike] event=weather_load_started points=N refresh=…`, then
`event=weather_loaded samples=loaded/points duration_ms=…` or `event=weather_load_failed duration_ms=… exception=…`.
Route points are fetched two at a time, so a slow load shows as several long `network` lines or as
`samples` lower than `points`.

## Map GPX loading

`[PhoneMapGpx] event=gpx_load_started|gpx_load_completed` counts the Route Library and GPX-folder sources the map
reads. A completed load with `skipped_sources` above zero adds `skipped=<kind><index>:<reason>`, for example
`folder7:read_error:IOException`: `route` or `folder`, the source's position in that load, and
`unavailable`, `read_error`, `too_large`, `no_track` (a GPX without a track or route of two points, such as
waypoints only or an empty file; skipped without an exception, so no class follows) or `parse_error`, with the
exception class. A GPX with only `<rte>` route points loads like a track. File names and paths are never logged.

The map keeps each source's last load and reads a source again only when it changed: a Route Library route when
its save time (`importedAtMillis`) or Library entry changes, a folder file when its modification time or size
does (a provider that reports no time means the file is read on every load). Unreadable sources are retried on
the next load; a readable file without a track stays skipped until it changes. `reused_sources=N` on the
completed line counts the sources taken over unread.

## Smoothness and action timing

Smoothness telemetry lets a tester run a capture, use the app as usual (pan online and offline maps, open
panels, show and hide POIs, rename and delete), and send the capture so the slow places show on that phone.
`diagnostics/PhonePerformanceTelemetry.kt` owns it, and only collects while a capture runs and battery-only
mode is off:

- `[PhoneFrames] event=device`: total RAM, low-RAM flag, app heap class, cores, screen size in dp, density and
  refresh rate, logged once per capture so captures from different phones can be compared.
- `[PhoneFrames] event=frames screen=… map=still|moving_online|moving_offline frames=… slow=… frozen=…
  worst_ms=… p90_ms=… budget_ms=…`: one line per screen and map state every 5 s (the map's capture checkpoint
  also writes them), from the activity window's
  frame metrics (API 24+, on a background thread). A frame is slow past 1.5 refresh budgets, frozen at 700 ms
  or more (Android vitals). `screen` names the open panel (`map`, `library_split`,
  `maps_expanded:settings_map_online`); the map counts as moving for 0.5 s after a camera move. Dialogs draw
  in their own windows and are not counted. With the map still and nothing changing, the window should draw
  almost no frames: the offline map is not redrawn for a compass turn under 0.5° (see `docs/compass/`).
  `slow_by=ui:4,wait:1` counts the slow frames by the stage that took longest: `wait` (the main thread was busy
  with other work when the frame was due), `ui` (touch, animation and Compose recomposition), `layout`
  (measuring, layout and recording the drawing) or `render` (the render thread). MapLibre and the 3D view draw on
  threads of their own, which none of these stages measure. `built=turn:40/38,none:70/4` counts the frames, and the
  slow ones among them, by what the app composed in them (`diagnostics/PhoneFrameBuilds.kt`): `turn` for the whole
  map screen while two fingers turned the map, `screen` for the whole map screen for another reason, `map` for the
  online map's part alone, `none` for neither; small parts, such as the scale bar, count as `none`. It is left out
  when every frame is `none`. Behind a full panel that hides the whole map, no
  `map=moving_…` line is expected while following (see `phone-map-visible-area.md`).
- `[PhoneFrames] event=map_options live_elevation=… live_distance=… live_route=… north_locked=…`: the options that
  work on every step of a map move, logged once per capture on an online map and when one changes.
- `[PhoneFrames] event=frozen_frame screen=… map=… total_ms=… wait_ms=… ui_ms=… layout_ms=… render_ms=…`: each
  frame of 700 ms or more, with the same stages.
- `[PhoneFrames] event=main_blocked blocked_ms=… thread=… heap_mb=… screen=… map=… calls=…`: the main thread did
  not answer for 0.7 s, logged again at 2 and 5 s (`diagnostics/PhoneMainThreadWatchdog.kt`, checked every
  250 ms while the app is on screen). `calls` lists what it was running, innermost first, as
  `class.method:line`; no values. A release build has shortened names: turn them back with the `mapping.txt` of
  that same build, so keep that file with an installed test build.
- `[PhoneFrames] event=main_unblocked blocked_ms=… main_cpu_ms=…`: the freeze ended. CPU time near the blocked time
  means the main thread was working; near zero, it waited for a lock, storage or another thread.
- `[PhoneFrames] event=screen_open screen=… first_frame_ms=…` and `event=toggle name=poi_show|poi_hide|
  gpx_show|gpx_hide first_frame_ms=…`: time from the change to the next frame drawn. A POI show also has the
  existing `poi_query … duration_ms` line for when the markers arrive.
- `[PhoneOnlineMap] event=requests count=… failed=… cancelled=… avg_ms=… max_ms=… kb=…`: MapLibre's network
  requests in the same 5 s window, timed by an OkHttp interceptor. Tiles MapLibre cancels because the map moved on
  are counted as `cancelled`, not failed, and left out of the timings. MapLibre answers from its cache before OkHttp, so cache
  hits are not counted, and URLs are never logged (tile URLs can carry provider keys).
- `[PhoneRelief] event=summary reason=periodic|stop|detached window_ms=… zoom=… zoom_min=… zoom_max=…
  sample_step_px=… tiles_rendered=… tiles_empty=… tiles_failed=… render_ms=… render_max_ms=… cache_hits=…
  cache_misses=… queued=… queue_full=… stale_skipped=… dem_misses=…`: the offline slope overlay
  (`map/terrain/PhoneReliefOverlayDiagnostics.kt`), counted since the previous line. The relief worker writes
  it after a tile once 10 s have passed, so a still map with every tile cached writes nothing until the next
  tile, the end of the capture or the layer's removal (`detached`). `zoom` is the last drawn zoom; hold a zoom
  for more than 10 s to get a line for it alone. `render_ms` is the worker's total time computing tiles in the
  window, `tiles_empty` the tiles with no band (cached without a bitmap). `cache_hits` and `cache_misses` count
  tile lookups per drawn frame, so a tile still being computed is a miss on every frame. `stale_skipped` counts
  queued tiles of a zoom no longer drawn, dropped unread, and `dem_misses` the 1-degree DEM tiles opened
  because the three-tile DEM cache did not hold them. Read it next to `[PhoneFrames] map=moving_offline`.
- `[PhoneAction] event=action name=… duration_ms=… result=ok|failed|cancelled`: rename and delete of maps,
  GPX, POI files and routes, folder create, rename, delete and move, bulk folder deletes, and trip changes,
  from start to saved and refreshed. Names are fixed tokens, never the item's name.
- `[PhoneMapPoi] event=source_delete lock_wait_ms=… delete_ms=…`, `event=source_delete_done delete_ms=…
  visibility_ms=… refresh_ms=…` and `event=sources_read files=… reused=… duration_ms=… validate_ms=… count_ms=…
  categories_ms=… filed_ms=… slowest_file_ms=…`: where a POI file delete spends its time, from waiting for the
  POI file-name lock to taking the file out of the list (`refresh_ms`); `sources_read` times a full re-read of
  every POI file, which a rename, an import, a download or a new map screen still does and a delete or a settings
  reset no longer does; `reused` counts the files whose size and modified time had not changed, so they were not
  opened again. Counts and durations only, never a file name.
- `[PhoneMapPoi] event=poi_query_completed|partial|stale_result_rejected|cancelled|failed request=… results=…
  duration_ms=… queried_sources=… failed_sources=… far=true|false`: one line per map POI viewport query.
  A query replaced by a newer one (another area, changed choices) reports `cancelled`; one dropped because POIs
  were hidden or the files are read again reports `stale_result_rejected`. While following, most should be
  `completed`.
  `far=true` marks a query between zoom 7 and 10, which reads only the categories shown from far away and the
  POIs switched on one by one, at most 60 markers; files with neither are not opened, so `queried_sources` can
  be lower than the shown files. A failed query adds `category=query_error`, a partly failed one
  `category=source_read_error`.

## Live overlays

`map/conditions/PhoneOverlayDiagnostics.kt` logs short `[PhoneOverlay]` events for rain radar, snow cover,
heat hotspots and sea marks:

- `event=layer_on|layer_off layer=radar|snow|hotspots|seamarks|names|…` when an overlay is switched;
- `event=feed_read layer=… duration_ms=… result=image|none` and `event=feed_failed layer=… duration_ms=… error=…`
  for the radar's, snow's and hotspots' list of images, with the exception type only;
- `event=image_shown layer=radar age_min=…` or `layer=snow|hotspots age_days=…` when a newer frame or day is drawn;
- `event=radar_outside_coverage` and `event=radar_inside_coverage` when the radar overlay is on and the map moves
  out of or back into the areas the radar covers, the mainland US and Europe;
- `event=tiles layer=… tiles=… failed=… avg_ms=… slowest_ms=… error=…`, one line per overlay every 20 tiles, on
  the first tile 30 s after the last line, and when the overlay is switched off. Tiles are told apart by their
  host in the network hook of MapLibre and of the radar and hotspot tiles over offline maps; sea marks and the
  other tile overlays over a `.map` file are downloaded by Mapsforge and are not timed. A snow tile counts once,
  with the time of all the downloads it is made from. A failure is an HTTP status or an exception type.

`[PhoneBattery] event=phone_state` is written when the capture starts and stops and every minute between, with the
fields of `event=battery_sample` below. A hot phone (`temp_c`, the battery's temperature) or battery saver (`saver`)
slows every screen, so compare smoothness only between captures where these are alike. `thermal` is `na` before
Android 10. There is no drain summary: the detailed telemetry of such a capture uses power itself.

No line carries a position, a place or a URL: the overlays' request URLs hold the map area.

## Battery-only capture

The capture dialog's Battery only switch, above Compass trace, matches the watch's battery benchmark. It is
chosen before a capture starts and kept across restarts. While such a capture runs,
`diagnostics/PhoneBatteryTelemetry.kt` logs `[PhoneBattery] event=battery_sample` every minute, and when
recording starts, pauses, saves or stops: level, charging, temperature, voltage, current, charge counter,
process CPU since the previous sample, screen, battery saver, thermal status, and the recording state, GPS
profile and GPS interval, so recording settings can be compared. Frame timing, online request timing, action
timing and the compass trace stay off; the other capture lines, which are written only on events, are kept.
A `Battery` report section keeps the drain from the first to the latest sample (duration, level, %/h, mAh
used and average mA from the charge counter) and is marked invalid if any sample was taken while charging.
Samples need the CPU awake, so they space out while the phone sleeps; the summary stays correct because it
uses the first and latest sample.
