# Phone map visible area

On a portrait phone, a split tool panel is docked under the map and its toolbar. The map
renderers stay at full height underneath the panel; only the part above the panel is visible.

## Why

Resizing a renderer is expensive: Mapsforge recreates its frame buffer and MapLibre resizes its
surface, and both re-centre. Doing that on every frame of a panel drag made the map shake. With the
renderers at a constant size, opening, dragging, cycling and closing a portrait panel never resize
them; only the visible area changes.

## Contract

- `MapToolScaffold` keeps sizing the map surface (and its overlays) to the visible area, as before.
  It publishes how much of a full-height renderer the panel covers as `PhoneMapVisibleArea`
  (`LocalPhoneMapVisibleArea`), computed with the same `mapToolPortraitPanelHeightPx` sizing its
  layout uses. The inset is zero with no panel, in full-panel mode, on wide layouts and when
  `PHONE_MAP_FULL_HEIGHT_RENDERER_ENABLED` is off.
- Renderers apply `Modifier.phoneMapFullHeightRenderer`, which extends them under the panel. It reads
  the inset at layout time, and renderers collect it with `snapshotFlow`, so a drag never recomposes
  the map screen.
- Map overlays stay in the visible area. The toolbar still overlays the bottom of the visible area,
  as before.

## Rule for renderers

Everything that used the renderer's view centre uses the centre of the visible area instead, so the
map looks exactly as if it had been resized to the visible area:

- Mapsforge: the camera centre (`mapViewCenterY`), including the lower marker anchor, is the same
  fraction of the visible height as before, converted to a fraction of the full view. The rotation
  pivot and the live-metrics screen centre are the visible centre. `setMapViewCenterY` does not
  redraw, so a visible-area change that moves the centre notifies the map position observers;
  otherwise the new centre would only show on the next camera move (the next location fix in
  follow mode).
- MapLibre: the camera padding gets a bottom inset equal to the covered height; the lower marker's
  top padding is computed from the visible height. The follow-mode gesture focal point already
  derives from that padding. The live-metrics centre and GPX fitting use the visible area.
- Base and comparison renderers share the same visible area.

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

The 3D terrain renderer is not extended and still resizes with the visible area. Wide layouts,
where the side menu and the panel sit beside the map, still resize the renderer horizontally.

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
panel drags on both offline and online maps.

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
`PhoneMapSourceLifecycle.kt` holds the screen's location and compass lifecycle wiring and marker
freshness timer. Offline themes are chosen and imported in the Layers theme sheet
(`PhoneLayerSheets.kt`), while `PhoneMapContentDialogState.kt` owns the rename and delete dialog presentation and state.
`PhoneMapDiagnosticSources.kt` resolves the requested and effective map sources used in diagnostics.
`PhoneMapDiagnosticSnapshot.kt` assembles the renderer, ownership and selection snapshot for capture.
`PhoneMapDiagnosticsEffects.kt` records that snapshot and the existing GPX and selection diagnostics,
and manages the capture listener and periodic checkpoint for the screen's location source.
