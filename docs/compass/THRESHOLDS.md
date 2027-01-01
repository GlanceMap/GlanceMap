# Compass Threshold Rationale

This file documents intent for important compass constants.

Source constants file:

- `app/src/main/java/com/glancemap/glancemapwearos/domain/sensors/CompassAlgorithms.kt`
- `app/src/main/java/com/glancemap/glancemapwearos/domain/sensors/FusedOrientationProviderAdapter.kt`
- `app/src/main/java/com/glancemap/glancemapwearos/domain/sensors/SensorManagerOrientationProvider.kt`
- `app/src/main/java/com/glancemap/glancemapwearos/presentation/features/navigate/effects/NavigateCompassEffects.kt`
- `app/src/main/java/com/glancemap/glancemapwearos/presentation/features/navigate/effects/NavigateEffects.kt`
- `app/src/main/java/com/glancemap/glancemapwearos/presentation/features/navigate/NavigateMagneticMotionFallback.kt`

## How To Use This File

- When you change a threshold, update the matching row.
- Include expected effect on both heading quality and battery.
- Reference measurement context (device model, environment, movement pattern).

## Key Thresholds

| Constant | Current value | Purpose | Heading impact | Battery impact |
|---|---:|---|---|---|
| `MODERATE_TURN_RATE_DEG_PER_SEC` | `20 deg/s` | Detect moderate turn behavior | Improves follow responsiveness in turns | More processing during motion |
| `FAST_TURN_RATE_DEG_PER_SEC` | `68 deg/s` | Detect fast turn behavior | Allows faster heading catch-up | More processing during sharp movement |
| `HEADING_RELOCK_WINDOW_MS` | `900 ms` | Grace window after sensor re-register | Reduces restart flip/jump artifacts | Neutral |
| `SENSOR_HEADING_LARGE_JUMP_REJECT_DEG` | `75 deg` | Reject implausible one-shot heading jumps | Reduces sudden heading spikes | Neutral |
| `HEADING_LARGE_JUMP_CONFIRM_WINDOW_MS` | `600 ms` | Confirm large jump with second coherent sample | Balances jump rejection vs recovery speed | Neutral |
| `HEADING_LARGE_JUMP_CONFIRM_MAX_DELTA_DEG` | `36 deg` | Bound the confirming sample's movement | Rejects unrelated follow-up jumps | Neutral |
| `HEADING_NOISE_GOOD_DEG` | `3.0 deg` | High-quality noise bound | Stable heading confidence | Neutral |
| `HEADING_NOISE_IMPROVING_DEG` | `5.4 deg` | Medium-quality noise bound | Avoids over-reporting high confidence | Neutral |
| `HEADING_NOISE_POOR_DEG` | `8.8 deg` | Low-quality noise bound | Flags unstable heading sooner | Neutral |
| `FUSED_ORIENTATION_HIGH_POWER_SAMPLING_MICROS` | `20000 us` (`50 Hz`) | Interactive Google fused request rate | Preserves bounded responsiveness during movement | Higher callback rate is coalesced before normal publication |
| `FUSED_ORIENTATION_LOW_POWER_SAMPLING_MICROS` | `200000 us` (`5 Hz`) | Ambient and other low-power request rate | Retains a warm heading during the short ambient grace | Reduces ambient sensor cost |
| `FUSED_NORMAL_PUBLISH_MIN_INTERVAL_MS` | `40 ms` (`25 Hz`) | Coalesce normal Google fused publication | Keeps ordinary updates responsive without publishing every callback | Reduces UI-state churn |
| `FUSED_ACTIVE_TURN_PUBLISH_MIN_INTERVAL_MS` | `16 ms` (`~50 Hz`) | Preserve publication cadence during an active turn | Reduces visible turn lag within the bounded callback rate | Briefly increases UI-state updates during turns |
| `FUSED_LOW_POWER_PUBLISH_MIN_INTERVAL_MS` | `180 ms` | Coalesce low-power Google fused publication | Retains continuity without normal-rate work | Reduces ambient processing |
| `FUSED_ACTIVE_TURN_MIN_STEP_DEG` | `0.4 deg` | Require a meaningful step before entering active-turn publication | Avoids treating sensor noise as motion | Neutral |
| `FUSED_ACTIVE_TURN_ENTER_RATE_DEG_PER_SEC` | `30 deg/s` | Enter active-turn publication for sustained movement | Improves responsiveness during genuine turns | Briefly increases publication work |
| `FAST_TURN_MIN_RATE_DEG_PER_SEC` | `55 deg/s` | Enable faster visual convergence during an active turn | Reduces double-smoothing lag on full turns | Briefly increases interpolation work, within the existing render cap |
| `MAP_ROTATION_MIN_APPLY_INTERVAL_MS` | `33 ms` | Cap Mapsforge map rotation at 30 Hz | Preserves smooth rotation without redundant map work | Reduces redraw cost |
| `GOOGLE_FUSED_TRANSIENT_STOP_GRACE_MS` | `2500 ms` | Keep Google fused warm briefly after entering ambient | Improves quick wake continuity | Low-power mode is applied immediately, then the provider stops |
| `FUSED_UNUSABLE_HEADING_FALLBACK_MIN_SAMPLES` | `5 samples` | Require repeated unusable Google fused uncertainty before fallback | Avoids publishing streams that report `180 deg` heading uncertainty | May keep SensorManager fallback active when Google fused is unusable |
| `FUSED_UNUSABLE_HEADING_FALLBACK_MIN_DURATION_MS` | `1200 ms` | Require unusable Google fused state to persist before fallback | Filters startup blips while catching sustained bad fused streams on SM-L505F | Neutral unless fallback stays active |
| `SENSOR_HEADING_SAMPLE_STALE_MS` | `1500 ms` | Mark SensorManager output stale when its source measurement is too old | Prevents silent fallback output from driving map rotation | Negligible polling cost |
| `SENSOR_HEADING_FRESHNESS_POLL_MS` | `250 ms` | Poll active fallback freshness between sensor callbacks | Bounds stale-state detection latency without waiting for another event | Small fixed coroutine wakeup while active |
| `COMPASS_DEEP_TRACE_DECISION_EVENT_CAPACITY` | `2048 events` | Bound ordered provider/integrity/render diagnostics retained per trace session | Preserves recent causal evidence without unbounded memory growth | Memory use is capped and trace is opt-in |
| `MOTION_REFERENCE_LINE_CAPACITY` | `300 lines` | Bound the gyroscope comparison kept per trace session, about 5 minutes of active compass | None, diagnostics only | Memory use is capped and trace is opt-in |
| `sustainedTurnMinimumDeg` | `20 deg` | Coherent turn, of both provider and relative witness, that corroborates a held jump when single steps are below 1 deg | Releases a held jump on a slow turn; small arm movement does not | Neutral |
| `sustainedTurnToleranceDeg` | `12 deg` | Maximum difference between both turns before the measurement restarts | Prevents a frozen or drifting provider from corroborating itself | Neutral |
| `MAG_FIELD_MIN_VALID_UT` | `15 uT` | Lower bound for plausible magnetic field | Detects abnormal environment | Neutral |
| `MAG_FIELD_MAX_VALID_UT` | `85 uT` | Upper bound for plausible magnetic field | Detects interference/saturation | Neutral |
| `MAG_FIELD_SPIKE_THRESHOLD_UT` | `18 uT` | Spike detector for sudden interference | Captures abrupt disturbances | Neutral |
| `MAG_INTERFERENCE_HOLD_MS` | `3000 ms` | Hold interference state after trigger | Avoids rapid quality flapping | Neutral |

## Temporary magnetic motion controls

These initial UX/drift controls require watch validation; they do not change absolute integrity
thresholds or the sensor request rates. Tune cone disappearance from field captures, not ordinary
Google heading uncertainty (which often stays weak even when the map follows correctly).

| Constant | Initial value | Purpose |
|---|---:|---|
| `magneticHardMinimumUt` / `magneticHardMaximumUt` | `10 / 120 uT` | Existing engine bounds; current field outside these limits also starts navigation motion backup after wake has settled |
| `MAGNETIC_CONE_HIDE_DELAY_MS` | `500 ms` | With an accepted absolute anchor, hide after a sustained hold; a disturbed cold start hides immediately |
| `MAGNETIC_MOTION_RECOVERY_HOLD_MS` | `1000 ms` | Require stable released absolute tracking in the same interactive session; later wakes reuse wake-gate validation |
| `MAGNETIC_MOTION_SAMPLE_FRESHNESS_MS` | `300 ms` | Reject sensor silence and missed relative intervals |
| `MAGNETIC_MOTION_MAX_DURATION_MS` | `60000 ms` | Stop relative drift without absolute recovery; expiry does not hide the cone or renew on wake |
| `MAGNETIC_MOTION_RECOVERY_MAX_STEP_DEG` | `4 deg` | Cap visible reconnection steps |
| `MAGNETIC_CONE_RESTORE_DELTA_DEG` | `5 deg` | Restore the cone only near the recovered heading |

## Turn playback

These values only decide how a turn is drawn. They were chosen by replaying 14 turns recorded on the OPWWE251.

| Constant | Value | Purpose |
|---|---:|---|
| `CompassHeadingTrail.MAX_SAMPLES` | `8` | Samples kept for drawing and for the mean sensor delay |
| `CompassHeadingTrail.MAX_GAP_MS` | `45 ms` | A longer gap between samples starts a new trail |
| `DELAY_MARGIN_MS` | `20 ms` | Added to the mean sensor delay; 10 ms was less even, 30 ms put the map further behind |
| `DELAY_APPROACH` | `2 %` per frame | Follow a changed sensor delay without a visible step |
| `MAX_AHEAD_MS` | `10 ms` | How long a late sample is bridged at the last speed |
| `MAX_SAMPLE_AGE_MS` | `100 ms` | Older samples end the playback |
| `TIME_CONSTANT_MS` | `16 ms` | Easing towards the played back heading; step caps stay as they are |

## Calibration hint

These values decide only when the hint and its result appear. They never affect the heading. The rule gave one hint
and one success in each of the three captures that contain the sensor's accuracy.

| Constant | Value | Purpose |
|---|---:|---|
| `MAX_EARTH_FIELD_UT` | `120 uT` | With accuracy 0, a stronger field means uncalibrated; same value as `magneticHardMaximumUt` |
| `UNCALIBRATED_HOLD_MS` | `3000 ms` | Ignore short glitches after a sensor start |
| `CALIBRATED_HOLD_MS` | `1000 ms` | Accuracy 2 or 3 must last before success is shown |
| `HINT_INTERVAL_MS` | `24 h` | At most one hint a day |
| `MAP_ON_TOP_HOLD_MS` | `2000 ms` | No pop-up may cover the map for this long before the hint opens |
| `CALIBRATION_MOVE_MS` | `10000 ms` | Countdown for the movement; a later success still counts while the dialog is open |
| `SUCCESS_VISIBLE_MS` | `10000 ms` | The green result closes by itself after this long without a tap on Done |
| `SETTINGS_MINIMUM_MOVE_MS` | `6000 ms` | Shortest movement when opened from the settings |

## Change Template

When adjusting a threshold, add this block to PR description:

```text
Threshold changed:
- Name:
- Old -> New:
- Why:
- Expected heading impact:
- Expected battery impact:
- Validation:
```
