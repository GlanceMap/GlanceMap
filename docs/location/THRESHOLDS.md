# Location Threshold Rationale

This file documents intent for important location constants.

Source constants files:

- `app/src/main/java/com/glancemap/glancemapwearos/core/service/location/config/LocationServiceConstants.kt`
- `app/src/main/java/com/glancemap/glancemapwearos/core/service/location/service/SelfHealFailoverCoordinator.kt`
- `app/src/main/java/com/glancemap/glancemapwearos/core/service/location/processing/LocationCandidateProcessor.kt`
- `trailcore/src/main/kotlin/com/glancemap/trailcore/recording/RecordingFixQualityFilter.kt` (shared with the phone)
- `app/src/main/java/com/glancemap/glancemapwearos/presentation/features/navigate/motion/MarkerJumpGate.kt` (watch position marker only)

## How To Use This File

- When you change a threshold, update the matching row.
- Include expected effect on both accuracy and battery.
- Reference measurement context (device model, route, environment).

## Key Thresholds

| Constant | Current value | Purpose | Accuracy impact | Battery impact |
|---|---:|---|---|---|
| `HIGH_ACCURACY_BURST_DURATION` | `8000 ms` | Max burst window for immediate requests | Faster convergence for fresh fix | Short high-power window |
| `HIGH_ACCURACY_BURST_INTERVAL` | `1000 ms` | Update interval during burst | Dense burst sampling | Higher short-term GPS cost |
| `STATIONARY_INTERVAL_BACKGROUND_MS` | `60000 ms` | Passive/background floor interval | May reduce reactivity while still | Lower continuous drain |
| `FOREGROUND_MIN_DISTANCE_M` | `1 m` | Interactive min distance gate | Better path continuity | More callbacks when moving |
| `BACKGROUND_MIN_DISTANCE_M` | `5 m` | Passive min distance gate | Less detail in passive mode | Fewer callbacks |
| `IMMEDIATE_COOLDOWN_MS` | `2500 ms` | Prevent rapid repeated bursts | Limits redundant bursts | Protects battery |
| `WATCH_GPS_DEGRADED_ACCURACY_M` | `100 m` | Watch GPS degraded threshold | Detect persistent poor fixes | Triggers follow-up logic |
| `WATCH_GPS_DEGRADED_STREAK_THRESHOLD` | `4` | Consecutive degraded samples to flag | Avoids single-sample false alarm | Avoids frequent mode churn |
| `WATCH_GPS_MAX_ACCEPTED_ACCURACY_M` | `130 m` | Relaxed acceptance cap for watch-GPS source mode, including Auto-mode fallback when fused/phone-assisted location is unusable | Prevents blank marker when watch GPS is coarse | Slightly more noisy fixes accepted in watch mode |
| `WATCH_GPS_AUTO_FALLBACK_INTERACTIVE_MAX_ACCURACY_M` | `65 m` | Historical target for good Auto-mode fallback quality; effective fallback acceptance is never stricter than `WATCH_GPS_MAX_ACCEPTED_ACCURACY_M` | Keeps fallback usable while still distinguishing poor vs good in UI/recovery logic | Avoids forcing repeated reacquisition when onboard GPS is the only live source |
| `IMMEDIATE_GET_CURRENT_TIMEOUT_MS` | `12000 ms` | Timeout for immediate `getCurrentLocation` during startup/burst | Gives slow first fix more time before returning null | Slightly longer bounded high-accuracy attempt |
| `AUTO_FUSED_FAILOVER_ACCURACY_M` | `120 m` | Auto-fused poor accuracy threshold for fallback | Escalates when fused quality is persistently weak | May switch to higher-power watch GPS |
| `AUTO_FUSED_FAILOVER_STREAK` | `4` | Consecutive poor fused fixes before fallback | Reduces false fallback triggers | Avoids frequent source churn |
| `RECORDING_PHONE_CONNECTION_RECHECK_INTERVAL_MS` | `10000 ms` | Phone-link recheck interval during an active recording (otherwise 30 s) | Notices a silent phone disconnect sooner, shortening the gap before watch-GPS fallback | One extra lightweight Data Layer node query per 10 s while recording; not measured |
| `WATCH_GPS_FLOOR_MAX_ACCEPTED_ACCURACY_M` | `250 m` | Acceptance ceiling for a recognised watch-chip placeholder accuracy (watch GPS, and fused while the phone is not confirmed connected) | Placeholder is not a measurement, so fixes are kept instead of dropped; larger values stay dropped | None beyond keeping already-delivered fixes |
| `WATCH_GPS_CONSTANT_ACCURACY_MIN_M` / `_MIN_FIXES` / `_MIN_SPAN_MS` / `_TOLERANCE_M` | `50 m` / `5` / `20000 ms` / `0.05 m` | Learning a stuck watch-chip accuracy value on other brands | Real estimates vary; a large value repeated exactly is treated as a placeholder | None |
| `IMMEDIATE_PHONE_RECHECK_MIN_GAP_MS` | `3000 ms` | Rate limit for phone checks triggered by fused fixes carrying the placeholder | Switches to watch GPS sooner after a silent phone drop | Occasional extra Data Layer query; not measured |
| `AUTO_FUSED_RECOVERY_ACCURACY_M` | `65 m` | Watch GPS quality threshold to recover back to auto-fused; the known 125 m watch GPS floor does not qualify | Requires genuinely better watch GPS quality before switching back | Helps avoid sticky high-power mode without bouncing away from usable onboard GPS too early |
| `AUTO_FUSED_RECOVERY_STREAK` | `4` | Consecutive good watch GPS fixes to recover | Adds hysteresis for stable recovery | Avoids oscillation between sources |
| `AUTO_FUSED_RECOVERY_MIN_FALLBACK_MS` | `20000 ms` | Minimum fallback dwell before recovery | Prevents immediate back-switch churn | Reduces request re-registration churn |
| `AUTO_FUSED_RECOVERY_PROBE_MIN_FALLBACK_MS` | `30000 ms` | Minimum fallback time before periodic probe back to auto-fused | Ensures fallback has meaningful runtime before probing | Limits probe overhead |
| `PENDING_JUMP_CONFIRM_WINDOW_MS` / `_MAX_AGE_MS` | `15000 ms` / `120000 ms` | A fix rejected as a jump is accepted when a later fix lands within the confirm radius. Up to 15 s the radius is accuracy only (`max(30 m, both accuracies + 20 m)`); from 15 s to 120 s it adds `max(speeds, 1.5 m/s) × age`, so screen-off fixes 20 s or more apart can confirm. Older deferred fixes are not confirmed. | Ends long runs of rejected good fixes after one wrong reference fix: a Samsung SM-L350 hike at 20 s screen-off (2026-11-26) lost about 100 s of walking per event with the old fixed 15 s window. Two wrong fixes that agree with each other after a longer gap can now be accepted; not yet field-validated | None |
| `RECORDING_NO_FIX_BACKOFF_AFTER_MS` / `_GPS_INTERVAL_MS` | `300000 ms` / `30000 ms` | Screen-off recording on watch GPS with no accepted fix for 5 min requests at least 30 s until a fix or screen-on (No GPS signal saver, default on) | First point after walking back outside can come up to about a minute plus time-to-fix late with the screen off | OnePlus drew ~35 mA searching indoors at 1 s; the saving is not yet measured |
| `RECORDING_WATCH_GPS_STRONG_FIX_MIN_SATELLITES` / `_SPACING_ACCURACY_M` | `25` / `8 m` | A placeholder-accuracy watch-GPS fix (OnePlus 125 m) from at least 25 used satellites uses 8 m instead of the assumed 18 m for the recording point-spacing radius only (`0.35 × accuracy`, hike 2.8 m instead of 6.3 m) | Denser saved track while walking (about every 2 s instead of 4–5 s on the OnePlus at 1 s). Based on two OnePlus rides with a phone reference (median 2.6–2.8 m, 90% within 6.8–9.8 m). 2026-12-13 walk with a phone reference: points saved 1 s apart measured +0.4% distance against the phone (screen-on glances; screen-off 1 s walk not compared) | Keeps the GNSS status callback registered during recording on watch GPS; not measured |
| `AUTO_FUSED_RECOVERY_PROBE_COOLDOWN_MS` | `45000 ms` | Cooldown between periodic recovery probes | Avoids rapid repeated source probes | Reduces battery waste from churn |

## Watch Marker Jump Rule

Source: `app/src/main/java/com/glancemap/glancemapwearos/presentation/features/navigate/motion/MarkerJumpGate.kt`, used by `MarkerMotionController`. It decides only where the position marker, and the map that follows it, are drawn. Recording does not use it.

- Jump test (unchanged): a position is questioned when it is more than `max(24 m, both accuracies + 10 m)` from the last accepted one and the average speed between them exceeds `max(MAX_OUTLIER_SPEED_MPS = 14 m/s, last speed × 2.5 + 5 m/s)`. Positions less than `OUTLIER_MIN_WINDOW_MS = 1 s` apart are not tested.
- Second opinion: a questioned position is not shown but kept as pending. The next one, at least 1 s later, confirms it when the same jump test between the two passes, using the faster of their reported speeds. One wild position, or several that disagree, are never shown. The same position delivered twice does not count.
- `MAX_JUDGING_FIX_AGE_MS = 60 s`: once the last accepted position is this old, two agreeing positions are enough, also in slow traffic. Below it, both must also report at least `MAX_OUTLIER_SPEED_MPS` (14 m/s, 50 km/h), so an agreeing group of wild positions does not move a walker. A pending position of this age no longer confirms either.
- After a confirmed relocation the marker restarts at the new position, as for a first fix: no slide, no correction clamp, and speed and bearing come from the two agreeing positions. It is logged as `reason=relocation`; dropped positions now log `rawSpeed`.
- Context: OnePlus OPWWE251, watch GPS, car journey of 2026-12-25. After a stop, 14 of 14 positions over 43 minutes were rejected (28.6 to 54.6 km, 18 to 21 m/s on average) because only accepted positions moved the reference. In earlier walking and cycling captures the wild jumps were 50 to 211 m within 8 s, some delivered twice. After 60 s a jump is questioned only beyond 840 m.
- Expected effect: in a car or train the marker reaches the real position on the second usable position, normally about 3 s after the first at a 3 s interval. No change to GPS requests. Covered by JVM tests with invented journeys; a real drive still has to confirm it.
- Limits: on a wake where the reported accuracy is above 35 m (always the case for the OnePlus 125 m placeholder), positions are still held for the first 6 s. Positions without a usable speed can confirm a relocation only when they are close together, so a fast journey on such positions can still freeze.

## Companion Live Tracking Refinement

Source: `glancemapcompanionapp/src/main/java/com/glancemap/glancemapcompanionapp/livetracking/LiveTrackingAcquisitionPolicy.kt`.

- `ACCURACY_BURST_TRIGGER_METERS = 50 m`: request refinement for otherwise accepted periodic fixes with reported accuracy of 50 m or worse, when the selected interval is at least 60 seconds and fine location permission is available.
- `ACCURACY_BURST_TARGET_METERS = 25 m`: stop refinement early when an accepted additional fix reaches this target.
- Refinement remains limited to two additional fixes within eight seconds; the selected normal cadence is unchanged.
- Context: Jérôme reported many 95–99 m fixes during a build 2035 walk at a one-minute interval. The former 100 m trigger skipped refinement for these fixes.
- Expected effect: more opportunities to improve uncertain positions, with more frequent temporary GPS acquisition. Accuracy gains and battery cost at the 50 m trigger still need device measurements.
- `HOPELESS_ACCURACY_METERS = 300 m`: fixes at or beyond this are coarse provider estimates. They are always refined, also at intervals under 60 seconds, because they do not prove that GNSS is missing: on a Samsung SM-G973U1 (2026-12-16, 60 s interval, outdoors) 27 periodic fixes were 300 m or worse, and the 4 that were retried all reached 4–11 m within seconds. An earlier version skipped refinement for them, which sent about 360 m points and started false backoffs.
- `POOR_SIGNAL_BACKOFF_STREAK = 3` / `POOR_SIGNAL_BACKOFF_INTERVAL_MS = 5 min`: after three consecutive cycles whose retry also found nothing better than 300 m, the live-tracking fallback request is re-registered at five minutes (never faster than the selected interval). A coarse delivery without a completed retry neither counts nor resets the streak. The first fix with a better or unknown accuracy restores the selected interval, including one found by the retry and one held as a suspect jump. Requests owned by recording or guidance are not changed. The backoff does not start, and ends if active, while recording or guidance requests GPS at least as often as live tracking, or when a slower one has just delivered a fix better than 300 m. That GPS request stays on anyway, and fixes between 50 m and 300 m are too coarse to share, so a backed-off request could leave followers without an update for up to five minutes after the signal returned.
- `REPEATED_COARSE_POSITION_HOLD_MILLIS = 3 min` (`LiveTrackingLocationQualityGate.kt`): a fix of 300 m or worse within 1 m of the last accepted position is the old position with a new time. It is refined but not sent (`repeated_coarse_position`), until 3 minutes have passed since the last accepted fix. The limit keeps points arriving for a user resting without signal, well inside Arkluz's 10 minute minimum no-movement alert.
- Suspect confirmation: a fix whose reported accuracy is at least the distance from the last accepted fix cannot confirm a suspect jump or count towards area confirmation (`uninformative_suspect_confirmation`). The 400 m jump floor is unchanged.
- Context: Arkluz's developer reported (1 min interval) 2–3 km accuracy fixes with about 500 m real error along a cliff, alternating between the cliff top and bottom, and 10 % battery lost in 8 minutes inside a cave with fixes up to 900 m.
- Expected effect: no back-and-forth from coarse fixes, and slower high-accuracy attempts once three retries have failed. Before that a cave costs up to three more eight-second bursts than skipping them did, and one per five minutes afterwards. A real relocation seen only through coarse fixes stays at the last good position until a precise fix arrives. Battery savings are not measured.

## Phone Guidance Fix Age

Source: `glancemapcompanionapp/src/main/java/com/glancemap/glancemapcompanionapp/map/guidance/PhoneGuidanceLocationFreshness.kt`.

- Action limit: `recordingStrictFreshFixMaxAgeMillis`, twice the delivery interval and at least 3 s (6 s at a 3 s interval). Only a fix within it updates progress, gives turn cues or repeats an off-route alert. An off-route alert that falls due while the fix is older waits for the next fresh fix.
- Display limit: `MIN_GUIDANCE_FIX_MAX_AGE_MILLIS = 12 s`, or the action limit when that is longer (delivery intervals above 6 s). Until then guidance keeps the last instruction and distances; after it, guidance reports GPS unavailable.
- Context: on a Samsung SM-G892A (Android 9, 2026-12-10), a 3 s request delivered fixes every 6.6–8.2 s, mostly with 5–20 m accuracy. With one 6 s limit, guidance dropped to unavailable 8 times in about a minute. 12 s covers those gaps with about 4 s to spare.
- Expected effect: no false GPS loss from such gaps; a real loss shows after 12 s instead of 6 s at a 3 s interval. Needs validation on a real outdoor walk. The watch and the recording's terminal refresh keep the shared limit.

## Phone REC/Guidance Minimum Update Interval

Source: `glancemapcompanionapp/src/main/java/com/glancemap/glancemapcompanionapp/map/recording/PhoneLocationSubscription.kt` (`locationMinUpdateMillis`, `recordingAcceptIntervalMillis`).

- Value: the same limit recording uses to keep a fix, the requested interval less 500 ms (4.5 s at 5 s), at least 1 s (was half the interval). Both come from one function so they cannot drift apart; the 500 ms leaves room for fixes that arrive slightly early. Used by the one fused request shared by recording, turn-by-turn guidance and live tracking reuse; a faster guidance request lowers the request interval and so the minimum. The recording acceptance limit itself (interval less 500 ms, at least 850 ms) is unchanged.
- Context: on a Samsung SM-G892A (Android 9, 2026-12-11, bike, screen off, 5 s interval), the provider sent an extra fix about 2.9 s after almost every kept point. Recording rejects fixes less than the interval minus 500 ms after its last point, and the next fix then came about 10 s after the last kept one (in 6 of the 8 cases with a measured gap; 21 s and 8 s in the others). 12 of 35 riding gaps were 10 s or longer and the average was 7.1 s instead of 5 s.
- Expected effect: no early fixes for recording to throw away, so screen-off points close to the set interval. Not a battery claim. Needs validation on a real outdoor ride with the screen off (check `fix_summary` early-fix fields and point gaps).

## Change Template

When adjusting a threshold, add this block to PR description:

```text
Threshold changed:
- Name:
- Old -> New:
- Why:
- Expected accuracy impact:
- Expected battery impact:
- Validation:
```
