# Compass Module Architecture

This document is the contributor entry point for watch compass behavior.

## Phone map resume

The phone map stops its compass while inactive and clears the last heading. When Google Fused
cannot become ready, a SensorManager fallback that produces a renderable sample is remembered
for the lifetime of the map's compass source. On a later resume it tries that sensor first, but
accepts only samples timestamped after the restart begins. If registration fails or no usable sample
arrives within the existing 2.5-second readiness window, it retries Google Fused. Changing the
provider or sensor source, recalibrating, or recreating the source clears the preference.
The preference does not persist or change location acquisition, and no cached heading is rendered.
Compare resume captures and verify heading, backgrounding, calibration, and fallback on real phones.

## Phone map covered by a full panel

While a full panel hides the whole phone map, the sensors and `PhoneCompassSensorSource.state` keep running for the
panels (for example the compass settings), but the map's heading is held and MapLibre's compass listeners get no
samples (`mapListenersPaused`). The latest heading is delivered once when the map shows again. See
`docs/architecture/phone-map-visible-area.md`.

## Phone map screen and compass samples

A compass sample arrives about 15 times a second. `CompanionMapScreen` must not read `PhoneCompassSensorSource.state`
while composing, or the whole screen is composed again for each sample, behind a full panel too. It uses:

- `PhoneMapCompassReadings` for the map. For an online map the presentation changes only when the map's bearing
  does or the heading appears or goes away, because MapLibre turns its own marker from the sensor source. Offline and
  comparison maps also get the marker's rotation, in steps of more than 0.5°.
- `arrowHeadingDegrees()` for the north indicator, read while drawing only.
- `rememberPhoneMapMarkerTrust` for the marker's freshness and the cone. It checks every sample with the same
  limits as before and composes only when an answer changes.
- `rememberPhoneCompassStatus` for the compass settings, which show no heading.

MapLibre redraws the whole map for each heading it gets, so `PhoneCompassSensorSource` hands it one only after a turn
of more than `PHONE_MAP_BEARING_TOLERANCE_DEGREES` (0.5°) from the last it got (`PhoneMapCompassListeners`), as the offline
map does below. A slow drift still shows once it adds up, and a new listener, a map shown again or a heading that
returns always gets the current one.

The display rotation used to turn sensor readings is read once and again after Android reports a display change
(`PhoneDisplayRotation`). It used to be asked for with every sample, on the main thread.

Sensors, smoothing and thresholds are unchanged, and so is the heading the screen, trust checks and captures get.

## Watch map screen and compass samples

The watch compass publishes up to 25 states a second, and 50 during a turn. `NavigateScreen` must not read
`CompassViewModel.renderState` while composing, nor the rendered heading and map rotation, which change with every
frame of a turn. It used to, so the whole screen was composed again for each of them. Instead:

- `CompassScreenReading` holds what the screen shows (accuracy, interference, provider, quality, and the heading error
  while the cone shows it). The screen composes only when one of these changes.
- The rotation loop and the cone read the state flow. The cone reads the rendered heading in its own scope, for
  north-up only.
- `NavigateCompassWakeTelemetry` follows the samples in a coroutine, and only when a capture runs as the map appears.
- `NavigateRenderedAngles` holds the drawn heading and map rotation. The screen gets them at most every 40 ms. The red
  north arrow reads `northRotationDeg()` while its layer is drawn, so it turns with the map on every frame and nothing
  is composed again for it. At 40 ms it moved about 6° at a time in a normal 360, which looked like flickering.

Sensors, publication, smoothing and thresholds are unchanged.

## Phone offline map redraws

The phone's smoothed heading creeps by fractions of a degree at the sensor rate (`SENSOR_DELAY_UI`) even
when the phone lies still. The offline (Mapsforge) map redraws for a compass change only when the marker's
screen rotation or the map bearing has moved more than `PHONE_MAP_BEARING_TOLERANCE_DEGREES` (0.5°) from the
last applied presentation, or when the marker appears or goes away (`phoneMapCompassPresentationNeedsRedraw`).
Because the comparison is against the last applied value, a slow drift still shows once it adds up. Heading,
smoothing and sensor rates are unchanged. Before this, a still phone redrew the whole map about 15 times a
second.

## Phone north lock

A long press on the phone map's north indicator locks the 2D map north-up. The lock only fixes the map bearing at 0
in `phoneMapCompassPresentation`: sensors, smoothing and the marker's heading are unchanged. See "North lock" in
`docs/architecture/phone-map-visual-motion.md`.

## Phone compass trace

The phone diagnostics dialog has an opt-in **Compass trace** switch, the phone counterpart of the
watch Compass Deep Trace. It only writes while a phone diagnostics capture is active; switched on
without a capture, it waits for the next one. It is in memory only and is off again after the app
process restarts, including a capture resumed after process death. It reads values the compass
source already computes and registers no extra sensors, so heading, smoothing, fallback and
sensor rates are unchanged.

While active, `PhoneCompassTrace` (tag `PhoneCompassTrace`) logs:

- `compass_initial` and `compass_change` lines when pipeline, accuracy, renderability, calibration
  or interference flags change, including state-only updates such as accuracy callbacks;
- `compass_gap` when two samples arrive 1 s or more apart;
- one `compass_window` line per 5 s of samples: count, rate, max gap, callback latency, accuracy
  range, unrenderable count, unsmoothed and output heading range (first->last, net turn, spread,
  largest step, unwrapped through north), smoothing lag, pitch/roll, Google Fused heading error,
  and magnetometer field strength on the magnetometer + accelerometer pipeline.

Stopping the capture or the switch flushes the partial window and a `Compass Trace` report
section with totals and time spent at each accuracy. Window lines share the capture's bounded
4,000-line buffer, about 720 lines per hour with the map open.

## Scope

Main source roots:

- `app/src/main/java/com/glancemap/glancemapwearos/domain/sensors`
- `app/src/main/java/com/glancemap/glancemapwearos/presentation/features/navigate/effects/NavigateCompassEffects.kt`
- `app/src/main/java/com/glancemap/glancemapwearos/presentation/features/settings/CompassSettingsScreen.kt`

This module owns:

- heading source selection (`TYPE_HEADING`, `ROTATION_VECTOR`, `MAGNETOMETER` fallback),
- north reference handling (`TRUE` vs `MAGNETIC`),
- heading smoothing/jump guard/accuracy inference,
- magnetic interference detection,
- low-power cadence coordination from navigation lifecycle.

## Runtime Pipeline

1. `NavigateCompassEffects` starts/stops compass based on lifecycle, ambient state, and nav mode.
2. `CompassViewModel` forwards calls and exposes state flows from `CompassManager`.
3. `CompassManager` resolves sensor pipeline and registers listeners at current rate mode.
4. Sensor callbacks produce raw azimuth/heading, then apply display rotation + north reference handling.
5. Smoothing and quality logic computes final heading, accuracy, source status, and interference state.
6. Navigation UI consumes heading and quality state to rotate map/cone behavior.

## Reliability Contracts

- Sensor and Google fused samples carry both monotonic source-measurement time and callback-arrival
  time. Freshness is based on source time; callback time is diagnostic context only.
- Fused samples are accepted only when their source timestamps are strictly newer than the last
  accepted sample, are not stale, and are not in the future of callback elapsed time. Duplicate,
  out-of-order, stale, and future callbacks are recorded but cannot refresh freshness, integrity,
  or rendering. An accepted sample expires at its source time plus the stale window.
- An unusable Fused sample still belongs to the active request and advances source identity, but it
  does not refresh confirmed usable-sample freshness or clear the repeated-unusable fallback
  streak. A usable sample clears that streak and restores the normal confirmed-sample path.
- Every published heading carries a sequence identity and provider generation when available.
  Reference diagnostics reject marks whose provider sample and rendered sample do not share the same
  provenance.
- SensorManager registration generation is carried through raw samples and smoothing mutations.
  Re-registration is serialized with state mutation, so an old callback cannot consume bootstrap
  budgets, update inferred accuracy, reset new smoothing, or publish under the new registration.
  Each Fused integrity-monitor registration has its own listener, fixed callbacks, and rotation
  scratch state. Old events waiting across a restart are rejected using their original generation;
  events already past that check still belong to the original adapter request.
- During acquisition, one-shot or implausible absolute changes remain held. When no usable relative
  witness exists, two coherent, nonzero, bounded same-direction absolute steps allow the existing
  bounded correction path to follow genuine movement at normal or low-power cadence. Actual
  independent contradictions still block this path; the absolute-only disagreement threshold does
  not establish an independent contradiction. This responsiveness path does not establish trust or
  corroboration, and unchanged samples still use the stable acquisition window.
- With fresh, unsuppressed relative evidence, acquisition history uses its configured startup
  duration plus the existing sample-retention slack. It retains the minimum sample count at lower
  sensor rates. Acquisition without that evidence, tracking, and recovery keep the longer history;
  faster corroborated acquisition does not shorten magnetic or disagreement recovery.
- A provider jump that the relative witness contradicts during acquisition discards the witness
  evidence before it. The full startup duration and minimum sample count then start again. Google
  Fused can begin a request with one or more false headings; they delay acquisition only by their own
  duration, not until they leave the retained history. They remain held and are never rendered over
  a seeded heading.
- A contradictory fused jump is quarantined at the existing confidence-dependent disagreement
  threshold. Strong provider confidence cannot override independent contradictory motion. Repeating
  the same suspect sample or entering magnetic degradation does not release its preserved anchor;
  the degraded path uses the same jump guard as tracking. Bounded degraded motion remains available
  when no suspect jump is held. A meaningful relative correction must corroborate the provider before
  a held heading can move. Either one clear step between two samples or a slower turn that both
  sources complete together counts. The slower turn is measured from the last contradiction, must be
  long enough that a provider which did not follow it would itself count as contradictory, and does
  not accumulate while the magnetic field is unacceptable. A corrected provider may also clear
  quarantine by returning near the preserved pre-quarantine heading while the watch is stationary;
  quarantine is never trusted.
- Every newly established contradiction starts its own unresolved episode, also while an earlier one
  is still unresolved. A second jump is therefore released by the same corroboration as the first,
  instead of being compared indefinitely with the residual accepted before it.
- The optional Compass Deep Trace stores a bounded ordered decision-event ring. It records provider
  timing, integrity decisions, held output, render provenance, and explicit user reports while the
  trace is active. Consecutive unchanged render records are coalesced. The first quarantine or
  unresolved independent disagreement automatically preserves the currently retained pre-history
  plus a bounded two-second post-marker tail, labelled `automatic_integrity_incident`, even after
  the live ring rotates. The first explicit `heading_looks_wrong` report takes priority over an
  automatic capture and preserves history around the user-reported failure instead. Later reports
  do not replace that first explicit report. Capture remains opt-in and bounded.

Navigation enters panning only after touch movement exceeds Android's configured touch slop.
Sub-threshold finger jitter before a blocked multi-touch gesture does not disable compass-follow.
Intentional dragging still enters panning and requires recentering to restore follow.

SensorManager fallback silence becomes stale after the documented source-time window. Stale output
cannot drive map-follow rotation. Severe F3 contradictions are held by the integrity engine before
navigation sees them, while fresh renderable degraded or untrusted Fused output may still drive
bounded map-follow motion. The selected Fused provider keeps its normal green cone for ordinary
weak confidence; cone color is not a Fused trust indicator.
During wake, missing magnetic evidence may allow the existing bounded timeout to release a degraded
target, but it never becomes GOOD or trusted; active magnetic interference and recovery obligations
continue to hold the target. The recovery obligation is armed before held-output checks, and only
the exact unavailable-evidence timeout path may release an otherwise held degraded render.

Significant Fused provider-step diagnostics distinguish acquisition-held output, quarantine,
degraded or unresolved output, and accepted movement with actual relative corroboration. An
unsuppressed witness alone is not reported as corroboration.

## Display-frame rotation

`DisplayFrameMapView` applies the current camera rotation to the existing Mapsforge image on each
active display frame. It reapplies that rotation when a background image swaps in, so a slower
layer redraw cannot restore an older heading. Dot, cone, accuracy circle, and inspection markers
draw once in their existing layer order on the native frame, using the same buffer-to-view transform.
The transform preserves pan, zoom scale/pivot, and map-center offsets. These foreground layers are
excluded from the background image; hidden cones cannot linger in a cached bitmap. Layer add/remove
callbacks maintain the foreground snapshot, so native drawing never takes the background layer-list lock.

Active turns retain sub-degree animation and application steps without a second millisecond timer.
The existing stationary deadbands, turn hysteresis, interpolation, and visual step caps remain.
Fresh relative turns use the same turn detector without changing absolute heading authority.
The captured 121 ms input plateau and subsequent burst are replayed alongside full turns/reversals.
These tests do not measure physical watch display timing; hardware validation remains required.

### Drawing a turn evenly

In all 14 fast turns recorded on the OPWWE251 from September to December 2026, Google's heading advanced in alternating
small and big steps, for example 1.2, 3.4, 1.2, 3.4 degrees, 50 times a second. The display followed that rhythm: a
typical frame turned 31 percent more or less than the speed around it, the worst tenth 62 percent. Only 0.9 percent of
the frames came late. More easing would hide it, but doubles how far the map is behind the wrist.

During an active turn the loop therefore reads `CompassHeadingTrail` on each frame: the newest samples with their sensor
times, also those that publication skips. It reads them live, because a skipped sample that comes with the next state
makes the worst tenth twice as uneven. `NavigateTurnFollower` lets the loop approach the heading that `TurnPlayback`
reads from them: the mean of two neighbouring samples, at a steady delay behind the sensor. In a
replay of the 14 turns a typical frame is 6 percent off and the worst tenth 26 percent, with the same delay as before
(52 against 51 ms). That is a calculation; the watch still has to confirm it, and no other watch was measured.

- Only a plain live heading is replaced. Wake release, magnetic motion, step caps and held headings keep their target.
- Without a turn, without fresh samples, or with the SensorManager compass, the loop eases as before.
- Heading, publication, trust, cone rules and sensor rates do not change. The marker in north-up mode turns the same way.

While a compass capture runs, `NavigateTurnTelemetry` writes one `compass_turn` line for each turn of 45 degrees or more:
size, duration, peak speed, frames, late frames, `unevenPct` and `unevenWorstTenthPct` as above, the unevenness of the
sensor's own samples (54 percent in the 14 turns) and its delay. A turn over ten seconds is written in parts.

The rotation loop in `NavigateEffects.kt` runs on every display frame while the map or the marker turns. After 12 still
frames `RotationFramePacer` lets it wait for the next compass state instead, for at most 50 ms, because the wake and
magnetic rules also depend on the time. A turn still starts on the first frame after its compass state. A still watch on
the map used to run the loop 60 times a second. Its battery effect has not been measured.

## Temporary motion during magnetic holds

`NavigateMagneticMotionFallback` preserves the visible map angle when the existing wake gate
blocks Google Fused absolute heading for magnetic interference, or the integrity engine holds a
quarantined contradictory jump, then applies only fresh game-rotation turns. Current magnetic
evidence beyond the engine's hard validity limits also starts backup during active navigation,
even after the wake gate has settled. The engine owns this severity classification and publishes
it with the render state; stale or unavailable magnetic evidence cannot retain the severe flag.
Mild magnetic warnings still allow absolute heading movement. Jump holds use the engine's explicit
preserved-jump-anchor flag. General quarantine or a weak confidence/disagreement label is insufficient.
With no accepted absolute anchor, a disturbed cold start uses the map's current orientation as a
provisional visual origin and hides the cone immediately. Only subsequent fresh relative turns
move that origin; it is not an estimate of north. It never changes the absolute provider heading,
uncertainty, trust, or quarantine decision.
Relative samples carry source time, request generation, horizontal projection, and display rotation.
Missing, old, future, mismatched, steeply tilted, or implausible samples cannot drive rotation.
Gaps, registrations, display-frame changes, and wake/panning sessions re-establish the relative
origin at the current visible heading without applying missed turns. The motion budget does not
renew on wake and expires after 60 seconds without absolute recovery. Expiry stops relative motion;
it cannot itself hide the cone.

The shared `MapViewModel` retains this controller across Navigate disposal and MapView recreation.
During an active episode it also retains the last applied map heading and accepted-anchor status.
A recreated compass-follow map retains cone suppression immediately and restores the angle once
the view has dimensions, before heading updates and wake validation start;
fresh relative samples then establish a new origin without replaying turns while away. Re-entry
does not renew the original 60-second deadline. A real cold start or replacement provider cannot
inherit an accepted Fused anchor, and the continuity state is never persisted across process death.
A recreated map without an active restorable episode acquires its own absolute anchor.

With an accepted absolute anchor, the cone hides after 500 ms of a continuous magnetic wake hold,
jump quarantine, or severe magnetic episode, retaining the location dot. Brief spikes and ordinary
weak confidence do not hide it.
Once the navigation gate allows a fresh, stable, unheld absolute heading, navigation reconnects
with a four-degree visual step cap.
Recovery in the same interactive session requires one second of stable tracking. A later wake uses
the existing wake gate's validation without adding another recovery delay for the old episode.
A new hold during reconnection requires the stable recovery window again.
Historical unresolved-disagreement metadata still qualifies provider trust, but cannot prolong
navigation backup after the actual hold releases. Cached samples and current jump holds cannot
establish recovery.
An already hidden cone returns only when the visible heading is within five degrees of that target.
There is no additional uncertainty message, apart from the [calibration hint](#calibration-hint) for an uncalibrated
sensor. Existing north-up and panning behavior is preserved.
Witness suppression caused by disagreement with the disturbed absolute source does not itself
invalidate physical relative motion; freshness, projection, frame continuity, and plausible-step
checks remain mandatory. This is temporary estimated orientation, never proof of north accuracy.

Since schema 5, Deep Trace records the actual relative sample/time/generation/frame used by each coasting
render, cone suppression, and mode transitions. Capture remains opt-in and bounded.
Episode-start diagnostics identify whether an absolute anchor was accepted. Motion-hold transitions
distinguish expired drift budget from unavailable relative motion.

While Deep Trace is enabled, an independent uncalibrated magnetometer listener captures its field
and estimated hard-iron bias alongside the calibrated sensor. At most one `magnetic_calibration`
snapshot per second records copied vectors, magnitudes, sensor accuracy, measurement/arrival times,
sample ages, and pair skew. These snapshots share the existing bounded line and event buffers.
Calibration snapshots reject old registration generations and duplicate/out-of-order measurements.
Missing or malformed uncalibrated samples remain unavailable; they never mix
into calibrated field statistics or drive production heading, trust, severity, or recovery.

### Calibration hint

Google Fused uses the watch's magnetic sensor. While that sensor is uncalibrated, Google's heading can be far off, and
only moving the wrist through many directions makes the watch's own system calibrate it. In the capture of 2026-12-29
(OPWWE251) the sensor reported about 2,030 uT and accuracy 0 for 83 seconds. Turning at walking pace did not help. A
wrist movement did within seconds, and Google's heading then moved by about 120 degrees against the gyroscope.

`MagneticCalibrationTracker` reads the accuracy and field strength of the magnetic samples that the integrity monitor
already receives, and publishes `UNKNOWN`, `UNCALIBRATED` or `CALIBRATED`. It registers no sensor and has no path to the
engine, trust, the cone or the map. It starts again at `UNKNOWN` with every sensor registration, and stays there while
the SensorManager compass runs.

- `NavigateCompassCalibrationHint` opens `CompassCalibrationDialog` over the map when the state is `UNCALIBRATED`, in
  compass mode only, never over another prompt, workflow or turn-by-turn guidance, and at most once in 24 hours.
  Pop-ups opened outside the map screen, such as What's new or a permission question, are recognised because the map's
  window has lost the focus; the hint waits until the map has been on top for two seconds. It also shows during a
  recording. "Never show again" and the switch in the compass settings turn it off.
- The dialog shows the movement and a ten-second countdown. Success comes only from `CALIBRATED`; without it the
  dialog says so, and a success that arrives later still shows. Success vibrates twice and turns the dialog green until
  Done is tapped, for ten seconds at most.
- Recalibrate in the compass settings opens the same dialog. The sensor may be calibrated already, so the movement
  then takes at least six seconds. Heading, seed and integrity state are never reset by either.
- The SensorManager compass keeps its own `CompassRecalibrationDialog` and alerts.

### Motion reference in the trace

Schema 6 adds `motion_reference` lines (`CompassMotionReferenceTrace`). At about 25 points per second they put three
sources side by side: Google's heading, the game-rotation witness, and the turn of the raw gyroscope around each
watch axis, with the accelerometer vector and field strength. Turns are totals since the trace began. A gyroscope
pause over 200 ms is counted in `gyroGaps` and never filled in. The lines use sensors the trace already registers and
their own bounded buffer, so other trace lines are kept as long as before. They are diagnostics only: the gyroscope
does not reach the engine, the map, or the motion backup.

Reason: on the OnePlus OPWWE251, the game rotation vector turns without the watch in the first seconds after a sensor
start, and swings towards the magnetic heading: its median distance to Google fell from 83 to 13 degrees in 10 seconds. In 27 flat five-second trace windows from September to December 2026, its net turn differed from the raw
gyroscope by a median of 12 degrees and by more than 20 degrees in 9 windows. Google's heading differed by a median of
1 degree and by more than 20 degrees in 2. In replays the engine still settled at the same time in calm starts, so
the witness rules are unchanged. During a magnetic hold the map can follow such a turn. No other watch was measured.

## Ownership

- `SensorManagerOrientationProvider.kt`, `CompassHeadingProcessor.kt`, `CompassAlgorithms.kt`,
  `CompassManager.Support.kt`, and `CompassRuntime.kt`
  - Sensor registration, source pipeline resolution, declination handling, smoothing, freshness,
    accuracy, and diagnostics inputs.

- `CompassViewModel.kt`
  - UI bridge to manager start/stop/settings actions.

- `CompassHeadingTrail.kt`, `NavigateTurnFollower.kt`, `TurnPlayback.kt` and `NavigateTurnTelemetry.kt`
  - Even drawing of a turn and its measurement; read-only towards the heading.

- `NavigateCompassEffects.kt`
  - Compose lifecycle wiring and low-power mode transitions.

- `CompassSettingsScreen.kt` and `CompassRecalibrationDialog.kt`
  - User-facing compass configuration and recalibration trigger.

- `MagneticCalibrationTracker.kt`, `NavigateCompassCalibrationHint.kt`, `CompassCalibrationDialog.kt` and
  `CompassCalibrationPhase.kt`
  - Calibration state of the magnetic sensor under Google Fused, the hint on the map and the guided movement.

- `CompassHeadingSourceMode.kt` and `NorthReferenceMode.kt`
  - Configuration enums shared by settings, runtime, and diagnostics.

## Guardrails

- Keep Android sensor API handling inside the orientation-provider and compass-manager support
  files under `domain/sensors`.
- Keep Compose lifecycle side effects in `NavigateCompassEffects.kt`.
- Keep pure math helpers in testable `internal` functions.
- Any change affecting heading stability or power must include before/after evidence in PR.

## Tests

Current compass unit tests live under:

- `app/src/test/java/com/glancemap/glancemapwearos/domain/sensors`

When adjusting heading math or thresholds, update/add tests in:

- `CompassManagerMathTest.kt`
