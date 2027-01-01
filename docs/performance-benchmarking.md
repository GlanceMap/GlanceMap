# Performance Benchmarking

## Experimental 3D terrain

Use Full diagnostics for the same map, DEM, track, pitch and pan/zoom sequence
on each watch run. `Terrain3D` reports session startup, tile and elevation work,
draw and redraw counts, gesture counters, Java heap samples and failures. These
counts are not GPU frame time or a smoothness measurement. Exported diagnostics
include a memory snapshot. Use a frame trace to assess smoothness and a separate
matched Battery Benchmark capture for battery and thermal comparisons. Capture
modes and diagnostic overhead must match between runs. Physical-watch measurements
are still required.

`render_activity` records when the 3D loading ring starts or finishes, with the
observed visible imagery, failed visible tiles and pending imagery/elevation
counts. While loading, it also reports those counts and the ring percentage at
most every five seconds, so long waits can be diagnosed. It does not prove that
the GPU has presented a complete frame.
`standby` records screen-off pause and wake within one session; compare session
IDs, tile work, memory and wake timing on the physical watch. The session closes
after 30 seconds off-screen, and Android can discard its EGL context earlier.
`dem_grid_cache_hits`, `dem_grid_cache_misses` and retained-byte counters report
the bounded cache of completed elevation grids. Compare matched wake and pan
sequences; these counters alone do not establish a real-world speed improvement.

Use these benchmarks before and after performance changes so improvements are measured on the same device and data set.

## Device Setup

- Use the same physical Wear OS device for baseline and after measurements.
- Use the same selected offline map, theme, GPX/POI overlays, and relief overlay setting.
- For relief measurements, make sure DEM files are installed and the relief overlay is enabled before running.
- Keep battery level, charging state, screen brightness, and thermal state as consistent as possible.

## Commands

Run all watch macrobenchmarks:

```sh
./gradlew :macrobenchmark:connectedBenchmarkAndroidTest
```

Run all phone companion macrobenchmarks:

```sh
./gradlew :companionmacrobenchmark:connectedBenchmarkAndroidTest
```

In Android Studio, use the `macrobenchmark` module/classes for the watch and the `companionmacrobenchmark`
module/classes for the phone. The watch benchmark APK declares the watch hardware feature so Android Studio
can install it on a Wear OS device.

Run only the phone companion idle baseline:

```sh
./gradlew :companionmacrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.glancemap.glancemapcompanionapp.macrobenchmark.PhoneCompanionBenchmarks#filePickerIdleBaseline
```

For phone map return and gesture measurements, configure the phone in English, dismiss onboarding
and permissions, select the map screen, and choose the same map, viewport, zoom, GPX overlays,
network and device conditions for each run. Run once with the offline map and again with the online
map; retain the same long GPX overlay for each comparison. These benchmarks do not install map or
GPX fixtures, clear tile caches, or prove that all tiles or overlays are visible. Record the cache
state and use the phone debug capture to compare viewport completion separately.
On a tester's phone, without a cable, the debug capture's frame, screen-open, online-request and
action lines (`docs/architecture/phone-debug-capture.md`, Smoothness and action timing) show where the app
stutters; its Battery only mode compares recording settings' drain. They are field evidence, not a
substitute for matched benchmark runs.

```sh
./gradlew :companionmacrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.glancemap.glancemapcompanionapp.macrobenchmark.PhoneCompanionBenchmarks#mapBackgroundReturn
./gradlew :companionmacrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.glancemap.glancemapcompanionapp.macrobenchmark.PhoneCompanionBenchmarks#mapColdReturn
```

The first measures returning from Home to the retained process and includes two pans; the second
uses cold startup and includes the same pans. Frame timing does not measure when tiles finish
loading. Benchmark startup may kill the process between iterations, but does not clear app data or
the disk cache, so a cold process is not necessarily a cold tile cache.

For recording statistics, profile a long active recording with the recording statistics panel open
using a CPU trace. Compare the time in `phoneRecordingTrackStatistics` at matched point counts and
settings; repeat with the panel closed to separate recording work from display work. Elevation and
calorie filters depend on the whole recording, so any incremental replacement needs parity tests
covering missing elevation, segment boundaries, tail revisions, missed revisions and restoration.
Do not infer battery impact from CPU timing alone.

Run only the navigation recomposition/memory baseline:

```sh
./gradlew :macrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.glancemap.glancemapwearos.macrobenchmark.WatchNavigationBenchmarks#navigateActiveSessionBaseline
```

Run only the map load hot-path baseline:

```sh
./gradlew :macrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.glancemap.glancemapwearos.macrobenchmark.WatchNavigationBenchmarks#mapLoadHotPathBaseline
```

Run only the relief memory/DEM baseline:

```sh
./gradlew :macrobenchmark:connectedBenchmarkAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=com.glancemap.glancemapwearos.macrobenchmark.WatchNavigationBenchmarks#reliefPanMemoryBaseline
```

## Metrics To Compare

- Navigation: `navigateScreenRecomposeCount`, `navigateContentRecomposeCount`, heap/RSS memory. Run `navigateFrameTiming` separately if the device reports RenderThread slices.
- Map load: startup timing plus `mapLayerUpdateSumMs`, `mapFileOpenSumMs`, `renderThemeBuildSumMs`, `themeSelectionApplySumMs`, `dynamicThemeCreateSumMs`.
- Relief: `reliefDemDiskMapSumMs`, `reliefDemReadDecodeSumMs`, `reliefTileBuildSumMs`, `reliefTileBuildCount`, heap/RSS memory. DEM tiles are normally read from shared uncompressed copies in the app cache (`relief.demDiskMap`, which includes the one-time copy); `relief.demReadDecode` runs only when a copy cannot be written or mapped. Clear app cache before a cold-run comparison, and compare RSS file as well as heap because mapped samples count as file-backed memory.

Watch benchmark JSON and trace artifacts are written under:

```text
macrobenchmark/build/outputs/connected_android_test_additional_output/
```

Phone companion benchmark artifacts are written under:

```text
companionmacrobenchmark/build/outputs/connected_android_test_additional_output/
```

Save the baseline artifacts before making optimization changes, then run the same benchmark command again after each coherent batch.

For phone recording checkpoint and guidance changes, use the same phone, GPS cadence, route,
screen state, battery level and capture mode for matched long sessions. Check recording recovery
after interruption, pause/resume and GPX export, plus guidance recovery after turns and off-route
transitions. Compare checkpoint I/O and memory separately from battery and temperature; unit tests
do not establish device runtime or battery improvements. Shared recording snapshot changes also
require the corresponding watch recording and recovery checks.

## Map Zoom and Configuration Regression Checks

Use a short Full diagnostics capture with recording and TBT off. Keep the map, rotation, theme,
DEM settings, and zoom gesture sequence matched to the baseline; downloaded data and viewport size
materially affect tile generation. The release Git SHA does not identify uncommitted APK changes.

- Reproduce the Bayern sequence: rapidly zoom 16 to 6, then return to 12 and stop. Compare the
  last zoom timestamp with the first drawable current-viewport tiles. `mapRenderer.zoomQueue`
  reports queue reprioritization on displayed zoom changes; pending jobs exclude running jobs.
  Existing worker limits and running jobs are retained. Startup prewarming stops after a zoom
  change, including when its delayed arm has not fired yet.
- Switch map/theme A to B to A. `mapRenderer.recreateTileCache` reports `diskRetained=true` when
  replacing a different configuration. Check the returned map and theme appearance for stale tiles.
  Explicit invalidation and rebuilding the same identity still purge rendered content. Map and
  theme signatures now include full-resolution modification times and file identity, so installing
  this build can require one initial render for the newly keyed buckets.
- Within one bundled theme, switch style or overlay configuration A to B to A. The return should
  report `generated_theme_cache_hit` and reuse A's tile-cache identity. Four generated XML variants
  are retained per theme using separate usage records; a fifth evicts the least recently used
  unselected variant. Confirm each configuration's appearance and that the current file is retained.
- After the first use of this fingerprint schema, reinstall/update an APK with unchanged bundled
  theme assets. `themeComposer.fingerprintForTheme` should report `asset_content` once per theme in
  the new process; resource preparation and generated XML should report cache hits, preserving the
  selected variant's tile-cache identity. The fingerprint uses APK entry names, sizes and checksums
  without extracting resource bytes. Changed XML, added/removed assets, or changed resource content
  must invalidate the theme. `bundle_fallback` retains installation-based invalidation when APK
  metadata is unreadable, required assets are missing, or split APK entries are ambiguous. Bump
  `THEME_COMPOSITION_VERSION` when XML composition or bundled rendering changes require invalidation.
  A genuinely uncached theme/viewport can still need tile rendering, especially during rapid zoom.
- During theme changes, compare `theme_viewport_ready` with `mapRenderer.visibleTiles` for the
  current layer. Cache notifications alone cannot complete this wait. The existing 4,500 ms
  appearance timeout remains bounded and reports `theme_viewport_timeout` if tiles are still absent;
  it is not proof of successful rendering. Rapid theme changes must cancel the previous wait.
- Enable relief with known DEM files and repeat pan/zoom. Download completion alone does not
  establish that `relief.demDiskMap` or `relief.demReadDecode` ran. Check terrain appearance and the retained elevation
  behavior before merging the streaming decoder changes.

Do not infer battery savings from these diagnostic captures. Compare battery separately with the
same workload and capture mode. Use the combined checks below for recording display and navigation
state delivery; measured frame-time and recomposition comparisons still require a watch profile.

## Final Performance Batch: PERF-001, PERF-004 and PERF-008

Map-file opening, persistent tile-cache opening/replacement, theme-file preparation and DEM
signature/coverage preparation now run on IO. Renderer configurations and layer updates remain
serialized across suspension; prepared resources are released if a request is cancelled before
delivery or the renderer is destroyed. Layer mutations remain on Main. Relief shutdown interrupts
its worker without waiting up to 200 ms on Main; late tile publication releases its bitmap rather
than adding it to a destroyed layer. Cache sizes, disk identities, retention, worker limits and
startup prewarming policy are unchanged.

Recording display preparation uses immutable views of canonical saved points. Sequential updates
rescan only the changed smoothing tail and rebuild safely after missed revisions or restoration.
One history layer draws those views on the Mapsforge drawing thread, replacing full-history
coordinate copying and Polyline synchronization on Main. The existing two-point hold, live tail,
manual pause bridges, segment boundaries, paints and projection are preserved. Display revision
metadata is neither persisted nor exported. Canonical point capture, smoothing, distance, cadence,
GPS source handling and GPX output are unchanged.

GPX and recording lines on both Mapsforge maps draw from `TrackLineShape` (`trailcore/map`), not from the
Mapsforge `Polyline`, which draws a complete line for every frame. It keeps the Mercator positions, cut into
blocks of 64 steps with their bounds, so a frame only visits the stretches in view, skips points that share a
pixel, and a live recording replaces only its changed tail. The stretches go into one path, so a translucent
line has no darker joints; dashed lines are drawn whole, because their dashes start at the line's start. The
remaining `Polyline`s are set through `setPoints`, never through `latLongs`, which leaves them without bounds.
On the online map a live recording is split at a multiple of 256 points: only its short tail is sent for a new
position (`splitLiveRecording`), and the other GPX lines are not sent again. No device timing exists yet.

Navigation collects a presentation flow that ignores retained-anchor coordinate-only updates.
The full state still retains every rendered position for wake handling. New fix timestamps,
accuracy, source epoch/mode, acceptance, startup state, zoom and navigation changes still reach the
screen. This removes a demonstrated state-delivery cause; it does not establish measured Compose
frame-time savings or eliminate every navigation recomposition.

Run **one combined Full diagnostics watch session** for this batch and the bundled theme fingerprint
fix, rather than a separate watch test for each edit:

1. With recording and TBT off, repeat rapid zoom and same-map screen wake, then force-close and
   reopen. Switch maps/themes A to B to A; also change a theme while another change is preparing.
   Confirm the final selection appears, controls remain responsive, and no stale/missing layer
   persists. Async map preparation spans include suspension; use a trace to distinguish elapsed
   preparation time from Main-thread CPU time. For the fingerprint fix, an APK update with
   unchanged assets should retain prepared resources and generated variants as described above.
2. With installed DEM data, enable hillshade and relief, pan/zoom, then disable them while tiles
   are building and return to the map. Confirm terrain and elevation still work when re-enabled,
   and teardown causes no visible stall or crash. Existing worker and cache budgets must remain.
3. Record a short moving route, pause/resume nearby and farther away, switch screens and wake the
   watch. Confirm the green saved history/live tail, pause bridges, segment gaps and marker remain
   correct; save and open the GPX. Unit fixtures cover all three smoothing modes, missed updates,
   restoration, a 20,000-point append and drawing equivalence. A long-recording profile remains
   useful for quantifying the benefit, rather than required to establish a claimed speedup.
4. Return to POI/GPX screens after successful loading in the same process, then reopen after the
   process restart. Reuse the cold/warm library checks below and confirm trust/zoom controls and
   retained positioning still behave correctly. Export the combined diagnostics capture.

Watch validation of this final batch and the theme fingerprint is pending. Unit tests do not prove
GPS/sensor continuity on hardware, smoother frame times or battery/runtime savings.

## Map Startup Position Regression Checks

With recording and TBT off, restart the process without clearing cache or app data. Capture startup
with Full diagnostics and the same map/theme and configured default zoom.

- When the service supplies a recent accepted fix before the live marker's wake hold releases,
  `navigate.startupMapPreview status=centered` should appear once. The map can show that area while
  the current-position marker retains its existing freshness/accuracy checks. The preview does not
  publish a marker or guidance anchor and does not change GPS requests, cadence, or wake thresholds.
- Compare the preview event with `mapRenderer.visibleTiles reason=startup_preview` and subsequent
  drawable tiles. The first renderer draw can precede location centering; its `.cold` label alone
  does not establish disk-cache loss or time until the user's area is visible.
- Pan or focus a POI before a fix arrives: startup preview must not recenter the chosen view. Warm
  screen returns with a retained position must also keep their current view. Confirm normal following
  resumes when a trusted marker update arrives, including with a noncentral marker anchor setting.
- Test offline mode, no usable fix, and location-source changes. Existing offline centering and the
  15-second no-position fallback remain in use; a previous-source or stale fix cannot preview the map.

Watch timing and appearance still require device validation. No persistent position store or new
polling/prewarming activity is added by startup preview.

## Cold POI Library Regression Checks

Use Full diagnostics and the same downloaded POI files and visibility selections. The first load
after installing the metadata cache still runs the existing database scans. Wait for loading to
complete before testing a process restart; screen wake alone may retain the in-memory cache.

- Restart the app process without clearing app data or cache. `metadata_cache` should report
  `source=DISK` for unchanged categories, coverage, and previously counted category selections.
  A forced refresh in the same process should report `source=MEMORY`. Compare `reload_complete`
  duration and confirm file names, category order, total/enabled counts, coverage, and markers.
- Change enabled categories and file visibility, then restart. Visibility preferences are read
  live. A new category selection may run one `source=DATABASE` count; previously counted selections
  can reuse disk results. Counts must remain unique point counts, including points in several categories.
- Replace/import a file, including an atomic replacement with the same size and modification time,
  and delete a file. Changed data must rescan and deleted rows must disappear. Rename a linked GPX
  file and confirm the POI folder label updates; the GPX link is deliberately read live.
- Clear only the app cache, retaining downloaded POI files. Loading must rebuild summaries and
  publish the same library. Missing, invalid, or obsolete records fall back to database reads.

Summaries live in the app's private cache directory, with at most 64 completed records per metadata
type and 256 KiB per record. They validate source path, size, full modification time and file identity,
schema version, and checksum. Files without a usable identity skip persistence. Cache reclamation
by Android can therefore make a later restart cold again.

`metadata_stage` identifies database opening, category rows/grouped counts, coverage, unique counts,
GPX links, file listing, and the user source read. `metadata_cache` reports a hashed file identifier,
file size, selection size, and source, without file names or coordinates. These events run only during
Full capture and occur per operation, without polling. `elapsedMs` includes device sleep;
`uptimeMs` excludes deep sleep. `cpuMs` is recorded only around synchronous work on one IO thread,
not around coroutine suspension. `reload_complete` also reports uptime for the whole library load.

Real-watch cold/warm timings, correctness after import/selection changes, and battery impact still
require device validation; unit tests do not establish those results.

For WorldWind 3D benchmarking, record the map, theme, selected and actual DEM,
angle, hill shading, GPX, brightness, connectivity and capture mode. Collect
settled idle captures, a repeated pan/zoom/orbit/recenter sequence, and exploration
captures. Record redraw and draw counts, heap, battery and temperature where
available. Session interval telemetry identifies the renderer; WorldWind session-end
totals also cover sessions shorter than one minute. Compare `dem_skipped_grids` (intentional coarse-grid limit) with
`dem_failed_grids` (unexpected retrieval errors), heap and tile work; compare
read/load and panning behavior near HGT boundaries when evaluating WorldWind's
decoded-tile cache budget. `dem_cache_hits`, `dem_cache_misses`, `dem_hgt_loads`,
`dem_hgt_decoded_bytes` and `dem_hgt_load_ms` are cumulative session counters;
decoded bytes are total work. `dem_cache_retained_bytes` is the current decoded
sample-array size after eviction, and `dem_cache_peak_retained_bytes` is its
session peak. At session end `dem_cache_retained_before_close_bytes` records the
size before teardown. These numbers exclude tiles being decoded, temporary arrays,
other caches, native memory and GPU memory; they are not peak process memory.
`hold_starts` counts single-finger downs on the 3D map, including ordinary taps and pans.
`hold_activations`, `hold_cancel_movement`, `hold_cancel_release`,
`hold_cancel_multitouch` and `hold_cancel_interrupted` count outcomes, not user
intent. Activation delay totals and maxima are elapsed time from touch-down to
the hold callback, not time to the first visible frame. They contain no coordinates.
`track_rebuilds` and `marker_updates` distinguish GPX geometry rebuilds from
location marker updates; compare them during a moving-GPS run. GPU memory
and WorldWind internal work that is not exposed
are unavailable, not zero. A short or noisy battery run does not establish
battery equivalence.

## Offline bundle update checks

Update checks retain the local integrity checks and compare remote metadata in batches of up to
four requests. A network I/O failure is retried once after 250 ms; HTTP errors, missing saved
metadata, and incomparable metadata still leave the affected file unchecked. Bundles remain
sequential, and a known local repair or remote change still takes precedence over an incomplete check.

On a watch, compare before and after using the same installed bundles, network, and selection.
Check a bundle with many elevation tiles, multiple selected bundles, an interrupted connection,
and a bundle without saved metadata. Confirm the results and repair actions remain correct, and
record elapsed time separately from battery impact. Real-device measurements are pending.
