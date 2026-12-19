# Phone map: checkpoint callout

Tapping a hike checkpoint badge on the phone map opens a small stat callout above it
(design option 2 of the November 2026 checkpoint review). It works on offline and online maps,
with or without recording or turn-by-turn.

## When a tap opens it

Only a plain map tap with no tool active (no weather point, checkpoint picking,
distance measurement, POI creation or route tools) can open it, and only while the hike track
and its flags are shown. The tap opens the nearest flag within 28 dp
(`PHONE_MAP_CHECKPOINT_TAP_TOLERANCE`), converted to metres with the camera's ground
resolution. While Find trails is open, a trail under the tap opens
instead. A tap that opens a callout neither toggles the toolbar nor identifies an offline
map feature. Any other map tap, or a map source change, closes it.
`PhoneMapInteractionRouting.kt` routes taps through the existing tool priority before opening a callout.
It also routes POI taps through weather, checkpoint, and POI-creation selection before
opening the normal POI card; checkpoint selection keeps the POI's location, label, and source ID.
While picking a checkpoint on the offline map, a plain tap waits for the map's feature lookup
(`PhoneMapCheckpointPick`): a named point feature under the finger (summit, saddle, hut, viewpoint,
spring…) becomes the checkpoint with its own position and name and, like a POI, may lie off the route.
Its place ID is `map/<lat>,<lon>`, so the same point is not added twice. With nothing named there, with
feature taps switched off, on the online map or when no lookup comes within 600 ms, the tapped spot is
used as before and must be near the route. A POI marker under the finger wins over the plain tap.

## What it shows

`PhoneHikeRouteModel.checkpointCallout` measures along the GPX from `PhoneHikeUiState.currentPosition`.
The hike screen sets that position only while you are on the route: within 40 m of the GPX, or
from active turn-by-turn guidance that is not off route or paused.

| State | When | Shows |
|---|---|---|
| Ahead | On the route, before the checkpoint (or within 10 m past it) | One row of four compact cells, value over label: distance, climb ("↑6 ↓0 m", one unit for both), time and the highlighted ETA; a note when planned stops before it are included |
| Passed | On the route, more than 10 m past it | "Passed · distance behind you" |
| Off route | No route position | Planned arrival (plan departure plus planned time), or planned time from the start without a departure, and a hint that live values return on the GPX |

Time to the checkpoint is the difference of `plannedSecondsAt` at the checkpoint and at your
position, so it includes stops at checkpoints between the two but not the checkpoint's own stop,
matching the timeline. The ETA adds that time to the current clock and refreshes every 30 s.
The header shows the checkpoint's order along the route and its elevation, marked "alt." so it is not
read as a distance.

## A POI under the flag

A checkpoint picked from a POI usually has that POI's marker under its flag, and on the offline map
one tap reports both: the map tap opens the callout first, then Mapsforge confirms the marker tap.
`PhoneMapInteractionState.showPoi` folds the POI into the open callout instead of opening its card
when the POI is the checkpoint's place (`placeId` `poi/<source>/<id>`) or lies within 30 m of it
(`PhoneMapCheckpointSelection`). The callout then ends with a row naming the POI and its type, and
"Place details" closes the callout and opens the POI's own card. A POI tapped away from an open flag
still opens its card, and a folded POI leaves with its flag.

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
