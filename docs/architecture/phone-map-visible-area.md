# Phone map visible area

On a portrait phone, a split tool panel is docked under the map and its toolbar. The map
renderers stay at full height underneath the panel; only the part above the panel is visible.
In a wide window the bar and panel sit in the end half of the window over a map that fills it; an
open panel covers that half, and the map is centred in the start half.

## Why

Resizing a renderer is expensive: Mapsforge recreates its frame buffer and MapLibre resizes its
surface, and both re-centre. Doing that on every frame of a panel drag made the map shake. With the
renderers at a constant size, opening, dragging, cycling and closing a portrait panel never resize
them; only the visible area changes.

## Contract

- `MapToolScaffold` keeps sizing the map surface (and its overlays) to the visible area, as before.
  It publishes how much of a full-height renderer the panel covers as `PhoneMapVisibleArea`
  (`LocalPhoneMapVisibleArea`), computed with the same `mapToolPortraitPanelHeightPx` sizing its
  layout uses. The inset is zero with no panel, in full-panel mode, in a wide window's half-screen layout and when
  `PHONE_MAP_FULL_HEIGHT_RENDERER_ENABLED` is off.
- In a wide window's half-screen layout, a split panel publishes the width it covers as
  `sideInsets` instead (`PhoneMapSideInsets`, physical left or right, so the right in a left-to-right
  layout). `mapToolHalfScreenCover` in `MapToolHalfScreen.kt` computes it with the map buttons' end
  padding. The renderers already fill the window, so nothing is extended or resized; only their centring
  moves. The side inset and the bottom inset are never both set.
- A full panel in the half-screen layout takes its whole half, so the map surface, with the renderers and
  every overlay, is resized to the start half beside it (`mapToolMapWidth`) and publishes no inset. Going
  from split to full keeps the camera centre on screen: it was already the middle of the start half.
- Beside a split panel, the overlays that mark the map centre follow the renderers' centre: the crosshair,
  the live height and distance chips and the route builder's Undo / Add / Save row take the map buttons' end
  padding (`LocalMapToolPanelEndInset`), and the live-distance line ends at `phoneMapVisibleCenterXPx`.
- Renderers apply `Modifier.phoneMapFullHeightRenderer`, which extends them under the panel. It reads
  the inset at layout time, and renderers collect it with `snapshotFlow`, so a drag never recomposes
  the map screen.
- Map overlays stay in the visible area. The toolbar still overlays the bottom of the visible area,
  as before.

## Fully covered map

A full panel, or a full settings page, in a window without the half-screen layout hides the whole map
(`MapToolPanelState.coversWholeMap`). The renderers then keep their size, visibility and content, but the location
(`rememberHeldWhileMapCovered`) and compass heading (`rememberPhoneMapCompassReadings`) they get are held at their
last value, the marker's motion
frames stop, and MapLibre's compass engine gets no headings (`PhoneCompassSensorSource.mapListenersPaused`). The
map therefore stops following and redrawing, and no camera move starts a POI query. Changed settings still reach the
renderers at once. The location source, the compass sensors, recording, guidance and the panels keep
running on live values. When the map shows again it takes the latest location and heading.

A split panel, and a full panel beside the map in a wide window, never hold anything: changes made there must show
on the map at once.

## Rule for renderers

Everything that used the renderer's view centre uses the centre of the visible area instead, so the
map looks exactly as if it had been resized to the visible area:

- Mapsforge: the camera centre (`mapViewCenterY`), including the lower marker anchor, is the same
  fraction of the visible height as before, converted to a fraction of the full view. The rotation
  pivot and the live-metrics screen centre are the visible centre. `setMapViewCenterY` does not
  redraw, so a visible-area change that moves the centre notifies the map position observers;
  otherwise the new centre would only show on the next camera move (the next location fix in
  follow mode).
- Mapsforge, beside a half-screen panel: the camera centre's `mapViewCenterX` is the middle of the
  uncovered width, and the rotation pivot and live-metrics centre move with it. The same visible-area
  update re-applies the bearing and notifies the position observers.
- MapLibre: the camera padding gets a bottom inset equal to the covered height, and a left or right
  inset equal to a half-screen panel's width; the lower marker's top padding is computed from the
  visible height. The gesture focal point (always in follow mode, only during a pinch while
  browsing) derives from that padding. The live-metrics centre and GPX fitting use the visible area.
- MapLibre only shows a new padding with the next camera move, and a move that carries a padding of its own
  drops it. So every camera built from the current one starts from `cameraPositionWithNewestPadding`, never from
  `cameraPosition`, which keeps the old padding until a frame is drawn: in heading-up mode a compass turn right after a
  panel closed used to put the marker back at the open panel's centre. In follow mode `applyPhoneMapMarkerAnchor` moves
  the camera at once; while browsing the padding waits until `keepBrowsedMapInPlace` or the next move shows it, so that
  a running camera animation is not cut short. The zoom
  buttons (tap or hold) and a north-up turn keep the target, so they first call `settleWaitingPadding`: it shows the
  waiting padding with what is already under the new centre as the target. Nothing moves on screen, and the zoom is
  straight around the new centre instead of sliding the old one there.
- Base and comparison renderers share the same visible area.
- A map being browsed (free, not following the location) stays where it is on screen while a docked panel under it is
  opened, dragged or closed. Each renderer does that itself, in the same step as its new view centre:
  `keepMapInPlace` for Mapsforge and `keepBrowsedMapInPlace` for MapLibre make what is already under the new centre the
  camera target. It must not be a camera command from the screen: that arrives a frame or two later, so on every step of
  a drag the map was first shown moved away and then put back, and it shook. `PhoneMapPanelCover.isPanelResizeOf`
  tells a panel's own height change from a turned, folded or resized window, where the map keeps its centre instead.
  A running camera command keeps its animation; MapLibre takes the new panel size when it ends.
- Only a full panel beside the map in a wide window changes a renderer's size. There `PhoneMapPanelViewportEffect` still
  keeps a browsed map in place with a camera command.

## Visible-centre camera commands

A camera command normally puts its target at the camera centre, which is the lower marker anchor
when that setting is on. A command with `visibleCenterBottomInsetPx` (from
`PhoneMapUiState.requestVisibleCenterTarget`) puts its target in the middle of the visible area
instead, above that many more pixels of covering bar (the map toolbar). Each renderer moves the
camera centre below the target by the gap between its own anchored centre and that point
(`phoneMapCenterShowingTargetAt`): Mapsforge from `mapViewCenterY`, MapLibre from its camera padding.
The Hike profile cursor uses it: while inspecting, every cursor move re-centres the cursor (at most
every 120 ms) and keeps the user's zoom; a Hike camera request that frames the cursor also centres it.
Other targets (search, GPX framing, routes) keep the anchor placement. The 3D terrain renderer
ignores the field and centres on the target.

The 3D terrain renderer is not extended and still resizes with the visible area. In a wide window a
split panel lies over the end half of a map that keeps the whole window, so nothing resizes the renderer; the
3D camera ignores the side inset and still centres on the middle of the window. Beside a full panel it
resizes to the start half like the other renderers.

## Diagnostics

While a debug capture runs, each renderer logs `[PhoneMapViewport]` lines (`PhoneMapViewportTelemetry`):

- `visible_area_change`: one line per gesture, written 400 ms after the last change. It records the
  inset range, the number of updates, how many moved the camera centre, renderer resizes and other
  camera moves during the gesture, and the renderer size at the start and the end.
- `visible_area_settle`: camera moves and renderer resizes in the 3 s after the gesture, with the
  delay of the first one. Late camera moves in follow mode are usually location fixes.
- `renderer_resize`: a renderer size change outside a gesture.

With full-height renderers, a portrait split drag should show `renderer_resizes=0` and the same
renderer size at the start and the end.

Real-device validation is required: follow mode with the centre and lower marker anchors, compass
rotation, pinch and double-tap in follow mode, point selection, GPX fitting, comparison maps and
panel drags on both offline and online maps, following the location and after panning, and opening, resizing to full and closing a half-screen panel in a
wide window.

## Map moves and screen composition

The map reports a new camera on every frame of a pan, zoom or turn, and in heading-up mode as the phone turns.
`CompanionMapScreen` must not read the camera or the live pointer position while composing, or the whole screen, with
its panels, is composed again for each of them. It passes `rememberPhoneMapCameraReader`'s function on instead:

- Taps, searches, commands and other events call it when they happen.
- The north indicator calls it while drawing. The scale bar, an open checkpoint callout and the search panel call it
  in their own composition.
- A renderer that copies the other map's camera reads it in its own slot. The online base map reads its starting
  camera only when its view is created or updated, and composes for the camera only while the comparison map leads.
- The offline map still gets every camera in its state, in its own slot only.

While the live route card shows, its target still composes the screen as the map moves, and so does the starting
position of the open new-POI sheet. No phone has measured this yet.

## Phone map code organization

`CompanionMapScreen.kt` connects screen state and actions. MapLibre view creation, renderer
generation, listeners, and disposal live in `PhoneMapLibreSurface.kt`; camera and gesture observers
live in `PhoneMapOnlineCamera.kt`. MapLibre camera conversions and marker padding live in
`PhoneMapLibreCamera.kt`. `PhoneMapLibrePresentation.kt` applies location, compass, and
follow state to the online map, and `PhoneMapLibreOverlays.kt` synchronizes its GPX and other
overlays. `PhoneMapScreenControls.kt` contains the map controls and live-metric drawing. These files
keep the same visible-area, lifecycle, and comparison handover contracts described above.
`PhoneMapLibreOverlayState.kt` wires the base and comparison overlay effects in their original order.
`PhoneMapRendererSurface.kt` connects the online base and comparison surfaces to screen-owned
renderer and error state.
`PhoneMapOnlineGestureActions.kt` wires the same pan, rotation and scale observers for both online renderers.
`PhoneMapFocusActions.kt` coordinates Trip, opened GPX and Hike camera requests with the existing
base/comparison ownership and visible-map inset.
`PhoneMapSourceLifecycle.kt` holds the screen's location and compass lifecycle wiring, and
`PhoneMapMarkerTrust.kt` the marker's freshness timer. Offline themes are chosen and imported in the Layers theme sheet
(`PhoneLayerSheets.kt`), while `PhoneMapContentDialogState.kt` owns the rename and delete dialog presentation and state.
`PhoneMapDiagnosticSources.kt` resolves the requested and effective map sources used in diagnostics.
`PhoneMapDiagnosticSnapshot.kt` assembles the renderer, ownership and selection snapshot for capture.
`PhoneMapDiagnosticsEffects.kt` records that snapshot and the existing GPX and selection diagnostics,
and manages the capture listener and periodic checkpoint for the screen's location source.
