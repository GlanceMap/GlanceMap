# GPS Profiles Tuned To The Watch Chip (Design)

Status: proposal, 2026-11-20. Nothing here is implemented except the diagnostics-only
GPS chip test (`docs/architecture/wear-location-service.md`, "GPS chip test"). Numbers marked
*placeholder* are to be set from the team's battery runs and chip-test results.

## Problem

- Some watch GNSS chips duty-cycle past a requested interval. The OnePlus OPWWE251 stayed awake
  at 10 s but slept between fixes at 20 s: about 37 s without satellite status, fixes about every
  40 s, and 9–17 satellites used instead of 36–50. Intervals near that point lose accuracy for an
  unclear battery gain, and the point differs between watches.
- REC and TBT need different things from GPS:
  - REC with the screen off needs many points but no live delivery: nobody looks at the track
    until later.
  - TBT needs live delivery near turns, not many points: an alert is only useful if the fix
    arrives now. Batching near a turn makes alerts late.
- Some users want TBT for its route and progress features without paying for extra GPS
  (the guidance itself, without screen-off alerts).
- Screen-off batching today applies only to fused location (`resolveMaxUpdateDelayMs`:
  REC `min(interval × 5, 15 s)`, TBT `interval × 2` when the TBT batching setting is on);
  watch GPS is never batched.

## Goals

- One easy choice for most users, explained by what it costs.
- One separate TBT choice, including "no extra GPS".
- Full control in Advanced, with honest warnings instead of blocks.
- Profiles use each watch's own sleep point and batching ability when known; unchanged
  behaviour when not.

## Non-goals

- Measuring battery in the user-facing test (the team's battery runs set the profiles).
- Changing smoothing, acceptance thresholds, auto-pause, or source selection.
- Batching during guidance near turns, while auto-paused, or with the screen on.

## Inputs

From the GPS chip test (stored per watch):

- `awakeUpTo`: longest tested interval at which the chip stayed awake (for example 10 s).
- `sleepsFrom`: shortest tested interval at which it slept (for example 20 s), or none.
- `batching`: batched, not batched, or unknown.

No result means: use today's values everywhere and offer the check.

## Level 1: GPS profile (main GPS screen)

The existing profile picker (Best trace, Balanced, Long battery, Custom) keeps its place and
names. With a chip result its summary says "Tuned for this watch"; without one, the GPS screen
shows a "Run GPS check to tune" row.

| Profile | REC screen on | REC screen off | Idea |
|---|---|---|---|
| Best trace | 1 s | 1 s, batched if the watch batches | Densest track |
| Balanced (default) | today's activity default (hike 3 s, bike 1 s) | 2 s *placeholder* batched if the watch batches; otherwise `awakeUpTo` live | Stay where the chip is awake |
| Long battery | today's default | 2–3 × `sleepsFrom` *placeholder*, live | Past the sleep point, where saving is real |

Rules:

- Never pick an interval between `awakeUpTo` and about 2 × `sleepsFrom` (the sleep zone)
  automatically.
- REC batch delay: up to 60 s *placeholder* with the screen off; 0 with the screen on, during
  guidance near a turn, while auto-paused, and during the first fix after a source switch.
- Fused (phone) location keeps its current batching rule until measured separately.

## Level 2: TBT GPS mode (TBT settings)

Separate from the profile because TBT's needs differ.

| Mode | Screen off | Screen on | Alerts with screen off |
|---|---|---|---|
| Alerts (default) | Today's adaptive cadence by time to the next alert (`TurnByTurnAdaptiveGpsInterval`); far from a turn it may follow the REC cadence or batch; inside the approach window delivery is always live | Today's TBT screen-on timing | Yes |
| No extra GPS | TBT requests no GPS of its own; it uses what REC or the map already requests | Normal map GPS | Only if REC GPS happens to deliver in time; not promised |
| Custom | Fixed seconds from Advanced | From Advanced | Depends on timing |

"No extra GPS" is today's combination of both TBT rows set to Off, made into one named option
with one clear warning: "Screen-off turn alerts won't work". Route, progress and the other TBT
features stay.

REC + TBT together: the shorter interval wins (as today). Inside the TBT approach window
delivery is live even if REC would batch; outside it the REC batching applies.

## Level 3: Advanced (experts)

Keeps today's four timing rows (REC and TBT, screen on and off) and adds:

- **Delivery** on the two screen-off rows: Live, or Batched every N s. Shown only when the chip
  test found batching works. The TBT row reads "Batched (alerts late)".
- **Sleep-zone hint**: when a chosen interval falls in this watch's sleep zone, the row shows
  "GPS sleeps at this timing: less accurate, little battery saved". It is a hint, not a block.
- **GPS check** row (moved from Debugging once validated): last result, date, and run again.

Choosing any Advanced value switches the profile to Custom, as today.

## Decisions taken

- No 1 s precision in the chip test: modes avoid the sleep zone, so about 5 s steps (with
  optional refinement between the last awake and first asleep probe) are enough.
- TBT "near a turn" reuses the existing time-to-alert windows rather than a new distance rule.
- The chip test probes may stay screen-on if the OnePlus run reproduces the known 10 s / 20 s
  behaviour; the batching check moves to a screen-off run inside `LocationService`, because
  batching mostly matters while the processor sleeps.

## Open questions

- Does "No extra GPS" keep screen-on TBT updates from normal map GPS? Proposed: yes.
- Placeholder values: REC screen-off batch delay, Balanced screen-off sampling, Long battery
  multiplier. Set from battery runs (test B, about 1 h each) per profile.
- What to do when the chip never slept up to 30 s: treat `sleepsFrom` as unknown and keep
  today's Long battery values.
- Whether fused location should also adopt longer screen-off batching for REC.

## Validation plan

1. OnePlus chip test outdoors, twice: expect awake at 10 s, asleep at 20 s (15 s decides the
   point); record the batching verdict.
2. Screen-off batching check inside `LocationService` on the OnePlus.
3. Battery runs per profile with comparable routes and conditions; before/after evidence for
   any battery claim (see `docs/location/CONTRIBUTING.md`).
4. Recording comparison against a phone reference at each profile (distance, deviation, gaps),
   as in the November field tests.
5. TBT alert timing with screen off in Alerts mode, and the warning path in No extra GPS mode.
