# Recording sensor freshness

Android recording sensors currently register from the activity-root
`RecordingSensorBridge` composition, above navigation destinations. Ordinary
Activity pause and display state do not gate this effect. Composition disposal,
manual/automatic recording pause, save completion, source/configuration changes
and permission changes can dispose/recreate it. This is not service ownership:
Activity destruction during an active recording remains a lifecycle limitation.

The shared listener uses `RecordingSensorThread`; metrics post to the main
Handler and go directly to the application-container recording ViewModel.
Pressure also feeds the synchronized hybrid elevation engine on the sensor
thread using measurement time. Neither path needs a visible recording dashboard.

Heart rate is on-change. A first valid BPM after a published no-reading must
bypass ordinary coalescing: waiting for another event can lose the only valid
transition. Normal publications stay at 1 Hz, or 250 ms for changes of at least
5 BPM. Invalid readings do not refresh the last-valid timestamp. The recording
snapshot expires optional metrics after 15 seconds; cached live fields may
still retain their last value. Silence alone cannot distinguish unchanged HR,
invalid readings, delayed delivery or sensor loss.

The step counter produces a session total relative to its cumulative baseline.
Counter-derived cadence takes priority for the existing 15-second freshness
window. Detector cadence is a fallback and never renews the counter timestamp;
a delayed detector measurement older than the counter cannot overwrite it.
Only a detector payload of exactly one contributes to the 30-second window.
Counter/detector derivation and freshness use monotonic source measurement time,
converted to wall time for recording snapshots. Missing/future timestamps and
invalid counter values cannot refresh a reading. Duplicate/out-of-order source
times cannot advance cadence state.

Counter cadence accumulates cumulative-step changes over at least five seconds of source
measurement time. Shorter updates retain the window's step baseline instead of dividing a
burst by a tiny adjacent-event interval. Estimates above 300 spm are withheld while the
window continues accumulating real elapsed time; the session's cumulative steps remain
available. A five-second-or-longer observation with unchanged steps rebases the window
without publishing fresh cadence, and a counter decrease rebases cadence independently
of session step accounting. Sparse updates still use their actual measurement interval.
The newest source timestamp is tracked separately from the window anchor, so delayed or
duplicate measurements cannot replace the accumulated window. Only a newly accepted rate
updates counter cadence priority/freshness; no timer manufactures readings during silence.

These bounds address the OnePlus OPWWE251 evening capture on 2026-10-25, which exported
2,667/3,333 spm despite publishing no detector cadence. Five seconds reduces short-update
timing sensitivity and may delay the initial estimate or a cadence change by that window;
300 spm is a conservative rejection ceiling, not a clipped substitute reading. The raw
measurement pairs at those spikes were not logged, so an identical physical walk is still
needed to establish device behavior. This does not claim to fix screen-off callback loss.

Legacy `TraceRecording` counters have different meanings:

| Counter | Meaning |
| --- | --- |
| `heartRateSensorEvents` | Raw watch HR callbacks, including invalid/coalesced, observed at the next HR publication; Bluetooth counts timestamp advances |
| `stepSensorEvents` | Published step timestamp advances, not number of steps or detector callbacks |
| `cadenceSensorEvents` | Published cadence timestamp advances from either derivation |
| `pressureSensorEvents` | Valid pressure callbacks observed at the next pressure publication |

`TraceRecordingSensors event=pipeline` adds bounded, per-registration, per-source
diagnostics. `callbacks`, `usable`, `invalid`, `coalesced` and `published` count
different stages. `usable` means the existing processing path accepted the
callback (including the detector's unit-value filter), not that the measurement is fresh
or the hardware accuracy is reliable. Raw values
and accuracy are diagnostic context, not a new validation policy.
Source/callback ages, publication age and callback-to-publication delay separate
delayed delivery from delayed main-thread publication. Maximum source delivery
age and publication delay are retained per registration so a later timely event
cannot erase earlier delay evidence. Elapsed time minus uptime growth measures suspend
time between callbacks; it does not prove why a particular sensor was silent.
Snapshots use the existing 60-second status loop and registration/disposal
boundaries. Diagnostic capture disabled means no per-callback diagnostic state
updates. No per-event logging, new polling loop or sensor re-registration is added.

SmartTrack separately represents step/cadence availability and motion.
Unavailable steps do not mean unchanged steps and cannot establish
`STEP_STILLNESS`. Credible GPS outside the existing deadband can release a
point without sensors. Uncertain GPS with unknown sensors still needs coherent
slow-progress confirmation. For example, 1.77 m/s with 2.50 m/s speed uncertainty
fails the existing `max(1.5, speed × 1.25)` credibility test; a held point in that
case is not proof that unknown sensors were treated as stationary.

The OnePlus OPWWE251 capture from 2026-10-24 shows screen-off step/cadence
publication silence while pressure and GPS continue, and sparse HR callbacks.
It does not contain raw HR values or source times, so it cannot establish an
OEM limitation, complete process suspension, or a recent regression. The latent
HR coalescing issue dates to `f052e4e6` (2026-08-12). Physical validation must
compare pipeline snapshots across screen off/on and distinguish raw silence,
invalid values, coalescing, delayed source delivery and main-thread queue delay
before changing lifecycle, foreground-service, wake-lock or freshness policy.
The 2026-10-25 capture narrows this to at least 118 seconds without either raw
step callback while pressure continues. It also contains cumulative-looking
detector payloads, which cannot be counted as one callback per step. Pressure
clock growth does not support sustained AP suspension as the full explanation.

An opt-in `-PrecordingWakeLockExperiment=true` build holds an application-owned
partial lock only while recording is active, unpaused and not saving. It releases
on pause/end and has a 30-minute diagnostic ceiling per active period, without
automatic renewal after expiry. Normal builds default to false. Existing pipeline
snapshots report the build flag and actual `wakeLockHeld` state. This experiment
does not establish battery or hardware improvements without a comparable A/B walk.

The separate [Health Services backend](recording-health-services.md) requests
supported selected watch HR in normal API 30+ builds. Native steps/cadence remain
opt-in. Successfully owned metrics suppress the corresponding raw
sensor path; unsupported, denied or failed metrics retain raw fallback. GPS,
pressure and hybrid elevation keep their existing owners and algorithms.

Platform contracts: [on-change reporting](https://source.android.com/docs/core/interaction/sensors/report-modes),
[sensor types](https://source.android.com/docs/core/interaction/sensors/sensor-types),
[non-wakeup sensors](https://source.android.com/docs/core/interaction/sensors/suspend-mode),
[health foreground services](https://developer.android.com/develop/background-work/services/fgs/service-types#health).


Auto-pause defaults to off when no per-profile or applicable legacy preference is stored.
Saved settings remain in effect. When enabled, automatic-pause confirmation uses consecutive GPS measurement timestamps. A gap
longer than two expected sampling intervals (limited to 15–20 seconds) starts
confirmation again; delivery batches retain their original times. During automatic
pause a separate non-wakeup step-counter listener can confirm a walking restart
from fresh increasing readings. It does not contribute to recorded step totals.
A linked cycling speed/cadence sensor remains connected during bike auto-pause;
only new valid wheel-speed measurements can confirm a restart. Cadence, power,
and sensor silence do not establish that a bicycle stopped. Bluetooth timestamps
are receipt times, so delayed delivery and reconnect behavior still need physical
validation. On resume, external distance is rebased on the next fresh distance
reading so unconfirmed paused movement is not added; this can conservatively omit
some restart distance. No sensor creates GPS coordinates. Recovered GPS candidates
must still pass the existing quality gates and, for sensor-triggered resume, fall
within the sensor confirmation window. Screen-off delivery and battery use must
be measured on actual watches; no wake lock is added.

In code, `RecordingAutoPauseMotionDetector` holds the stop and movement evidence and
the per-profile thresholds, and `RecordingSensorSession` holds the external distance
bases, speed integration and sensor event counts. `TraceRecordingViewModel` still
decides when to pause, resume, replay recovered fixes and restore a draft. Saving the
GPX file is `RecordingGpxSaver`; the ViewModel keeps the save's state transitions.

Historical pressure matching remains a separate concern: replayed GPS fixes do not
have a timestamp-matched pressure history, and the hybrid elevation filter may use
its current pressure state. This change does not modify elevation behavior.

While REC is paused for auto-resume, a fix that reports moving speed (Doppler speed at or above
the resume speed) but is too inaccurate to confirm the restart (above 25 m walking, 30 m cycling)
requests one short high-accuracy burst (`recording_auto_resume_poor_fix`: at most 8 s at 1 Hz,
ending early at 20 m) so a usable fix arrives in seconds instead of at the next sparse paused
update. Position jumps alone never trigger it. At most one burst is requested per pause and at
least 2 minutes separate bursts within a recording, on top of the existing single-active-burst,
2.5 s burst cooldown and 1.5 s request debounce; stop-and-go riding in poor GPS is therefore
bounded to about 30 bursts (4 minutes of 1 Hz GPS) per hour. The burst does not relax any
auto-resume threshold. Its battery cost and restart latency still need a bike test.

Walking auto-pause keeps the existing 45-second confirmation, GPS accuracy and
stationary-radius thresholds. A speed between the stop and resume thresholds
can support an otherwise stationary fix only when valid speed uncertainty
includes the stop threshold. A sustained stationary area is anchored to the
first candidate fix so accepted points cannot move the area along with a slow
walk. A fresh, forward step-counter increase from the same source interrupts the
stop window even after a long quiet period. The increase does not attribute its
cumulative delta to the current time: a delayed hardware report may conservatively
delay a stop. Stale, unavailable, reset or source-changed counts do not prove
either movement or stillness. Cycling's stop logic is unchanged. The cadence and age bounds still reset the window
across missing GPS observations. GPS-only confirmation cannot complete when
regular fix intervals exceed 20 seconds; allowing intentionally sparse fixes
requires a separate evidence policy so a blackout is not mistaken for continuous
motion or stillness. Very slow movement with uncertain GPS and no
fresh steps can still be mistaken for a stop; watch testing is required.

Full diagnostic capture emits bounded `auto_pause_evidence` summaries. They
include the stop decision and reason counts, duration and required duration,
reset/gap/out-of-order counts, GPS source/provider and screen state, fix age,
requested evidence interval and prior-fix gap, speed and speed uncertainty,
raw/effective horizontal accuracy and the active decision thresholds,
distance from the saved point and the maximum distance used by the stationary
anchor check, stationary radius, and step evidence/source/age. Coordinates and raw step totals are not logged by
this summary. Summaries are emitted at most every 30 seconds in steady state,
with resets rate-limited to 10 seconds and confirmation reported immediately;
normal recording thresholds and sampling rates are unchanged. Automatic-pause
step monitoring also logs support/permission and sensor reporting characteristics,
plus callback, pre-registration, invalid-value and last-event age totals when
the listener stops; it does not log raw cumulative step counts.

Recording location decisions and location-setting updates run on the main
recording dispatcher alongside manual pause and sensor state updates. A GPS
point awaiting elevation is discarded if pause, resume, save or session reset
changed the recording generation before its result could be committed.

## Phone heart-rate strap

Phones have no heart-rate sensor, so the companion's only heart-rate source is a Bluetooth
chest strap linked in General settings > Recording settings > Source > External sensors. That section
scans for 10 seconds, lists recognised sensors first and links one strap; devices that advertise no
known service may still be linked, as on the watch. Run pods and cycling sensors are listed but not
linkable on the phone: feeding their cadence, speed or distance into the phone recording would change
its validated distance and cadence calculations. Android 12+ asks for Nearby devices
(`BLUETOOTH_SCAN` with `neverForLocation`, `BLUETOOTH_CONNECT`); Android 8–11 scans with
`ACCESS_FINE_LOCATION` and the install-time `BLUETOOTH`/`BLUETOOTH_ADMIN` permissions, and needs
location turned on to see scan results.

On both apps the scan list keeps the order devices were found in (`ExternalSensorScanList`) and never sorts
by signal strength: advertisements arrive many times a second, so rows would swap under the finger and a tap
would link the neighbouring device. Rows are keyed by address for the same reason.

The GATT client, reconnect policy, connection status and heart-rate/battery decoding are compiled into
both apps from `shared-ble-sensors/src/main/kotlin`, keeping the watch's package. Each app supplies an
`ExternalSensorLogger` for its own diagnostics (`DebugTelemetry` on the watch, `PhoneDebugCapture` on
the phone). Heart-rate sample lines carry only the sample count, never the BPM, because both apps'
diagnostics can be shared.

During a recording a lost sensor is tried again after 2, 5, 10 and 30 seconds, then every minute. That also
holds while Bluetooth is off, so a sensor comes back after aeroplane mode without pausing the recording.
A missing permission or a device without Bluetooth ends the tries.

`PhoneExternalHeartRate` is application-owned and follows the session that `PhoneRecordingService`
publishes. The strap is connected while the session is RECORDING (and while the Source page is open, so
the hiker can see it connect and read its battery) and disconnected on pause, save or Forget, matching
the watch's strap bridge. There is no new foreground-service type: the connection lives in the process
that the location foreground service keeps alive. Readings use their receipt time.

Readings go only to `PhoneRecordingHeartRateTracker`, which uses the shared time-weighted
`RecordingHeartRateStatistics` (moved to `:trailcore`) with the strap as its single source. A pause or
save closes the window at the session's pause time; readings outside RECORDING are ignored; a new
recording starts empty. A recording is identified by its generation and start time, because generations
restart with each recording service while the tracker lives as long as the process. A GPS point carries the latest reading when it is within 15 seconds of the
fix time, otherwise none. The saved summary takes average, maximum and covered seconds from the
tracker and the last point's reading as current heart rate; the live dashboard's Average/Max tiles
read the same figures. Heart rate does not feed calories, distance, elevation, GPS or auto-pause.
The tracker is not part of the recording draft: after the process is killed and the draft restored,
the average restarts from the recovery point, and `heartRateCoveredSeconds` in the GPX shows how much
of the activity it covers. Pairing, live readings, reconnects and screen-off delivery need a real
phone and strap.
