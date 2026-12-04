# Phone map: checkpoint callout

Tapping a hike checkpoint badge on the phone map opens a small stat callout above it
(design option 2 of the November 2026 checkpoint review). It works on offline and online maps,
with or without recording or turn-by-turn.

## When a tap opens it

Only a plain map tap with no tool active (no weather point, checkpoint picking, discovery,
distance measurement, POI creation or route tools) can open it, and only while the hike track
and its flags are shown. The tap opens the nearest flag within 28 dp
(`PHONE_MAP_CHECKPOINT_TAP_TOLERANCE`), converted to metres with the camera's ground
resolution. A tap that opens a callout neither toggles the toolbar nor identifies an offline
map feature. Any other map tap, or a map source change, closes it.
`PhoneMapInteractionRouting.kt` routes taps through the existing tool priority before opening a callout.
It also routes POI taps through weather, checkpoint, discovery, and POI-creation selection before
opening the normal POI card; checkpoint selection keeps the POI's location, label, and source ID.

## What it shows

`PhoneHikeRouteModel.checkpointCallout` measures along the GPX from `PhoneHikeUiState.currentPosition`.
The hike screen sets that position only while you are on the route: within 40 m of the GPX, or
from active turn-by-turn guidance that is not off route or paused.

| State | When | Shows |
|---|---|---|
| Ahead | On the route, before the checkpoint (or within 10 m past it) | Distance, climb ↑ and descent ↓, time and ETA tiles; a note when planned stops before it are included |
| Passed | On the route, more than 10 m past it | "Passed · distance behind you" |
| Off route | No route position | Planned arrival (plan departure plus planned time), or planned time from the start without a departure, and a hint that live values return on the GPX |

Time to the checkpoint is the difference of `plannedSecondsAt` at the checkpoint and at your
position, so it includes stops at checkpoints between the two but not the checkpoint's own stop,
matching the timeline. The ETA adds that time to the current clock and refreshes every 30 s.
The header shows the checkpoint's order along the route and its elevation.

## Placement

`phoneMapScreenPoint` places the flag on screen from the camera centre, bearing and ground
resolution, the inverse of `phoneMapCenterKeepingVisibleMap`, so both renderers share it. The card
sits centred above the flag with a tail, 12 dp from the view edges, and flips below the flag
when there is no room above. It hides while the flag is off screen and returns when it is visible.
`PhoneMapCheckpointOverlayState.kt` connects the selected checkpoint and camera to the callout.

## Hike markers

Checkpoints show as white rounded badges with a green flag and their number along the route
(design option B, `createPhoneMapCheckpointBadgeBitmap`), centred on the GPX. The Hike panel's
profile cursor shows as a small violet ring with a centre dot (option A,
`createPhoneMapProfileCursorBitmap`). It only appears while the plan is inspecting, and closing the
Hike panel ends inspection (`PhoneHikeViewModel.stopInspecting`) without moving the camera; opening
a checkpoint from elsewhere, which sets the cursor just before the panel opens, is unaffected.

Both are drawn in dp at the device density. On the offline map they use `PhoneOfflineScreenMarker`,
so they keep a constant size and stay sharp at fractional zoom, and stay upright when the map rotates.
On online maps each kind and label gets its own MapLibre image.
