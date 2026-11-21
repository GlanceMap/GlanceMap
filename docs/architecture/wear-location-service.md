# Wear Location Service Architecture

This document describes the watch location stack in `:app`.

## Scope

Main service:

- `app/src/main/java/com/glancemap/glancemapwearos/core/service/location/service/LocationService.kt`

The service is responsible for:

- lifecycle-aware location updates,
- foreground pinning (`keep app open`),
- immediate high-accuracy bursts,
- battery-aware request reconfiguration.

## Split Components

The service package is intentionally split into focused helpers:

- `LocationRequestCoordinator.kt`
  - Computes and applies update requests.
  - Handles no-permission/no-request transitions.

- `ImmediateLocationCoordinator.kt`
  - Manages immediate high-accuracy burst lifecycle and `getCurrentLocation`.

- `LocationCallbackProcessor.kt`
  - Processes callback batches and candidate acceptance path.

- `SelfHealFailoverCoordinator.kt`
  - Handles self-heal and auto-fused failover state machine.

- `LocationServiceTelemetry.kt`
  - Owns debug counters, summary windows, and telemetry log formatting.

## Runtime Flow

1. `LocationService` observes settings and bind state.
2. `LocationRequestCoordinator` resolves desired request config.
3. Service applies request config through selected gateway (`fused` or `watch GPS`).
4. On each accepted fix:
   - activity state may transition,
   - telemetry counters update,
   - downstream UI-facing state (`currentLocation`) is emitted.
5. Foreground pinning toggles notification behavior via `LocationNotificationFactory`.

## Recording and guidance protection

`locationKeepAliveNotificationMode` keeps the location foreground service active for recording,
recording auto-pause GPS monitoring, combined recording/guidance, and standalone guidance
whenever tracking and the existing interactive/background GPS demand permit location work.
This session protection is independent of the manual **Stay** preference. Turning Stay off
cannot demote a location service that an active session still needs. Ending or manually
pausing a session restores the usual policy unless another session still requires GPS;
the saved Stay preference is never changed.

Stay defaults to on when no preference is stored; explicit saved choices remain in effect.
On a fresh installation, first-run setup temporarily switches Stay off while requesting location
and notification permissions, including when location is declined. It enables Stay when notifications
are available and the service start request succeeds, even if location is denied and GPS remains off.
Notification denial, dismissal or a failed service start leaves Stay off; the user can enable it
later. The setup suppresses the update changelog on first install, presents one map-download
invitation, and holds the ordinary missing-map prompt until setup finishes. Existing
installations keep their saved preference and update prompt. Stay does not force the screen on.

The existing location notification provides that foreground protection. No screen-on flag,
partial wake lock, location interval or GPS acceptance threshold is changed by this policy.
In the OnePlus OPWWE251 evening test on 2026-10-25, Stay was disabled before 72.519-second
and 51.400-second stored-point gaps. Reconnection overlapped those gaps, so foreground
retention fixes a demonstrated policy defect without proving it is their sole cause.
A comparable screen-off recording with Stay off remains required for physical validation.

## Recording source handover

Auto mode falls back from fused location to watch GPS when the nearby phone is
reported disconnected, and returns when it is reported connected again. The phone link
is polled (`NodeClient.connectedNodes`), not pushed, so a silent drop such as Bluetooth
turned off is noticed only at the next check. Switching backends removes the old
request before the new one delivers, so every switch loses fixes until the new backend's
first fix. In the OnePlus OPWWE251 evening capture on 2026-10-25, the disconnect was
noticed 13 s after the Data Layer peer dropped, and watch GPS delivered 28 ms after the
switch; in between, fused location reported the watch's fixed 125 m value and those fixes
were dropped by the 50 m fused acceptance limit. The 72.5 s gap overlapping the reconnect
was mostly silence before and after the switch with the screen off and Stay off (34 s
on watch GPS, then 39 s on fused until the screen woke), not the switch itself.

## Watch-chip placeholder accuracy

Some watch GNSS chips report one fixed horizontal accuracy instead of a measurement
(OnePlus OPWWE251: 125 m, with 250 m vertical and 25 m/s speed placeholders). The known
125 m ± 3 m value is recognised immediately. Because another brand may use a different
number, `WatchGpsConstantAccuracy` also learns a value from raw direct watch-GPS (`gps`
provider) fixes, before any acceptance filter: at least 5 consecutive fixes with the same
accuracy (±0.05 m), at least 50 m, spread over at least 20 s. The learned value lasts for the
process lifetime. Fused fixes are not learned from, because a coarse network fix can repeat
while standing still indoors. A recognised placeholder is:

- accepted from watch GPS, and from fused location while the phone is not confirmed
  connected, up to 250 m instead of the 130 m / 50 m limits;
- excluded from the degraded-watch-GPS streak, and filtered by recording with the assumed
  18 m accuracy (`suspect_constant_watch_gps` in GPX);
- a trigger, when it arrives through fused location while the phone still reads connected,
  for an immediate phone-link check (at most every 3 s). Fused location falls back to the
  watch chip when the phone is gone, so this usually precedes the switch to watch GPS. In the
  2026-11-09 capture, such a fix arrived 9 s after Bluetooth was turned off and was dropped
  while the cached state still read connected.

Learning has only been checked against the OnePlus 125 m behaviour; no other brand's
watch-GPS data is available yet.

During an active recording (including automatic pause), the phone link is rechecked
every 10 s instead of 30 s, so a silent disconnect fails over to watch GPS sooner; the
screen-off monitor still runs every 15 s. In the 2026-11-09 capture the switch came 10 s
after Bluetooth was turned off. A phone reconnect returns to fused location at the next
check, for battery life and accuracy, as outside recordings; with Watch GPS only enabled
the phone is never used. The extra checks' battery cost has not been measured.

## Recording start with Battery Saver

Some watches stop GPS while the screen is off when Battery Saver is on. After the existing
sensor and GPS start checks, REC asks once ("Battery Saver on": Start anyway / Cancel)
when `PowerManager.isPowerSaveMode` is true; an unknown state does not block REC. The
choice is not remembered, and `recordingPowerSaveModeAtStart` still records the state in
the GPX. Which watches actually stop GPS in this mode has not been measured.

## Recording GNSS evidence

`GnssDiagnosticsCoordinator` registers its `GnssStatus` callback only while full diagnostics
capture is on, and only while the source is watch GPS (auto-fused keeps it off). The service
then attaches the latest used-satellite count and mean C/N0 to an accepted `gps`-provider fix
when the status report is within 3 s of the fix time, and a recording stores them per point.
Without diagnostics capture no callback is registered and points carry no GNSS values, so
normal recordings have no added GNSS-status cost.

## GPS chip test

Some watch GNSS chips duty-cycle: past a certain requested interval they sleep between fixes
instead of tracking continuously. The OnePlus OPWWE251 stayed awake at 10 s (satellite status
about every second, 36–50 satellites used) but at 20 s went quiet for about 37 s between short
bursts, delivered fixes about every 40 s and used only 9–17 satellites (2026-11-20 capture).
Intervals near the sleep point therefore cost accuracy without a clear battery gain.

**Debugging → GPS chip test** (`GpsChipSleepTest`, rules in `GpsChipSleepTestAnalysis`) measures
this per watch. It is diagnostics only: no recording, guidance or navigation interval reads the
result yet, and battery cost is not measured (modes are tuned from separate battery runs).

- Refused while a recording or guidance session exists, so the app's own GPS request does not
  keep the chip awake. Outside those sessions, leaving Navigate already removes the app's request.
  Another app holding GPS would still mask sleep.
- Runs only with the Debugging screen in front: the screen is kept on, and leaving the screen or
  the screen turning off stops the test, because background location limits would distort it.
- Warm-up at 1 s until at least 5 fixes with a median of at least 6 satellites used in the last
  5 status reports (60 s limit, otherwise "retry in open sky"; nothing is stored).
- Probes on the ladder 5, 10, 12, 15, 20, 30 s, starting at 10 s and bisecting between the
  longest interval seen awake and the shortest seen asleep (lower middle candidate; at most four
  probes). Each probe watches `max(4 × interval, 30 s)`, so a chip that delivers only every second
  cycle still shows two fixes.
- A probe is **asleep** when satellite status goes quiet for at least `max(interval / 2, 5 s)`
  (window edges included), or the median spacing between fix times reaches 1.5 × interval;
  **unknown** with fewer than 2 status reports and fewer than 2 fixes, which ends the test
  without a result.
- Each probe also logs the delivered fix spacing and the satellites used at each fix: the most
  used in status reports up to 3 s before it, because a waking chip reports 0 used while it
  reacquires.
- The first sleeping interval is then probed again with a 1 s minimum update interval
  (`variant=min_update_1s`, logged only). Fixes arriving closer together then means Android's
  delivery rules stretched the spacing; unchanged spacing means the chip's own wake schedule.
- Batching check (Android 12+): 1 s fixes with a 30 s maximum delivery delay for 40 s. Five or
  more fixes in one callback means batching works; at least 10 single-fix callbacks means it
  does not. This runs with the screen on, so a watch that batches only while the processor
  sleeps can report "no batching".
- The result (longest awake interval, shortest sleeping interval, delivered fix spacing there,
  batching verdict, time) is stored on the watch and shown on the chip; `GpsChipTest` lines
  record each probe in diagnostics. A run takes about 4–5 minutes.

OnePlus OPWWE251, two runs on 2026-11-21 with the earlier ladder (no 12 s rung): awake at 10 s
(no status gap over 1.3 s, fixes every 9–10 s), asleep at 15 s and 20 s, no batching with the
screen on. Asleep, the chip was off for 26 s and 35 s with on-periods of about 4.5 s (hot starts
of 3.2–4.6 s), and delivered fixes about every 31 s and 39 s, about twice the requested interval,
from 14–15 satellites instead of 28–40. Both runs matched to within milliseconds. Android's GNSS
layer is believed to switch the chip off between fixes above 10 s, which matches the observed
point; this has not been checked in the OnePlus build. Whether the doubling comes from delivery
rules or the chip's schedule is what the `min_update_1s` probe checks.

## Global diagnostics capture

The application scope observes the persisted capture enable/mode and owns the global DebugTelemetry
buffer. FULL capture works for downloads and settings without creating or binding LocationService;
BATTERY mode and disabled capture do not enable that event buffer. Export freezes the buffer until
the persisted disabled setting arrives, then a later capture can start independently of GPS.
LocationService still owns its location-specific diagnostics, counters and energy sampling, but
cannot enable or disable the global buffer when its lifecycle or settings collector changes.

## Contributor Rules

- Keep `LocationService.kt` orchestration-focused.
- Add request-application behavior to `LocationRequestCoordinator.kt`.
- Add immediate burst behavior to `ImmediateLocationCoordinator.kt`.
- Add callback acceptance behavior to `LocationCallbackProcessor.kt`.
- Add failover/self-heal behavior to `SelfHealFailoverCoordinator.kt`.
- Add debug counters/log shaping to `LocationServiceTelemetry.kt`.

## Additional Contributor Docs

- `docs/location/ARCHITECTURE.md`
- `docs/location/CONTRIBUTING.md`
- `docs/location/THRESHOLDS.md`
