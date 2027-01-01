# Watch capture: wake heading and held jumps

A short watch test for two compass problems. Run it once on a build **without** the fixes and once on
a build **with** them, so the two exports can be compared. It uses only the existing **Compass deep
trace**. Parts A and B take about 10 minutes. Part C is optional.

## What it checks

1. **False first heading.** In captures from April to September, many compass starts began with the
   same near-constant heading, whichever way the watch pointed. It looks like a zero heading plus the
   local declination. Without the fix, simulation shows it keeping the map held longer after a wake.
2. **Held jump and slow turns.** After a heading jump of 60° or more, the engine waits for a turn that
   confirms it. Without the fix this needs at least 1° between two samples: at about 50 samples per
   second, simulated turns of 50°/s or slower never released the hold. With the fix, a slow turn of
   about 20° is enough.

## Before you start

- Watch app build **1046 or newer** (version 1.3.0 or later). Older builds lack the October compass
  fixes.
- **Orientation provider** is **Google Fused**, and offline mode is off.
- The map is in compass mode (it turns with you).
- Stand outdoors, away from cars, fences and other metal.
- Export any older capture you still need. Step 1 below deletes it from the watch.

In **Settings → Debugging**, in this order:

1. **Capture mode**: Full diagnostics
2. **Debug popup**: on (it adds the **Compass issue now** button to the map)
3. Tap **1. Clean Previous Logs**
4. Turn on **2. Start Capturing**
5. Turn on **Compass deep trace**

Go back to the map and wait until it is steady.

## Part A: 15 wakes

Do five wakes facing **east**, five facing **south** and five facing **west**. Rough directions are
fine. Avoid north, because the false value is close to north.

For each wake:

1. Lower your arm and let the screen go dark or dim for at least **10 seconds**.
2. Raise your wrist normally and look at the map for about **4 seconds**. Do not turn your body.

If the watch face appears instead of the map, open the app again. That wake still counts.
Note any wake where the map was visibly wrong or slow to turn.

## Part B: one slow and one fast turn

The trace keeps only about the last 10 seconds in full detail, so do this without a break. Hold the
watch flat, as you do to read the map.

1. Turn your whole body 90° to the right, **slowly**, over about 4 seconds.
2. Stop for 1 second.
3. Turn back 90° **fast**, in about 1 second.
4. Tap **Compass issue now** straight away, **once only**. Only the first tap is kept.

Then open **Settings → Debugging**, tap **3. Export Diagnostic** and send the file as usual. The
export stops the trace and the capture by itself.

## Part C (optional): a real held jump

This tries to cause a real jump. It may not work, and that is a useful result too. Use a phone or a
weak fridge magnet. Do not use a strong neodymium magnet, which can upset the watch compass.

Wait until the first file has arrived, then repeat setup steps 3 to 5.

1. Keep your arm still, with the map open and steady.
2. Hold the phone or magnet 5–10 cm **beside** the watch for about 20 seconds, then take it away
   quickly.
3. Look at the popup for 3 seconds. `Q:yes` while the magnet is close is normal. A held jump is
   `Q:yes` that **stays on** after the magnet is gone, with `M:good`. If that does not happen, try
   twice more and then stop.
4. If it stays on, turn 90° **slowly** over about 4 seconds and wait 3 seconds. Note whether the
   direction cone comes back.
5. If it does not, turn 90° **fast** and note whether it comes back now.
6. Export again.

## How the result is read

| Finding | Evidence in the export | Confirmed if | Rejected if |
|---|---|---|---|
| False first heading | `google_fused first_sample` heading, for each wake | The same value starts wakes in at least two directions | First headings match the real direction in all 15 wakes, on two different days |
| Longer hold after it | `rotation_settle stage=release`: `wakeHoldDurationMs`, `wakeReleaseReason` | Those wakes are held longer, or end in `settle_timeout` more often | Hold times are the same with and without the false value |
| Slow turn cannot release | `incident_pre` events from Part B, replayed through both engine versions with a simulated jump | Without the fix the hold survives the slow turn; with it the slow turn ends it | Both versions behave the same |
| Real held jump | `integrity` lines with `reason=absolute_relative_disagreement`, `quarantine=true` and `magnetic=good`, and the `magnetic_motion` stages, from Part C | Without the fix the slow turn leaves it held; with it the cone comes back | The cone returns after a slow turn without the fix, or stays hidden with it |
| Drifting motion reference | `motion_reference` lines (trace schema 6 or newer), for each wake and both turns of Part B | The game-rotation turn differs from the gyroscope turn by more than 20° while Google's agrees with it | All three turns agree in all 15 wakes |

One day without the false value is not enough to reject it: an earlier capture had none in 14 starts,
while others had it in many. If Part C never produces a held jump, the second finding rests on the Part B
replay alone, and how often it happens in real use stays unknown.
