# Recorded GPX metadata

Recorded activities use GPX 1.1. The root `creator` identifies the exporting
GlanceMap version. Track `src` contains the recording device manufacturer/model
when known; `type` carries the activity profile. Coordinates, elevation and UTC
timestamps remain standard GPX point fields.

`RecordingCaptureMetadata` is captured when recording starts, stored in the
recording state and JSON draft, and passed unchanged to the exporter. It includes
the recording app version/build, device manufacturer/model, Android version/API
level/build, and the location source mode, requested sampling interval, effective
location interval, elevation source and power-saving state observed at start.
Settings can change during recording; fields ending in `AtStart` describe only
the initial snapshot. Old drafts leave missing identity/configuration unknown.
No account identifiers, device serials, personal device names or Bluetooth
addresses are exported.

These values use the existing `gmap` namespace:
`https://glancemap.app/gpx/extensions/1`. `RecordingCaptureMetadata.extensionValues`
defines the metadata tag names. Missing/blank values and invalid numeric values
are omitted; a known `false` power-saving value is preserved.

Per-point `RecordedLocationQuality` is captured before asynchronous processing,
preserved by track copies and draft persistence, and exported as:

| Extension | Meaning |
| --- | --- |
| `locationProvider` | Android provider name, when supplied |
| `locationSourceMode` | Active location source mode at capture |
| `gpsVerticalAccuracyMeters` | Vertical uncertainty of the input location, metres |
| `gpsSpeedAccuracyMps` | Speed uncertainty of the input location, metres/second |
| `locationAgeMillis` | Delivery age calculated from monotonic timestamps, milliseconds |
| `gnssSatellitesUsed` | Satellites the GNSS chip used for a direct watch-GPS fix |
| `gnssUsedCn0AvgDbHz` | Mean C/N0 of those satellites, dB-Hz |
| `rawLatitude`, `rawLongitude` | Accepted fix position before fixed-lag smoothing (full diagnostics capture only) |

These uncertainties describe the input location, not the subsequently processed
elevation or speed. The GNSS values come from the latest `GnssStatus` report taken within 3 s of
the fix. They are written for watch-GPS fixes during any recording (and with full diagnostics
capture), and are omitted for fused/phone fixes and when no matching report exists.
Some watches (OnePlus OPWWE251) report fixed placeholder uncertainties for direct
watch GPS (125 m horizontal, 250 m vertical, 25 m/s speed), and recording filters those
fixes with an assumed 18 m.

Point spacing uses the satellite count. The movement gate holds a fix back as stationary
jitter while it is within `0.35 × accuracy` (hike 2.5–8 m, bike 4–14 m) of the last saved
point, using the larger of the two points' accuracies. For a placeholder fix computed from at
least 25 used satellites, that radius uses 8 m instead of 18 m (2.8 m instead of 6.3 m when
hiking). Two OnePlus OPWWE251 rides with a phone recording in parallel (2026-11-19, 2026-11-20)
put such raw fixes a median 2.6–2.8 m, and 90% within 6.8–9.8 m, from the phone track (cross-track
distance only, bike rides, saved points only). On a 2026-12-01 walk at 1 s, the 6.3 m radius
saved a point about every 4–5 s (median 7.1 m apart; 992 of 1445 fixes held back). Fixes with
fewer or unknown satellites keep 18 m, and the quality filter, jump checks, step-stillness rule
and smoothing still use 18 m. On a 2026-12-13 OnePlus walk with a phone reference, the 249
points saved 1 s apart (screen-on glances) measured 400 m against 398 m for the phone over the
same time (+0.4%), so the denser spacing adds no jitter distance; a long screen-off walk at
1 s has not been compared yet. The raw position fields are written
only while full diagnostics capture is on: the `trkpt` coordinates stay the smoothed canonical
track, and the raw pair lets smoothing adjustments and cut corners be measured offline. Fixes
that never became points (held, suppressed or rejected) are not included. Unknown/future monotonic timestamps have no exported age.
Existing raw/effective horizontal accuracy, elevation source, speed, pressure,
sensor data, segment reasons and processing versions retain their meanings.
No satellite count, fix type or DOP is fabricated from accuracy in metres.

`exportedPointCount` and `exportedSegmentCount` describe the written geometry;
`recordingGeometry=canonical_processed` identifies the canonical saved track.
`recordingLocationCallbackCount` counts callbacks delivered to recording, including
paused/skipped callbacks. `recordingQualityRejectedFixCount` counts only explicit
quality-gate rejections, not every callback that failed to become a point.
`recordingQualityHeldFixCount` counts fixes the quality gate held as possible jumps
(a held fix may later be confirmed, so it is an event count, not lost points).
`recordingMotionSuppressedFixCount` counts fixes the movement gate kept back as
stationary jitter or unconfirmed slow progress. Together they show whether gaps came from
fixes that never arrived or from fixes recording chose not to store. Watches reporting a
fixed 125 m accuracy are filtered with an assumed 18 m, so a high held count on such a
watch suggests that assumption is too tight.
`recordingCountersScope` is `session` or `since_recovery`, because diagnostic
counters reset after draft recovery. These counters are not a complete raw track.
Detailed lifecycle, provider and rejected-point events stay in diagnostic telemetry.

While automatically paused, recording retains a bounded window of fixes that satisfy
the existing resume-motion test. On confirmation it can replay a credible restart
through the normal motion and quality gates, preserving measurement times and the
auto-pause boundary; distance starts at the recovered segment, not at the pre-pause
point, unless the pause is joined into one continuous line (see below). Manual pauses and unconfirmed or abandoned starts are not replayed. Sensor
values without suitable historical measurements remain unknown. Auto-pause thresholds
and active-time backdating are unchanged.

## Recovery draft

The watch saves the running recording to `current.json` about once a minute and on important changes
(`RecordingDraftPersistScheduler`, `TraceRecordingDraftStore`). `current.json` holds the counters and
names the point files. Points are stored in blocks of 256 (`RecordingDraftPointBlocks`, folder `points`):
a block whose points did not change keeps its file, so a long hike writes its newest points only. New
blocks get new names and are synced first; `current.json` then goes to a temporary file, is synced and
replaces the old one in one step, and only after that are blocks it no longer names deleted. An
interrupted save therefore leaves the previous draft complete. A block that cannot be read becomes a gap
in the track instead of losing the recording. Drafts from earlier versions, with all points inside
`current.json` and missing fields written as `null`, are still read.

## Reading GPX files

The watch GPX parser treats a value that is missing, not a number, `NaN` or infinite as missing, and
drops only the point when its coordinates are unusable; a segment break on that point moves to the next
one. A file that still cannot be loaded stays in the list without a distance, and the other files load
normally. The debug log records the kind of error, the file size and the number of points read, never the
name or content.

## GPS-gap segments

The rule and the segment-transition distance live in `:trailcore`
(`shouldStartRecordingGpsGapSegment`, `recordingGpsGapDistanceMeters`,
`withSegmentTransitionDistance`), so watch and phone recordings bridge gaps,
count gap and joined-pause distance and write `gmap:gapDistanceMeters` the same way.

A recovered fix is a GPS-gap candidate when the larger of the delivery gap and the time
since the last stored point reaches the continuity threshold (two sample intervals,
15 s, or 2× the median callback interval). Because that clock starts at the last
stored point, held or rejected fixes count toward it. A candidate starts a new
`<trkseg>` with `segmentStartReason=GPS_GAP` only when all of these hold:

| Check | Hike | Bike |
| --- | --- | --- |
| Gap at least | 60 s | 30 s |
| Straight-line displacement above `max(base, accuracy before + after)`, capped | 40–80 m | 80–150 m |
| Gap longer than the bridge limit, **or** progress implausible | 180 s | 90 s |

Progress is plausible when the live distance recovery cap would not shorten it: reported
speed (hike at most 3 m/s, bike 12 m/s; fallback 1.4 or 5.5 m/s) × elapsed time × 1.35,
plus the summed effective accuracy (at least 8 m). Effective accuracy is used, so the fixed
125 m watch-GPS value does not widen the check. A plausible moderate gap stays in the
same segment and is drawn in the normal track colour, like other trackers; its full
distance counts both live and in the saved track. Long or implausible gaps keep the
separate segment and grey connector. Across them, live distance and the saved track
count the same capped straight line, stored on the first point of the new segment as
`gmap:gapDistanceMeters`; saved-activity distance, the elevation profile, ETA and
route-tool lengths read it back. A manual or automatic pause that resumes within the
existing 30–60 m join distance is written as one continuous segment, so the saved track
counts the straight line walked during the pause (stored as `gapDistanceMeters` on the
resumed point). A pause shown with a grey connector and session-recovery boundaries count
no distance. Files recorded before this field count none for their GPS gaps. In the
2026-11-09 OnePlus OPWWE251 walk, two joined pauses (38 m and 14 m) made the saved track
about 20 m longer than the live distance at that time.

An automatic pause is only noticed to have ended after the user has moved off again, so its
resumed point may also join when it lies within the restart allowance: the resumed fix's reported
speed (at most 12 m/s) × 30 s × 1.35, plus the summed accuracy (at most 60 m). A walking restart at
1.3 m/s keeps roughly the old limit (about 69 m with 8 m fixes); a bike leaving a red light at
5.3 m/s allows about 250 m. Without a reported speed, and for manual pauses, the 30–60 m limit
applies. In the 2026-11-17 OnePlus OPWWE251 ride a red-light auto-pause resumed 102 m away at
5.3 m/s and was split with a grey connector; it now stays one track and counts that distance.

## Live GPS distance

Live GPS distance (`TraceRecordingUiState.distanceMeters`, the dashboard value and the GPX
`gmap:distanceMeters` summary) is the length of the canonical saved track, kept by
`RecordingCanonicalDistanceTracker`: points that left the fixed-lag smoothing tail never
change, so their steps are summed once and only the bounded tail is re-measured. Live and
saved distance therefore match, including gap and joined-pause distance. When fixed-lag
smoothing later removes a GPS spike or drift, live distance drops back by that amount, and
it follows the user's track smoothing setting like the saved track. Draft recovery
recomputes it from the recovered points. External-sensor distance sources are unchanged.
The tracker lives in `:trailcore`, and companion recordings use it the same way
(`PhoneRecordingUiState.distanceMeters`: the Record panel, progress vibration and the saved
summary). The phone no longer runs the separate estimate, which fed only its displayed
distance. A phone recording is still needed to confirm the Record panel.

The earlier separate estimate (`RecordingWatchGpsDistanceGeometry`: local three-point
smoothing, one-point lag, continuity cap) still runs for the distance diagnostics
(`recordingWatchGpsRawGeometryMeters`, continuity caps) but no longer feeds the displayed
distance. In the 2026-11-14 OnePlus OPWWE251 walk it read 4018 m against 3825 m for the
saved track (5.05%); speed × time over the same stretches showed the extra came mostly
from short out-and-back spikes that the saved track removed. The saved track can also
cut a real corner (one 10-point stretch was about 19 m short of speed × time), which this
change does not address. A walk on the watch is still needed to confirm the dashboard.

This replaces the earlier rule that split every qualifying gap after 60 s (hike) or 30 s
(bike). While moving, that rule depended on time alone: walking covers 66–84 m in 60 s,
above the 40–80 m allowance. The 2026-10-27 OnePlus OPWWE251 evening recording split on
57 m in 60 s at about 1 m/s. A walk with a screen-off dropout must still confirm the
visual result on a watch.

Pressure fusion currently checks its latest pressure snapshot against the GPS
measurement time. For delayed GPS batches, a newer pressure sample cannot be used
as a fresh historical sample; timestamp-matched pressure history is a separate
investigation and is not changed by restart recovery.

Valid heart rates (1–255 bpm) are also written as Garmin TrackPointExtension v1
`gpxtpx:hr`, retaining `gmap:heartRateBpm` for existing readers. Steps/minute remain
`gmap:cadenceSpm`; they are not copied into Garmin's revolutions/minute field.
Activity timing, pause bridging, segmentation, filtering, distance and elevation
algorithms are unchanged.

`fastestSpeedMps` is the fastest adjacent-segment geometric speed inside one
continuous segment. Since `fastestSpeedMethod=continuous_segment_geometry_v2`, a
segment whose geometric speed exceeds `max(endpoint Doppler speed) * 1.3 + 0.5 m/s`
is treated as position error (sparse fixes cutting corners, 1 Hz jitter) and
cannot become the maximum; Doppler speed only bounds the value and is never
reported itself. Segments without endpoint Doppler speed are unguarded, so
imported files without `speedMps` keep the `v1` result. Readers still accept
persisted `v1` values.

`recordingDistanceSource` is `WATCH_GPS` or `POD` for watch recordings and
`PHONE_GPS` for companion recordings, which always measure distance from the
phone's fused location.

Watch recordings are titled with the start date, start time and end time
(`yyyy-MM-dd HH:mm HH:mm`, local time) unless the user enters a title. Companion
recordings use the same shared format prefixed with the activity type, for
example `Hike 2026-11-04 09:12 11:40`; this title is both the GPX `<name>` and
the library display name.

The phone route index keeps each recording's active time (`gmap:durationSeconds`,
falling back to `gmap:totalDurationSeconds`) as `recordedDurationSeconds`, so
Library rows show real time for recordings and an estimate (`~`) for planned
routes. Recordings indexed before this was stored are backfilled once from the
GPX header, alongside the activity profile; `0` marks a recording without one.

The phone REC menu displays a live view of the recap metrics. Track summaries are
calculated from recorded points off the UI thread using the same elevation,
speed and calorie helpers as the saved recap. The service publishes its existing
session step counter separately for presentation, tagged with the recording
generation and restored from the draft; it does not change sensor acquisition,
recording filters or saved statistics. Unsupported sensor metrics remain unknown.

Stopping a phone recording follows the watch flow: Stop pauses an actively
recording session and shows the recap with Save, Discard and Cancel. Save writes
the GPX to the Library (disabled until two points exist), Discard asks for
confirmation before deleting the session, and Cancel resumes only a session that
the prompt itself paused. No second recap is shown after saving.
A manual pause logs `session_paused source=button|notification|stop_prompt`; auto-pause logs
`session_auto_paused` instead. As on the watch, GPS keeps running through an auto-pause, and through a manual
pause while auto-pause is on, so moving again can resume the recording; a manual pause with auto-pause off stops
GPS (`location_subscription_stopped reason=inactive_or_permission`). Changing auto-pause during a manual pause
applies the same rule at once.

Phone auto-pause confirms a stop from GPS stillness: accurate fixes within the
stop radius of the last track point and below the stop speed. The regular window
needs 20 s (bike) of such fixes and restarts after a 15 s gap. Once still, the
fused provider often slows or stops delivering fixes, and indoors it loses the sky,
so a bike stop is also confirmed after 30 s of stillness evidence from the first
still fix: only an accurate fix showing movement clears that evidence, while
inaccurate fixes and silence neither clear nor extend it. A timer confirms the
stop when no fix arrives at all. GPS loss while moving never starts the evidence,
so it does not pause. Both paths backdate the pause to the first still fix. Hike
auto-pause is unchanged. Diagnostics log `auto_pause_still_started`,
`auto_pause_still_cleared`, `auto_pause_fix_ignored`, `auto_pause_window_gap_restart`
and the pause `reason` (`window`, `stillness` or `silence`).
New recording summaries derive watch walking average cadence from recording steps
and Time (Active); a known zero is exported as zero. Their HR mean is weighted by
covered active sensor time, independent of GPS points. `heartRateCoveredSeconds`
reports coverage and `heartRateAverageMethod=active_time_weighted_v1` identifies
this method. Missing HR intervals are excluded, never replaced with zero or an
indefinitely carried reading. Legacy recovered drafts without a sensor checkpoint
retain their older point-based HR mean and omit these coverage/method tags.
`cadenceAverageMethod=active_time_steps_v1` marks the watch step/time mean. Readers
preserve an explicitly unknown session mean rather than deriving a substitute
from sparse GPX point sensor values; unmarked older files retain their fallback.

References: [GPX 1.1](https://www.topografix.com/GPX/1/1/),
[Garmin extension schema](https://www8.garmin.com/xmlschemas/TrackPointExtensionv1.xsd).

## Watch heart-rate permission compatibility

Recording heart-rate permissions are selected by device API: `BODY_SENSORS` through API 35,
`android.permission.health.READ_HEART_RATE` on API 36+. Request, registration, and diagnostic
grant checks share the same selector. Legacy manifest declarations are capped at API 35, with
the granular heart-rate permission declared for newer devices. Background sensor permissions are
not requested; recording uses a user-started foreground service.
Physical-device checks must cover actual permission grants and screen-off sensor callbacks.
