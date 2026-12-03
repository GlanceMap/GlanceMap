# GPS Profiles Tuned To The Watch Chip (Design)

Status: proposal, 2026-11-20. Nothing here is implemented except the diagnostics-only
GPS chip test (`docs/architecture/wear-location-service.md`, "GPS chip test"). Numbers marked
*placeholder* are to be set from the battery runs below and the chip-test results.

## Problem

- Some watch GNSS chips duty-cycle past a requested interval. The OnePlus OPWWE251 stayed awake
  at 10 s but slept between fixes at 15 s and 20 s (chip test, 2026-11-21), delivering fixes about
  every 31 s and 39 s. At 20 s in an earlier recording: about 37 s without satellite status, fixes about every
  40 s, and 9–17 satellites used instead of 36–50. Intervals near that point lose accuracy for an
  unclear battery gain (22.5 mA against 27–29 mA screen off, from only 6–13 samples), and the
  point differs between watches.
- REC and TBT need different things from GPS:
  - REC with the screen off needs many points but no live delivery: nobody is looking.
  - TBT needs live delivery near turns: an alert is only useful if the fix arrives now.
- Some users want TBT for its route and progress features without paying for extra GPS.
- Screen-off batching today applies only to fused location (`resolveMaxUpdateDelayMs`:
  REC `min(interval × 5, 15 s)`, TBT `interval × 2` when the TBT batching setting is on);
  watch GPS is never batched.

## Goals

- One easy choice for most users, explained by what it costs.
- One separate TBT choice, including "no extra GPS".
- Full control in Advanced, with honest warnings instead of blocks.
- Whatever the user looks at (map, REC dashboard) is live and current.
- Profiles use each watch's sleep point and batching ability when known; unchanged
  behaviour when not.

## Non-goals

- Measuring battery in the user-facing test (the battery runs set the profiles).
- Changing smoothing, acceptance thresholds, auto-pause, or source selection.
- Saving fewer points than are measured ("smart recording"): no battery gain, and it would
  shorten the saved track and break live distance = saved track length
  (`RecordingCanonicalDistanceTracker`).

## Batching

Batching changes only when the app receives fixes, not how often they are measured.

- Screen on (map or REC dashboard): always live; each fix is delivered when measured. How fresh
  the display is depends only on the screen-on interval.
- Screen off: fixes are still measured at the profile's rate, but handed to the app together, up
  to 60 s *placeholder* apart, so the processor can sleep in between.
- Screen turns on: held fixes are flushed at once, so distance, time and the track are current as
  soon as the screen is lit; delivery then switches to live.
- Never batched: screen on, TBT inside the approach window, auto-pause, the first fix after a
  source switch, and REC while distance or time vibrations are enabled (they would arrive up to
  one batch late).
- Watch GPS batching only on watches where the chip test found it works; otherwise live.

## Inputs

From the GPS chip test (stored per watch):

- `awakeUpTo`: longest tested interval at which the chip stayed awake (for example 10 s).
- `sleepsFrom`: shortest tested interval at which it slept (for example 15 s), or none.
- `sleepFixSpacing`: the spacing actually delivered at `sleepsFrom`. On the OnePlus OPWWE251 a
  sleeping chip delivered about every second requested interval (15 s gave about 31 s), so Long
  battery must be chosen by delivered spacing, not requested interval. It is the chip's own
  schedule (one fix per wake), not Android delivery rules. There is no middle ground: 10 s gives a
  fix about every 9 s, 12 s already about every 30 s. Not stored when the test saw a weak signal.
- `batching`: batched, not batched, or unknown.

No result means: use today's values everywhere and offer the check. The chip test does not apply
to fused (phone) location.

## Level 1: GPS profile (main GPS screen)

The existing picker keeps its place. With a chip result its summary says "Tuned for this watch";
without one, the GPS screen shows a "Run GPS check to tune" row.

| Profile | Chip | REC screen off | REC screen on |
|---|---|---|---|
| Best trace | Always awake | 1 s, batched if the watch batches; otherwise `awakeUpTo` live | 1 s live |
| Balanced (conditional) | Always awake | Same as Best trace | 3 s live *placeholder* (fewer map redraws) |
| Long battery | Allowed to sleep | Requested so the delivered spacing is the target (for example 15 s requested for about 31 s on the OnePlus) *placeholder*, live | Today's default |

Rules:

- 1 s rather than 2 s unless run 2 shows 2 s is cheaper; hiking points 2 s apart add little
  detail, but if they cost the same there is no reason to record less.
- Only Long battery lets the chip sleep. Any request above `awakeUpTo` puts the chip to sleep
  and may stretch delivery (about 2× on the OnePlus), so Long battery picks its request from the
  delivered spacing it wants, and the other profiles stay at or below `awakeUpTo`.
- Balanced exists only if runs 4–6 show it saves at least about 10% of battery against Best
  trace. Otherwise the picker offers the default, Long battery and Custom; the default may be
  renamed (for example "Standard") so it does not read as the expensive choice, and a saved
  Balanced choice migrates to it (with a migration test).

## Phone location (Auto with the phone nearby)

The phone does the GPS work; the watch pays for Bluetooth and processor wake-ups per delivery.

- Same profile intervals as watch GPS, so users see one set of numbers.
- Avoid 15–20 s here too: the Samsung SM-G892A at 20 s gave a median 18 m accuracy and 7 of 16
  fixes without speed (2026-11-20).
- Candidate: lengthen REC screen-off batching from 15 s to 30–60 s, to measure in run 6. The
  phone's own sleep point when serving the watch is not known.

## Level 2: TBT GPS mode (TBT settings)

| Mode | Screen off | Screen on | Screen-off alerts |
|---|---|---|---|
| Alerts (default) | Today's adaptive cadence by time to the next alert (`TurnByTurnAdaptiveGpsInterval`); always live inside the approach window, the app decides elsewhere | Today's TBT screen-on timing | Yes |
| No extra GPS | No TBT request; uses what REC or the map already requests | Normal map GPS | Not promised |
| Custom | Fixed seconds from Advanced | From Advanced | Depends on timing |

- TBT has no delivery setting: Alerts is always live near turns.
- "No extra GPS" is today's combination of both TBT rows set to Off, made into one named option
  with the warning "Screen-off turn alerts won't work". Route, progress and the other TBT
  features stay.
- REC + TBT together: the shorter interval wins (as today); inside the approach window delivery is
  live even when REC would batch.

## Level 3: Advanced (experts)

Keeps today's four timing rows (REC and TBT, screen on and off) and adds:

- **Screen-off updates** on the REC screen-off row only: "Live" or "Every minute · saves battery",
  with the info line "Points are still recorded every second; the watch hands them over
  together." Shown only when batching works on this watch. The word "batched" is not shown.
- **Sleep hint**: when a chosen interval is above `awakeUpTo`, the row shows the real result,
  for example "GPS sleeps at this timing: a point about every 31 s, less accurate". A hint, not
  a block.
- **GPS check** row (moved from Debugging once validated): last result, date, and run again.

Choosing any Advanced value switches the profile to Custom, as today.

## Recording without GPS signal

Implemented separately from the profiles (`docs/architecture/wear-location-service.md`,
"Recording without GPS signal"): a screen-off recording on watch GPS with no fix for 5 minutes
requests at least 30 s until a fix arrives or the screen turns on. It applies to every profile.

## Decisions taken

- Screen on is always live; batching is screen-off only, with a flush on screen on.
- No 1 s precision in the chip test: modes avoid the sleep zone, so about 5 s steps (with
  optional refinement between the last awake and first asleep probe) are enough.
- TBT "near a turn" reuses the existing time-to-alert windows.
- TBT mode is named "Alerts".
- No smart recording.
- The chip test probes may stay screen-on if the OnePlus run reproduces the known 10 s / 20 s
  behaviour; the batching check moves to a screen-off run in its own foreground location service (kept
  separate from `LocationService` so recording and guidance requests are untouched).

## Battery runs

Same watch, similar charge, outdoors, 30–60 min each; record battery % used and mean current
with diagnostics capture on.

| Run | Setup | Answers |
|---|---|---|
| 1 | Screen off, watch GPS, 1 s, batched | Baseline |
| 2 | Screen off, watch GPS, 2 s, batched | Is 2 s cheaper than 1 s? |
| 3 | Screen off, watch GPS, 10 s, live | Does batching make 1 s as cheap as 10 s? |
| 4 | Screen on, map open, 1 s | Map redraw cost |
| 5 | Screen on, map open, 3 s | Against run 4 |
| 6 | Run 1 on phone location, 15 s and 60 s screen-off batch | Phone-location batching (read `screenOffLocationFixCount` against `screenOffLocationCallbackCount`) |

Long battery's multiplier also needs a run past the sleep point (for example 45–60 s) against
run 3, with a phone reference track for accuracy.

## Open questions

- Does "No extra GPS" keep screen-on TBT updates from normal map GPS? Proposed: yes.
- Placeholders: screen-off batch delay, Balanced screen-on interval, Long battery multiplier.
- What to do when the chip never slept up to 30 s: treat `sleepsFrom` as unknown and keep
  today's Long battery values.

## Validation plan

1. OnePlus chip test under open sky (earlier runs were by a window and indoors): expect awake at
   10 s, asleep at 12 s, no weak signal; record the delivered spacing and batching verdict.
2. Screen-off batching check on the OnePlus (Debugging → Screen-off batching check, its own
   foreground service; `docs/architecture/wear-location-service.md`).
3. Battery runs above; before/after evidence for any battery claim
   (`docs/location/CONTRIBUTING.md`).
4. Recording comparison against a phone reference at each profile (distance, deviation, gaps),
   as in the November field tests.
5. Screen-on flush: stats current within a second of raising the wrist after a screen-off batch.
6. TBT alert timing with the screen off in Alerts mode, and the warning path in No extra GPS mode.
