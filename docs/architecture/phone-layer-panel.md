# Phone Layers panel

The Layers tool is the phone map's quick-access surface for how the map looks and for
comparing two maps. Library stays the place to manage maps; Layers only switches between
them. Rendering, comparison validation and theme storage are unchanged by this panel.
`PhoneMapToolPanelInputs.kt` assembles the current map, GPX, POI, layer and general panel state.
`PhoneMapToolPanelOwners.kt` connects GPX, POI, Layers and terrain owners to the screen's existing
state slots; `PhoneMapToolPanelActionInputs.kt` assembles the actions used by the panel.
`PhoneMapScaffoldActionInputs.kt` connects tool selection, panel sizing, closing and settings navigation
to the screen's existing panel state.
`PhoneMapLayerPanelActions.kt` coordinates the panel's base-map selection, comparison validation,
theme, swap, and transparency actions. `PhoneMapPoiPanelActions.kt` handles the panel's POI
visibility, selection, and settings actions.

## Layout

From top to bottom (`PhoneLayerPanel.kt`):

1. **Shortcuts** (`PhoneLayerDisplayControls.kt`): a 4-column grid of map display toggles
   (live elevation, live distance, live routing and measure, then 3D terrain, hillshade, slope, night, contours
   and magnifier). Night and contours start hidden (see "Hidden tiles"). Labels shrink to stay whole. **Every shortcut that is not hidden
   always shows**, so tiles keep their place when the map changes: one that cannot be used is greyed, and tapping it
   gives the reason under the grid. A shortcut with a note, such as slope or the magnifier, shows it there when it is
   switched on. Only the tile tapped last has its sentence shown (`layerExplainedAfterTap`), and the sentence goes away
   after 5 seconds (longer if the phone's accessibility settings ask for it, `LayerReasonTimeout`), when the shortcut is
   switched off, or, for a reason, on a second tap of the same tile.
   Night needs an offline base.
   Slope was in the Overlays row for a while; it is a shortcut again because it also works offline.
   **Hillshade** (`PhoneLayerHillshade.kt`) toggles the one existing hill shading setting
   (`PhoneMapSettings.hillShadingEnabled`, also in Maps settings), which both renderers read: the online map
   shades from Mapterhorn's online elevation tiles (`MapLibreHillshade.kt`) and a Mapsforge map from the offline
   elevation data. There is no separate online and offline setting. The tile is only usable where something can shade,
   decided by `phoneMapCanHillshade`: online maps and Mapsforge offline maps, not MBTiles (raster or vector) and not
   No map. On an offline map it is disabled without elevation data; the online map does not need it.
   **Slope** (`PhoneLayerSlopeOverlay.kt`) toggles the existing slope setting (`reliefOverlayEnabled`), with the same colour bands everywhere.
   Over a Mapsforge map or No map it is drawn from downloaded elevation files, as before (Fine files first
   where they exist; see `phone-offline-map-data.md`), and is unavailable without them. Over online and MBTiles maps (both drawn by MapLibre) it is drawn from
   Mapterhorn's online elevation tiles: MapLibre asks for `slope.glancemap.invalid` tiles, which
   `PhoneOnlineSlopeTiles` answers by downloading the matching Mapterhorn tile through the same HTTP
   client and colouring each pixel from its four neighbours (`phoneSlopeTilePixels`), from zoom 11.
   Mapterhorn is read up to zoom 17, its finest zoom. Beyond zoom 12 it has tiles only where
   high-resolution data exists; elsewhere `PhoneMapterhornFallbackTiles` answers from the nearest
   coarser tile (see `online-map-providers.md`), so the slope is enlarged there as before. The colour
   bands are unchanged; very fine data can show short steep steps (walls, banks) that coarser data smoothed.
   Where it cannot be drawn the tile is greyed and tapping it gives the reason; switching it on shows its safety
   note under the shortcuts.
   **Contours** is only usable on a vector MBTiles base map in the OpenMapTiles scheme, with elevation data for
   some of its area; it turns the phone-made contour lines and hill shading on or off (see "Contours and hill shading on MBTiles" in
   `phone-offline-map-data.md`), so there it stands in for Hillshade. It is on by default and its tile is
   hidden by default, so the tile shows by itself on maps where contours are drawn, until they are switched off.
   Tiles keep the former chips' semantics (checkbox role with a selected state).
   **3D terrain** is greyed on a vector MBTiles base, which stays 2D by decision; raster MBTiles open in 3D.
   Tapping the greyed tile shows its reason under the grid, as the Overlays row does
   (`LayerShortcutSpec.reason`, `PhoneLayerShortcutReason.kt`), and accessibility services get the
   reason as the tile's state description. The file's kind is read from its metadata in the background
   (`PhoneMbtilesKind.kt`); until it is known the tile stays enabled.
   **Measure** keeps its two-finger gesture. The first time it is turned on, a hint card
   (`PhoneMapMeasureHint`, in the style of the panel grips hint) below the top map controls explains the two
   gestures. The map around it is not dimmed or blocked. "Got it" or the first measurement saves
   `measure_hint_seen` in the Layers panel preferences; Measure itself is turned off where it was turned on.
   The finger further left on the screen when the measurement starts becomes A and the other B,
   whichever touched first; each point then stays with its finger while they move
   (`PhoneTwoFingerTapDetector`). Before this, the first finger down was A.
   On the offline map, Mapsforge reports a zoom event from `onScaleBegin`, as soon as two
   fingers are down and before anything zooms, so a two-finger press is cancelled as a pinch
   only once the map scale actually moved by more than 0.02 zoom levels since the second
   finger (`phoneMapsforgeScaleChangedForMeasure`). Before this, every offline two-finger
   press was dropped about 20 ms in, so a measurement could only be started on the online map.
   Measure works the same in the 3D terrain view; see `experimental-phone-worldwind-3d.md`.
2. **Overlays** (`PhoneLayerOverlays.kt`): a titled row of tiles for layers drawn over
   the map, which scrolls sideways when it outgrows the panel. Tiles share the shortcuts' look
   (`LayerTile`) and width. In order:
   - **Names** (`PhoneNamesOverlay.kt`, `PhoneNameLayers.kt`, `PhoneMapLibreNamesOverlay.kt`): peaks and passes
     with their height, towns, villages, hamlets, lakes and rivers, drawn as text over online maps made of images.
     It is meant for satellite maps, but works over any of them. The text comes from OpenFreeMap's vector tiles
     (`tiles.openfreemap.org/planet`), so it stays sharp and upright when the map turns. Names use the app's
     language where OpenStreetMap has it, otherwise the local name; heights follow the app's units, read when the
     map or the overlay is shown. Towns get space first, then peaks and passes, villages, hamlets and water; names
     that do not fit are left out until the map is zoomed in. The layers sit above the tile overlays and under the
     app's tracks and POIs. Vector online maps draw their own names, and offline maps have theirs, so there the
     tile is unavailable and says why. With two maps it needs one online image map, and only that one gets names.
     In the 3D view the names stand on the relief of the base map, by the same rules; a comparison map does not count
     there, as 3D does not draw it. See `experimental-phone-worldwind-3d.md`.
     Huts are not included; the app's POIs show those. The choice is saved as `names` in `phone_tile_overlays`.
   - **3D buildings** (`PhoneBuildingsOverlay.kt`): the 45° tilted view, a shortcut before. It is only usable when
     OpenFreeMap is map A or B, because its vector style is the only one that extrudes buildings, and not beside an
     offline map or in the 3D view. Elsewhere the map stays flat and the saved preference is kept for the next time
     OpenFreeMap is shown (`PhoneMapPerspective.kt`). A missing connection does not grey it.
   - **Tile overlays** (`PhoneTileOverlay`): **Hiking routes** and **Winter routes** (Waymarked Trails),
     **Ski pistes** (OpenSnowMap), **GPS traces** (public OpenStreetMap traces), **Parks and reserves**,
     **Wildlife quiet zones** and **Sea marks** (OpenSeaMap). Each can
     be on with any other. They are drawn over online, MBTiles and offline maps alike, under the app's tracks
     and POIs (`PhoneMapLibreTileOverlays.kt`, `PhoneTileOverlayDownloadLayer.kt`). In the 3D view they lie on the
     relief (`PhoneWorldWindTileOverlays.kt`), with the same choice, credits and need for internet; see
     `experimental-phone-worldwind-3d.md`.
     Choices are saved per overlay in `phone_tile_overlays`; sea marks keep their
     original `phone_seamark_overlay` key, so an earlier choice carries over.
   - **Overlays with several services** (`PhoneOverlaySource.kt`, `PhoneProtectedAreaSources.kt`). A tile overlay
     has one or more `PhoneOverlaySource`s, each with its own URL, credit, opacity and areas. Parks and reserves
     (usually open to walkers, with rules) uses IGN in France, FOEN in Switzerland, the Bavarian Environment Agency
     and the Norwegian Environment Agency; Wildlife quiet zones (stay out or keep to the trails, often only in
     winter) uses FOEN and Land Tirol. All but the last are WMS services asked for each tile's Web Mercator box, and each keeps its own colours.
     Tyrol publishes shapes without pictures: `TyrolQuietZoneTiles` reads all 270 once per app process (55 KB, the
     same request wherever the map is) and draws the tiles itself, on a host that never resolves, in the yellow the
     Swiss map uses for recommended zones. MapLibre reaches it through its HTTP client, Mapsforge through the
     `InAppTiles` URL handler. The zones are recommendations for 1 December to 15 April, which the note says; they
     are drawn all year, as the Swiss ones are.
     `PhoneOverlayCoverage` compares the visible map with every source's areas, which are bands of latitude around
     the country. Only sources in view are on the map, asked for tiles and credited, so near a border all that touch
     the view show together. The bands are coarser than the border: a view just outside a country can still count as
     covered. Where none is in view, the tile is greyed and its reason names the countries. The notes say the same
     and that no colour does not mean no rules. The two overlays replaced "Parks (France)" and "Wildlife zones
     (CH)" and take over their saved choice (`formerKeys`) and place in the row (`formerName`).
     Checked on 23 December 2026 and not usable then: the services of Spain (refused), Italy's national list (server
     error), Germany as a whole (error) and the European agency (refused).
   - **Weather forecast** (`PhoneForecastOverlay.kt`): forecast rain, snow and storms with a time bar; see
     `weather-map-overlay.md`. A shortcut called Forecast until overlay order version 7, which adds it to saved rows. It
     is the one overlay that is not greyed without internet, as a saved forecast still shows. It is off at every start
     of the app, and turning it on turns Rain radar and Snow cover off, and the other way round.
   - **Rain radar**, **Lightning**, **Snow cover** and **Heat hotspots**. Only one of the four can be on. They are drawn over
     online, MBTiles and offline base maps while the phone has internet; Rain radar also needs a view of the
     mainland US or Europe, and Lightning one of Europe or Africa. See [live conditions](live-conditions-investigation.md).

   A tile is a `LayerOverlaySpec`; a new overlay adds a spec and a `PhoneLayerOverlay` entry with the spec's id
   (a unit test checks the two lists match), and a new reason for being unavailable adds a `LayerOverlayBlock`.
   Every overlay is fetched online, so the row's title carries one **Online** pill (`LayerMapKindTag`) and the
   tiles have no mark of their own.
   When not every tile fits (`PhoneLayerOverlayRow.kt`), the title line ends with a small arrow, without text. It
   opens the row as the shortcuts' 4-column grid and closes it again; the panel remembers which
   (`overlays_expanded`). Screen readers hear how many more tiles there are and how many of those are on.
   Long-press an overlay to edit the row exactly like the shortcuts (see "Saved preferences"); while editing,
   the overlays wrap into the shortcuts' 4-column grid so tiles can be dragged, and the row returns to how it
   was after **Done**. Without internet a tile is greyed out and shown as off, except the forecast. In the 3D view the
   names and the tile overlays stay usable (`tileOverlayBlock`), unless the online map is a vector one, over which 3D cannot open;
   the other overlays are greyed there. Tapping a greyed tile shows the reason under the row, for as long as a shortcut's. Accessibility services
   get the same disabled state, with the reason as the state description. The saved choice does
   not change, so the overlay returns by itself. Switching an overlay on shows its note under
   the row, for as long and by the same rule as a shortcut's: sea marks are not for navigation, and the live overlays
   say that an empty map does not mean dry or safe. The live overlays' data, refresh and status line are described in
   `live-conditions-investigation.md`; their choice lasts until the app closes.
3. **Map**: one row for the current map (`layerMapSlot`): its name, an **Offline** or
   **Online** pill and, for an offline map, its theme. The row has two separate tap
   targets: the map part opens the map picker sheet (`layerMapPickerSheet`), and an
   offline map's **Theme** button, set apart by a divider at the row's end, opens the
   theme sheet. There is no chevron, so neither action looks like the row's only one. Offline file names are shown readable
   (`phoneOfflineMapFriendlyName`: "CapeVerde_oam.osm.map" becomes "Cape Verde").

The Layers header keeps the title on the left and the full-screen, legend and settings buttons on the right.
The full-screen button (the watch's full-screen icon) closes the
panel and enters full screen; see "Full screen" below.
The legend button opens the **Map legend** inside the Layers panel, as a Layers settings section
(`MapToolFeatureSettingsSection.MAP_LEGEND`, `PhoneMapLegendPanel`), so the map stays in view. It lists the
base map and, while comparing, the comparison map with their offline themes and links; Back returns to Layers.
Its guide icon opens the Map legend quick guide (`MapNavigationActions.onOpenLegendGuide`).
4. **Compare two maps**: starts comparison. On an offline base it starts on the same map
   with another theme; otherwise on the most recent other map. The button is hidden while the base
   is No map.

While comparing, the Map row becomes a **Compare** card with an **A · Base map** row, a
**B · Compare with** row, swap and clear. Clearing keeps the last blend value.

## Magnifier

With the Magnifier shortcut on (`PhoneMapSettings.magnifierEnabled`, off by default), a long press on the 2D or 3D map
opens a round bubble that shows the map 2.5 times larger. It follows the finger and closes when it is lifted.
The code is in `map/magnifier/`:

- `phoneMapMagnifierGesture` sits on the box that holds only the renderers, so buttons and cards keep their own
  presses. Once the magnifier opens it consumes the touch, which cancels the map's own gesture.
- It replaces the usual long press (route analysis, moving a trip's night), which the note under the shortcuts says.
  Picking a weather point or checkpoint by long press still works, as does dragging a measure handle.
- The picture is a copy of the screen (`PhoneMapMagnifierCamera`, `PixelCopy`): the surfaces of the online, MBTiles
  and 3D maps first, then the window over them. It enlarges what is drawn, so it needs no second map and works
  offline, but shows no more detail. Android's own magnifier is round only from Android 10.
- The bubble is above the finger, below it near the top edge and beside it on a very low map, never over the part
  it copies.
- The first time the shortcut is switched on, a card explains the gesture (see `phone-map-popups.md`).

## Hidden tiles

The panel starts with few tiles (`hiddenByDefault` on `PhoneLayerShortcut` and `PhoneLayerOverlay`). Hidden at first:
Night and Contours; 3D buildings, Ski pistes, GPS traces, Parks and reserves, Wildlife quiet zones, Sea marks and Heat
hotspots. The panel does not count or mark hidden tiles; the ways back to them are (`PhoneLayerHiddenTiles.kt`):

- a long press on any tile opens that row's editor, where the hidden tiles follow the visible ones in the same grid,
  dashed and with a plus. **Reset to default** shows there once the row differs from the default;
- after a tile is hidden, a line under the row says so for 5 seconds, with **Undo**, which puts back the order from before;
- the first time the panel opens with hidden tiles, a card under the tiles says how many there are. **Got it** or
  opening an editor ends it for good (`hidden_tiles_hint_seen`);
- Layers settings (the gear) start with **Edit shortcuts and overlays** and the number hidden, which opens both
  editors (`MapToolLayerSettings.kt`, `tileEditRequested`).

A hidden tile whose layer is on still shows, after the visible ones, until it is switched off (`shownLayerTiles`), so
nothing is drawn on the map without a visible way to turn it off. Hiding a tile that is on says that it stays.

## Map picker

Raster MBTiles appear under Offline. They are images with a fixed look, so their rows do not
show the Mapsforge theme button or offer "same map, different theme"; comparison starts with
another available map instead. Slope over an MBTiles base is drawn from online elevation, as on online maps.
WorldWind 3D drapes a raster MBTiles base but not a vector one (see the 3D terrain shortcut above).
Map attribution still follows the visible base and comparison maps, in 3D as in 2D.

Satellite and aerial entries say that their imagery date is unavailable and that
the source is online. The catalog does not obtain an acquisition date, and an
incidental tile cache hit does not establish offline coverage.

Tapping a map row opens a sheet with no title: a compact search pill on top, then two tabs,
**Offline n** and **Online n**, so offline and online maps never share a list. The search hint
names the side ("Search all maps" for A, "Search comparison maps" for B). The sheet opens on
the tab of the map already in that slot, or on the only tab that has maps. Each tab lists its
maps vertically, recently used first, with the selected one highlighted and checked. The sheet
opens at half height whichever tab shows (its content fills the sheet, so a short Offline list no
longer opens a shorter sheet that grows on Online). The whole list scrolls at half height, and the sheet
only goes full screen when the user drags its handle up (`halfHeightSheetScroll`). The search
shows whenever there is at least one map and looks in both tabs: while it holds text, the tabs
hide and the matches show in an Offline group, then an Online group, with a clear button in the
pill. For B on an offline base, the Offline tab starts with "Same map, different theme".
With no offline maps the Offline tab points to the Library, which stays the place to add maps.
The A picker ends the search row with a small **No map** button (a 48 dp black square with "No map"
under it, outlined in the accent colour while No map is the base map), so it is one tap from either
tab and the search keeps most of the width; the B picker never offers it. The A slot then reads
"No map" with "Only your tracks, POIs and position" under it. See "No map" below.
While the sheet is at half height its list stops above the system navigation bar (see "Bottom
sheets" in `phone-app-structure.md`).

Online maps show a small preview instead of a globe, in the picker list and on their map
row (`PhoneOnlineMapPreview.kt`). Each preview is one zoom-12 tile from the provider's own
tile address, at a fixed spot: Chamonix, the centre of the provider's bounds, or a listed
spot inside a regional provider's area (Zermatt, Yosemite, the Wetterstein). It never uses
the user's location. The tile is downloaded the first time that preview is shown, saved
under `files/online-map-previews/` and never refreshed unless the provider's tile address
changes. A failed download shows the globe and is retried the next time the app starts.
OpenFreeMap is a vector style without tiles, so it keeps the globe.

## No map

No map is a third kind of base map besides offline and online: a plain black map with only the user's
own data. It is useful where no map exists, to save battery during a long guidance, or to see only one's
own tracks. It lives in this picker, not in the Library.

- **State.** `PhoneMapSource.NoMap` beside `Online` and `Offline`. `PhoneMapSourceSwitching.switchToNoMap`
  takes over the camera exactly like a switch to an offline map. No map is never a comparison layer
  (`asComparisonLayer` returns null), so `PhoneMapComparisonState.isAvailableFor` clears B and choosing No
  map while comparing turns Compare off.
- **Saved choice.** `PhoneMapSourcePreferences` stores the mode as a `mode` string (`ONLINE`, `OFFLINE`,
  `NO_MAP`) and keeps writing the older `offline` flag, true only for `OFFLINE`. Values saved before No map
  have no `mode` and are read from that flag. No map keeps the last offline map's name, and is not
  recorded among the recent maps, so the map used before stays first and switching back is one tap.
  `phoneMapInitialUiState` starts the map screen on No map at once, so no online tile is requested before
  the offline maps are discovered; the saved instance state stores it as `baseNoMap`. Deleting the last
  offline map leaves No map chosen.
- **Rendering.** The offline (Mapsforge) surface draws No map with a null map
  (`PhoneOfflineMapSurfaceState.map`), so switching between an offline map and No map keeps the same view.
  `PhoneMapsforgeBlankBase` puts an empty layer in the base layer's place, sets the frame buffer
  background to `#000000`, allows zoom levels 0–22 (the map settings' scale limits still apply) and
  reports the whole Web Mercator world as the map bounds, so follow and centring always work and the
  "outside this offline map" notice never shows. It opens no map file, renders no tiles and keeps no tile
  cache; no online tile is requested. GPX tracks and arrows, POIs, the accuracy circle, the marker and
  cone, measure, the route builder, checkpoints and guidance are the usual offline overlays. The slopes
  overlay reads only elevation data and is offered on No map; the hillshade layer needs a map file, so it
  is not drawn. Map feature taps have nothing to identify. With no map credits the attribution line
  hides itself.
- **3D.** The terrain view drapes a plain dark surface (`PhoneWorldWindPlainImagery`, `#404040`) and
  uses the stronger offline relief, so the relief shading alone shows the terrain.

## Blend on the map

The A↔B blend slider is not in the panel. `phoneMapComparisonBlendOverlay` floats it over
the bottom of the map, above the mode button and quick controls, whenever a comparison
layer is active (and route point selection is not). Its card mirrors left to right and top to bottom, with one text row above the
slider and one below it. For two themes of one offline map, the top row names the themes and
the bottom row their styles. Otherwise the top row names the maps, and the bottom row gives an
offline map's theme or "Online map". Round, opaque swap and close buttons float to the left
and right of the card and use the panel's swap and clear actions. The panel and the bar only set `swapRequested` on the comparison state; one effect at
the top of the map content runs the swap and clears it, which keeps `CompanionMapScreen`'s
own method from growing. Close keeps the last blend value.

## Handover between A and B

`PhoneMapComparisonSelection.kt` resolves the selected comparison layer and whether it is active;
an offline comparison is temporarily inactive during a storage move and its selection is retained.
`PhoneMapComparisonRequestActions.kt` coordinates offline validation for selection and swapping,
rejects stale requests, and applies the map and theme swap only after successful validation.
`PhoneMapComparisonEffects.kt` also orders the online comparison's camera, POI, gesture, and
control effects for each base-map type while keeping presentation and surface in composition
when a comparison is selected. `PhoneMapComparisonCoordinator.kt` connects those effects and the
comparison surface to the screen's current state and renderer callbacks.
`PhoneMapOfflineSurfaceInputs.kt` builds the base and comparison Mapsforge surface states from the
current handover, camera and content state.
`PhoneMapOfflineCallbacks.kt` routes input and renderer callbacks according to that ownership.
`PhoneMapOfflineRendererErrors.kt` handles offline renderer failures and unavailable location follow,
including the generation check that keeps an older comparison failure from clearing a newer selection.
`PhoneMapBackNavigation.kt` coordinates Back between the panel, map selections and route tools
using the screen's existing state slots.
`PhoneMap2DRendererLayers.kt` selects the visible base and comparison layers;
`PhoneMapOnlineBaseContent.kt` assembles the online base renderer and its overlay inputs from
screen state, while `PhoneMapOfflineRenderer.kt` coordinates the offline renderer presentation.
At 100 % A the base map owns the camera, gestures, taps, marker and overlays, as if it were the
only map. At any other blend B owns them when the base is offline; above an online base, B takes
gestures and overlays while the base keeps following the location. `PhoneMapComparisonHandover`
overlaps the marker and overlays of both maps for 300 ms around 100 % A, so they never disappear
between the old owner removing them and the new one drawing them. After a second at 100 % A,
B stops rendering. After a second at 100 % B, an offline base stops rendering and is no longer
credited; an online base keeps running because it follows the location.

## Themes

Theme settings are hidden by default. An offline map's row shows a one-line theme summary
and a **Theme** button that opens a bottom sheet with theme and style chips. Like the map
picker, the sheet opens at half height and goes full screen only when its handle is dragged up. Overlay groups, each in the order the theme's creator gave its settings (on the watch too), and presets sit under **Advanced theme settings** in that
sheet. Base and comparison themes stay independent. A chosen theme or style shows on the map behind the open sheet:
only the map's first drawing waits for its window to have the focus (`PhoneMapViewRenderReadiness`).

## Saved preferences

`PhoneLayerPreferences` (`phone_layer_panel` shared preferences) stores:

- the visible shortcuts in order (everything else is hidden). Long-press a shortcut to
  edit: drag to reorder, tap to hide, tap a hidden tile (dashed, after the others) to add it back. While a tile is held, the others
  slide aside and a dashed slot shows where it will land (`PhoneLayerTileEditor.kt`).
  Version 1 of the saved order (`SHORTCUT_ORDER_VERSION`) applied a changed default order once. From version 2 a
  shortcut added later (`PhoneLayerShortcut.addedInOrderVersion`, Hillshade in version 2, Slope in version 3, Magnifier in version 4) joins an older saved order
  right after the nearest shortcut before it in the default order, keeping the user's arrangement
  (`PhoneLayerTileOrder.kt`); hidden ones stay hidden, and one hidden after the upgrade stays hidden;
- the visible overlays in order (`visible_overlays`, `OVERLAY_ORDER_VERSION`), with the same editor and the same
  rule for overlays added later, so a new overlay appears for existing users. The editor is one generic
  `LayerTileEditor` driven by a `PhoneLayerTileEditor` (tiles, hidden tiles, how to draw a tile); the shortcuts and
  the overlays each pass their own. Hiding a tile does not switch its layer off, for either row. Settings' Reset to
  defaults brings the default shortcuts and overlays back (`resetTileOrders`).
  Until version 5 every tile was shown by default, and that full list was saved along with any other panel
  preference. So a list older than version 5 that shows every tile in the default order counts as never edited and
  gets the shorter default once; any other saved list is kept (`isUneditedFullOrder`);
- up to eight recent map keys (`online:<source>` or `offline:<absolute path>`, ignoring
  the file's content revision), which order each picker tab. `PhoneLayerRecentMapsEffect` records the base and
  comparison maps whenever they change, wherever they were chosen; No map is never recorded.

One app-wide `PhoneLayerPreferencesHolder` backs both the panel and the map overlay.

## Live routing and live distance without GPS

While the phone has no GPS fix, the live route card shows **Waiting GPS** with a **Pick point** button
in the same row, and live distance shows the same row under its chips (`PhoneMapStartPointControls.kt`).
After Pick point, the next map tap becomes the start (`PhoneMapPickedStartState.pickAt`, checked first in
`handlePhoneMapTap`). Live routing then starts from that point and live distance measures from it, with
its dashed guide starting there. The picked start never switches back to GPS on its own, even when a fix
returns: its row stays with **Pick point** (pick again) and **Use GPS**. Once a route shows, the live route
card folds these into its **Point | GPS** switch; while picking, its control row shows the picking hint and
Cancel instead. GPS acquisition is unchanged; only
the origin handed to live routing and live distance changes. The picked start survives rotation but not
leaving the map screen. The 3D terrain view keeps the GPS origin.

## Full screen

`PhoneMapFullscreenState` (`map/controls/PhoneMapFullscreenState.kt`) follows the watch's map focus mode. Full
screen hides the toolbar and the map controls (menu, search bar with its scale, compass/north, zoom and live
metrics) except the map attribution and the centre/mode button, unless the user changes the kept controls in Maps
settings > Display > Full screen mode. "Show center/mode button" is on by default; the list is stored under
`fullscreen_visible_controls_v3`, and a list saved under `fullscreen_visible_controls_v2` (when nothing was kept by
default) gains the centre/mode button once on load. A map locked to north keeps its north indicator in full
screen, since only that button unlocks it (see `phone-map-visual-motion.md`).

Two buttons have separate jobs:

- **Layers header button**: one tap enters full screen, closing the tool panel.
- **Map button** (`PhoneMapFullscreenButton.kt`), in the right-hand column below the zoom buttons and the 3D
  button: a tap enters or leaves full screen and a long press switches auto mode (`fullscreen_auto_enabled`, also
  in Display settings), which an "A" badge marks.

Full screen always shows the map button, however it was entered, so there is a way out; outside full screen the
button shows only while auto mode is on. Only a tap on that button, faded or not, leaves full screen: map taps keep
their normal job (POI, GPX, offline map feature and other selections) and never restore the controls. The controls
full screen hides (north, zoom, 3D) leave their room, so the button stays in the same place in and out of full
screen, and on a short map the gap above the zoom buttons gives way first.

In full screen the map button looks like the watch's map focus exit: on entering it is a white icon on a dark disc
that, after 3 s, fades over 250 ms to a softly shadowed white icon at 60 %. Panning or zooming the map does not bring
the disc back.

The first time full screen is entered, a card in the style of the Measure hint (`PhoneMapButtonHints.kt`) explains
the map button's tap and long press. The centre button has the same card on its first tap: tap centres the map and
then switches north up or heading up, a long press switches auto-center, which now also says so in a short message
like auto full screen. Each card shows until it was closed once, never over another card at the top of the map, and
not at all once its auto mode is on. Which were seen is kept in `phone_map_button_hints`.

The earlier "Tap map to hide toolbar" option and the Layers header's show/hide of the map button
(`tap_to_toggle_toolbar_enabled`, `fullscreen_button_enabled`) were removed; their stored values are dropped on load.
**Auto mode** (off by default, 1-20 s, default 5 s, as on the watch) enters full screen after the map was left
untouched for the delay, while the map is shown with no tool panel, launcher or search open; every touch on the
map restarts the timer.

## Constraint: `CompanionMapScreen` size

The `CompanionMapScreen` composable has reached the JVM's 65,535-byte method limit in
past builds. Layers panel logic lives in its own files and reaches shared state through
`rememberPhoneLayerPreferences()`. `PhoneMapTrackOverlays.kt` prepares GPX overlays outside
the screen method.
