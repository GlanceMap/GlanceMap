# GPS Profiles Tuned To The Watch Chip (Design)

Status: partly built, updated 2026-12-23. Built: Best trace as the default (1 s with the screen on
and off, hike and bike), 1 s with the screen on for Long battery, the end of Balanced with its
settings migration, and everything under "Already built". Not built: Long battery's screen-off
target (still 20 s hike, 10 s bike), any tuning from the chip-test result, the TBT GPS mode names
(Level 2) and the Advanced additions (Level 3). Runs A and B are done; C and D are still to do.
Values marked *(run X)* are set by the battery runs below.

## Problem

- Some watch GNSS chips duty-cycle past a requested interval. The OnePlus OPWWE251 stays awake up
  to 10 s (a fix about every 9 s) and sleeps from 12 s. Asleep it delivers about every second
  requested interval: about 27 s at 12 s, 31 s at 15 s, 39 s at 20 s, from about 12 satellites
  instead of 30. That is the chip's own wake schedule (one fix per wake; unchanged with a 1 s
  minimum update interval), not Android delivery rules. There is no setting between about 9 s and
  about 27 s on that watch, and the point differs between watches.
- Watch GPS on the OnePlus does not batch, with the screen on or off (chip test; screen-off
  check: 149 single fixes in 150 s, each delivered 3–9 ms after measurement). Every 1 s fix wakes
  the processor.
- Phone location (fused) holds fixes only partly or not at all: 1.4–2.0 fixes per delivery on the
  OnePlus in November at 5 s, none on a Samsung SM-L350 walk with the screen off 89% of the time
  (2026-12-05, fix age p90 79 ms with up to 5 s allowed).
- REC and TBT need different things from GPS: REC with the screen off needs points but nobody is
  looking; TBT needs a fix now near a turn.
- Some users want TBT for its route and progress features without paying for extra GPS.

## Goals

- One easy choice for most users, explained by what it gives and costs.
- One separate TBT choice, including "no extra GPS".
- Full control in Advanced, with honest hints instead of blocks.
- Whatever the user looks at (map, REC dashboard) is live and current.
- Settings tuned per watch where it matters; today's values when no chip result exists.

## Non-goals

- Measuring battery in the user-facing check (the battery runs set the profiles).
- Saving fewer points than are measured ("smart recording"): no battery gain, and it would
  break live distance = saved track length (`RecordingCanonicalDistanceTracker`).
- Relying on batching for the profiles: it is absent on OnePlus watch GPS and unreliable on phone
  location so far.

## Principles

- **Screen on is always live at 1 s.** What the user looks at is current; the screen-on cost is
  mostly the screen.
- **Modes describe the result, not the request**: "a point every second", "a point about every
  30 s". The app picks the request for this watch and source.
- **Per-watch tuning** from the stored chip-test result. Without one: today's values and a "Run GPS
  check to tune" row.
- **Battery threshold**: a profile earns its place when it saves a real share of battery for an
  acceptable track cost. About 10% (about 1.5 h on a 14 h recording) is worth having; it is also
  the smallest difference 2 h runs can show on the OnePlus, whose charge counter moves in 1% steps
  (about ±7% per run). Under about 5% is not worth a separate profile.

## Inputs

From the GPS chip test (stored per watch):

- `awakeUpTo`: longest tested interval at which the chip stayed awake (OnePlus: 10 s).
- `sleepsFrom`: shortest tested interval at which it slept (OnePlus: 12 s), or none.
- `sleepFixSpacing`: the spacing actually delivered at `sleepsFrom` (OnePlus: about 27 s at 12 s).
  Not stored when the test saw a weak signal (more than 6 s to fix after waking, or fewer than
  12 satellites).
- `batching`: batched, not batched or unknown, screen on; the screen-off check stores its own.

The chip test does not apply to phone location.

## Shared with the phone app

The profile timings, defaults and point-spacing rule live in the `trailcore` module
(`RecordingSettings.kt`, `RecordingMovementConfidenceGate.kt`, `RecordingFixQualityFilter.kt`), so
the watch and phone recorders use the same values.

- The phone also offers Best trace (default), Long battery and Custom. It re-applies the saved
  profile when settings open and when a recording starts, so a saved Balanced becomes Best trace
  without a stored migration. The watch migrates once (`GpsUsageProfileMigration.kt`); an older
  "screen-off guidance GPS off" choice stays off, as a Custom timing.
- The satellite spacing rule needs a placeholder watch-GPS accuracy, so it never applies to phone
  fixes. The No GPS signal saver, the chip test and the batching check are watch only.
- The battery runs below were made on the OnePlus watch. The phone's cost at 1 s with the screen
  off (previously 10 s hike, 5 s bike) has not been measured.

## Level 1: GPS profile (main GPS screen)

The existing picker keeps its place. With a chip result its summary says "Tuned for this watch".

| Profile | Screen on | REC screen off, watch GPS | REC screen off, phone location | Status |
|---|---|---|---|---|
| **Best trace** | 1 s | 1 s (chip awake) | 1 s | built: default, hike and bike |
| ~~Balanced~~ | 1 s | 10 s | 10 s | dropped: run B (2026-12-13) saved nothing measurable against run A, because the chip stays awake at 10 s |
| **Long battery** | 1 s (built) | target "a point about every 30 s" (or 60 s): requested so the delivered spacing hits the target, 15 s (or about 30 s) on the OnePlus | the target directly (no doubling) | screen on 1 s built; screen off still 20 s hike, 10 s bike until *(run C)* sets the target |

Rules:

- Only Long battery lets the chip sleep; the other profiles stay at or below `awakeUpTo`.
- Long battery picks its request from `sleepFixSpacing` and the target, so a watch that does not
  double gets 30 s when asking for 30 s.
- Today's Long battery hiking value (20 s) gives about 39 s on the OnePlus with fewer satellites;
  it changes to the target above.
- Balanced is dropped: the picker offers Best trace, Long battery and Custom. Built: a one-time
  settings migration (`GpsUsageProfileMigration.kt`, schema 2) moves a saved or inferred
  Balanced or old Best trace (1 s / 3 s) to Best trace, old Long battery (5 s or 3 s screen on)
  to the new Long battery, and keeps Custom timings, writing the old defaults into unset rows
  so the new defaults do not change them.
- Best trace uses 1 s with the screen off: run B showed 10 s costs about the same, so a slower
  default below `sleepsFrom` buys nothing.

## By source (Auto switches within a recording)

- **Watch GPS**: chip-tuned as above; no batching on the OnePlus; point spacing uses the
  satellite count (`docs/architecture/recording-gpx-metadata.md`).
- **Phone location**: same profile numbers; the phone does the GPS work, so the watch's cost is
  low (SM-L350: 14.1 mA overall at 1 s, 32 min, 11% screen on). Avoid 15–20 s here too: the
  Samsung SM-G892A at 20 s gave a median 18 m accuracy and 7 of 16 fixes without speed
  (2026-11-20). The current hold (`min(interval × 5, 15 s)`) stays; a longer hold only if
  *(run D)* shows holding actually happens.
- **Switching mid-recording**: the profile keeps its target ("a point about every 30 s") and the
  other source's request applies.

## Level 2: TBT GPS mode (Guidance settings)

| Mode | Screen off | Screen on | Screen-off alerts |
|---|---|---|---|
| **Alerts** (default) | today's adaptive timing by time to the next alert (`TurnByTurnAdaptiveGpsInterval`; hiking 10/5/3 s, cycling 5/3/1 s), never above `awakeUpTo` | today's TBT screen-on timing | yes, live |
| **No extra GPS** | no TBT request; uses what REC or the map already requests | normal map GPS | not promised |
| **Custom** | fixed seconds from Advanced | from Advanced | depends on timing |

- "No extra GPS" is today's combination of both TBT rows set to Off, made into one named option
  with the warning "Screen-off turn alerts won't work". Route, progress and the other TBT
  features stay.
- On a watch whose `awakeUpTo` is below 10 s, Alerts' longest timing is capped at `awakeUpTo`.
- REC + TBT together: the shorter interval wins (as today).

## Level 3: Advanced

Keeps today's four timing rows (REC and TBT, screen on and off) and adds:

- **Sleep hint**: a value above `awakeUpTo` shows the real result, for example "GPS sleeps at this
  timing: a point about every 31 s, less accurate". A hint, not a block.
- **Screen-off updates** ("Live" or "Every minute · saves battery") only on watches and sources
  where batching was measured to work; hidden for watch GPS on the OnePlus. The word "batched"
  is not shown.
- **GPS check** row (moved from Debugging once validated): last result, date, and run again.

Choosing any Advanced value switches the profile to Custom, as today.

## Already built (apply to every profile)

| Change | Where | State |
|---|---|---|
| GPS chip test and screen-off batching check | `docs/architecture/wear-location-service.md` | committed |
| Jump confirmation beyond 15 s for sparse timings | `docs/location/THRESHOLDS.md` | committed |
| Satellite-aware point spacing (25+ satellites: 8 m instead of 18 m for the spacing radius) | `docs/architecture/recording-gpx-metadata.md` | committed; bike ride: points 1 s apart while moving; walk (2026-12-13, screen-on 1 s sections): +0.4% distance against the phone |
| No GPS signal saver (screen-off watch-GPS REC, 5 min without fix: at least 30 s until a fix or screen on; default on) | `docs/architecture/wear-location-service.md`, "Recording without GPS signal" | committed; indoor and walk-out checks needed |
| Delivery counts in Battery capture (fixes, callbacks, largest batch per minute) | `docs/architecture/wear-location-service.md` | committed |

## Decisions taken

- Screen on is always live at 1 s.
- Profiles do not rely on batching.
- Modes are named and labelled by delivered spacing.
- TBT mode is named "Alerts"; TBT "near a turn" reuses the existing time-to-alert windows.
- No smart recording.
- Balanced (10 s) is dropped: below `sleepsFrom` a slower timing does not save measurable battery
  (run B).
- The chip test probes stay screen-on; the batching check runs screen-off in its own foreground
  location service, separate from `LocationService`.

## Battery runs

Same watch and build, Hike profile, auto-pause off, Use GPS from other apps off, REC screen on
1 s, Battery capture. At least 2 h each (ideally 2.5 h), outdoors and moving, similar start
level, similar number of glances. Record on the phone at the same time in A and C for track
quality. A run that is mostly indoors or under one 1% step on the OnePlus does not count.

| Run | GPS Source | REC screen off | Decides |
|---|---|---|---|
| **A** (done) | Watch Only | 1 s (Advanced) | Best trace cost |
| **B** (done) | Watch Only | 10 s (Balanced) | Balanced dropped: no measurable saving |
| **C** | Watch Only | 15 s (Advanced; about 31 s delivered) | Long battery saving and target; checks sparse jump confirmation |
| **D** | Auto, phone connected | 1 s (Advanced) | Phone-location cost; whether holding works (`screenOffLocationFixCount` against `screenOffLocationCallbackCount`) |
| D2 (only if D is close to A) | Auto, phone connected | 10 s | Whether slower phone-location timing saves anything |
| C30 (optional, 15 min) | Watch Only | 30 s | Whether a "point about every minute" target is real |

**Phone cost of runs D.** Same phone, similar walk, phone screen off, GlanceMap not recording on it, other GPS
apps closed, phone capture with Battery only and Track phone GPS chip
(`docs/architecture/phone-gps-chip-capture.md`). About 2 h each: P0 watch connected but not recording, P1 as run D
(1 s), P2 as run D2 (10 s). P1 and P2 minus P0 is what the watch's requests cost the phone; wakes and active share
show whether a slower watch interval lets the phone's chip sleep.

Results so far (OnePlus OPWWE251 unless noted):

| Date | Setup | Result |
|---|---|---|
| 2026-08-01 | Auto fused, 3 s, 1.2.0 | about 42 mA screen off (estimate) |
| 2026-11-22 | A: watch GPS, 1 s, 2 h | 43.5 mA overall, about 40 mA screen off (±7%) |
| 2026-12-02 | watch GPS, 1 s, mostly indoors without fix | about 35 mA screen off: searching costs about as much as tracking |
| 2026-12-05 | Samsung SM-L350, Auto fused, 1 s, 32 min | 14.1 mA overall (fine-grained counter; one battery sample only) |
| 2026-12-13 | B: watch GPS, 10 s screen off, 94 min, build 1047, 63→51% | 47.8 mA overall, about 38 mA screen off (attribution 73%, low confidence; ±9%). 6.9% screen on against 4.1% in A. No measurable saving against A: at 10 s the chip stays awake (median 40 satellites, about 5 fixes a minute). Track against the phone: 6.61 km against 6.78 km, median 2.5 m off, 90% within 6.1 m, gaps only at stops |

## Open questions

- Does "No extra GPS" keep screen-on TBT updates from normal map GPS? Proposed: yes.
- Long battery target: about 30 s or about 60 s *(run C, C30)*.
- What to do when the chip never slept up to 30 s: treat `sleepsFrom` as unknown and use the
  target directly.
- Samsung SM-L350: the 60 s battery sampler ran once in 32 min, so per-minute counts may be missing
  there; the GPX fix age still shows holding.
- Samsung SM-R950 on watch GPS: first fix after 13 min with 4–6 satellites, then no fixes for
  13 min while walking (2026-12-05); needs that watch's diagnostics.

## Validation plan

1. Battery runs A, B, C, D above; before/after evidence for any battery claim
   (`docs/location/CONTRIBUTING.md`).
2. OnePlus chip test under open sky: awake at 10 s, asleep at 12 s, no weak signal; store the
   delivered spacing.
3. Recording comparison against a phone reference in runs A and C (distance, deviation, gaps,
   point spacing).
4. No GPS signal saver: 1 h indoors against the 35 mA baseline, and time to the first point after
   walking out with the screen off.
5. TBT alert timing with the screen off in Alerts mode, and the warning path in No extra GPS mode.
6. The same chip test and runs on a second brand (Samsung tester).
