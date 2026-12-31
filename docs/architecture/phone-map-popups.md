# Phone map popups

Every popup over the phone map uses one of four standards in
`PhoneMapPopupStandards.kt` (option A, floating cards, from the November 2026 popup
review). New map popups should pick one of these rather than build their own card.

| Standard | Composable | Placement | Used by |
|---|---|---|---|
| Place | `PhoneMapPlaceCard` | Compact card between the top map controls and the zoom buttons, 6 dp from the screen edges | Your POIs, offline map features, search results, GPX tracks (own layout, same shell and position) |
| Prompt | `PhoneMapPromptCard` | Add POI sits below the top controls; other prompts sit above the toolbar | Add POI, weather point, route analysis point B |
| Result | `PhoneMapResultCard` (Distance measurement has its own content in the same shell) | Compact card just below the menu, search and compass row | Distance measurement, route analysis (its own compact layout in the same place), live routing |
| Notice | `PhoneMapNotice` | Short card just below the menu, search and compass row, like place and result cards | Offline map errors, online render errors, location messages |

All four share one shell: a rounded surface with a soft shadow, at most 560 dp wide.
Prompt, result and notice cards use 20 dp corners and sit 12 dp from the screen edges.
Result and notice cards start 72 dp below the status bar, like place cards, so they never hide the top controls.
Place cards use 14 dp corners, sit 6 dp from the screen edges and start 72 dp below the
status bar, so they clear the menu, search and compass row and end above the zoom buttons. On a short map (a phone in
landscape) the zoom buttons move up to stay on screen, so a card can cover them while it is open. Bottom prompt cards keep 120 dp clear
of the bottom edge (plus the navigation bar) so they never cover the toolbar or the mode button.
Prompts pick one of three places (`PhoneMapPromptPosition`): above the toolbar; small below the top controls
(weather point); or full width below them like result cards (Add POI), with the close button in the
header, the hint on its own line so it is never cut, and one wide primary button.
Full screen mode hides the toolbar and the controls left out of its visible list. Map taps never show or hide
them: in full screen a tap opens its popup as usual, and only the map's full-screen button leaves full screen (see
"Full screen" in `phone-layer-panel.md`).
`CompanionMapScreen` is at the JVM method-size limit, so new map-screen behaviour must go in helpers
or separate composables rather than its body.
A plain map tap that starts within 24 dp of a shown map button (menu, search, download, north, zoom, 3D tilt,
centre/mode, full screen, comparison bar, recording and navigation chips) is ignored (`PhoneMapTapGuard`), so a
missed button press opens no place card, selects no POI marker and changes no selection. Drags and long presses
still reach the map, and hidden buttons guard nothing. A new button over the map must add itself with
`phoneMapGuardedBounds`.
Place, result and notice cards share the top, so a notice covers a place card until dismissed.
`PhoneMapPlaceCards.kt` presents selected POIs and offline map features, keeping POI priority
when both selections exist. It also wires their dismissal, navigation, save and checkpoint actions
to the map screen's existing state slots and presents the checkpoint callout after the place cards.
A POI's place card (`PhoneMapPoiPlaceCard` in `map/poi/PhoneMapPoiCard.kt`) is placed and styled like
`PhoneMapPlaceCard`, but shows the map marker's own badge instead of the generic pin, and its elevation,
sleeping places and status on a line of their own that wraps; on one line with the kinds they were cut off. Its kinds
line leads with the activity category the OSM download filed the place under (`PhoneMapPoiCardKinds.kt`): a
free-flying takeoff also tagged as a viewpoint reads "Free-flying takeoffs · Viewpoint", and a climbing site reads
"Climbing" alone, since its viewpoint type is only the bucket climbing is drawn in. Other POIs keep their type and
category as before.
POIs within 2 m of each other are one place (`PhoneMapPoiStack.kt`, two files with the same hut or a hut and its
spring). They would hide each other, so MapLibre and the offline Mapsforge map both draw one marker per stack at its
first POI's real position, never spread apart, with a small count ("2" to "9", then "9+") drawn into the marker
bitmap rather than as map text, since some offline themes have no font. The badged bitmap grows by the same margin on
every side so its centre stays on the POI; MapLibre gives each icon and count its own image id. A tap opens the
stack's first POI, and its card shows "1 of N" with previous and next arrows that select the others as a marker tap
would, wrapping round at either end; Checkpoint applies to the POI shown. The card groups the map's POI list
(`PhoneMapPlaceOverlayInputs.pois`) with the same helper, so it counts what the badge shows. The order inside a stack
is source file then id, so a viewport refresh never reorders the arrows. The 3D map still draws every POI.
`PhoneMapPopupEffects.kt` manages selection visibility, popup timeouts, pin cleanup on map source
changes, and the delayed POI creation dialog using the screen's existing state slots.
`PhoneMapCommonOverlays.kt` presents the shared controls, attribution, search, download, and GPX
preview for both 2D and terrain. It keeps the comparison bar between controls and attribution.
`PhoneMapComparisonBlendBar.kt` coordinates the 2D comparison bar and recent-map effect, including
when the route builder hides the bar. `PhoneMap2DInfoOverlayState.kt` assembles the 2D metrics,
notices and route cards in that order using the screen's existing state slots.
`PhoneMapPointerOverlay.kt` coordinates the pointer and weather-selection prompt in each mode.
`PhoneMapWeatherSelectionSlots.kt` applies the existing tool cleanup and map detachment when
weather point selection starts; the screen retains the saved state and effect lifecycle.
`PhoneMapRouteOverlays.kt` presents saved-route and route-analysis cards after map notices and
connects their actions to the existing dialog, hike and analysis state.

## GPX track card

A tap on a drawn GPX track opens a card in the place-card position (`PhoneMapGpxTrackCard`, shown by
`PhoneMapGpxTrackCardHost` from `PhoneMapPlaceOverlays`). Saved Library and GPX folder tracks, the Activity's route
(which stands for its Library track) and the open trip's day stages are tappable; the live recording, route tool and
live routing previews, discovered trails and GPX files only opened for a look are not.

- **Header:** a vertical bar in the track's colour, the bold name, and for a trip day a subtitle with the trip's name
  and "Day N"; a round close button.
- **Figures:** distance, ascent, descent and time, the Library's own values (`libraryRouteStats`: the
  route's saved summary, or a GPX folder file's summary from `PhoneLibraryGpxSummaryStore`). The time follows the
  file's own Hike | Bike and the present speeds, as its Library row does (`estimateActivity`,
  `withSavedRouteEstimate`). For a GPX folder file, the card reads only the tapped file
  (`PhoneLibraryGpxSummaryStore.summary`) and keeps the Library's other summaries. A trip day shows its planned section (`TrailWindow`), as the Trip screen does.
- **Tapped point:** the same ring that marks it on the map ("Here" for screen readers), then two chips with the live
  metric chips' icons: the distance along the drawn track to that point ("7.2 km from start"; the jumps between GPX
  segments are not walked) and the elevation there, interpolated between the track points or, for a trip day, read from
  its profile. The elevation chip is left out where there is none.
- **Actions, on one row:** Open in Activity (filled, the remaining width) opens the route in its own Activity tab as
  the Library does (`PhoneHikeViewModel.openNewTab`, or `openTripDay` for a trip day) and opens the Activity panel.
  Send to watch, a short pill with an arrow and a watch ("Send to watch" for screen readers), sends as the Library
  does (`PhoneLibraryGpxWatchSender`) or a trip day sheet does, and makes the route the Active activity
  (`openNewTab(activate = true)` or `activateTripDay`, so "Stop phone guidance?" still asks first); it is hidden while
  no watch is known or watch use is off (`rememberPhoneWatchKnown`). Show on map, a switch alone ("Show on map" for
  screen readers) that is on when the card opens: off hides the track with the Library's visibility
  (`PhoneMapGpxViewModel.setVisible`; a trip day turns off the Trip tab's Show on map) and the card stays open with
  the switch off; on shows the track again from the same card. There is no snackbar or Undo.

Hit testing (`PhoneMapGpxTapTargets.selectionAt`, `phoneMapGpxTrackHit`) works on the drawn geometry in metres around
the tap, the same on MapLibre and Mapsforge: a track counts within 16 dp of its line's edge (16 dp plus half its line
width, converted with the map's metres per pixel), and the nearest line wins when tracks overlap (the one drawn on
top on a tie). It runs only for a plain tap that nothing else took (`PhoneMapInteractionState.handleIdleTap`): the
map button guard, a picked start, an open address popup, weather, checkpoint, discovery and POI picks, measuring,
the route builder and checkpoint flags all come first, and 3D does not register the hit test, so those taps keep
their behaviour. A POI or GPX waypoint marker keeps priority: its marker tap arrives after the map tap and replaces
the track card. A track tap replaces an open POI card and skips the offline map's feature lookup.

While the card is open and the track shown, the track is drawn over a white casing 5 dp wider
(`phoneMapGpxHighlightedOverlays`, an extra `highlight/` overlay just below it, without S/E markers or arrows), and a
small ring in the track's colour marks the tapped point; neither is drawn while the card's switch has hidden the track
(`PhoneMapGpxTrackTapState.hidden`). The card closes when the track leaves the map for another reason
(`clearIfGone`), on ✕, a tap elsewhere, a map source change or when switching to 3D.

## Contents

- **Place:** two compact rows. First a small icon tile, a one-line bold title, a
  one-line subtitle joining what it is with its details and values ("Peak · Offline
  map · Elevation 1,820 m"), and a small round close button. Then one row of equal
  pill buttons with an icon and a short label (Navigate, Save), the filled primary
  action last (Checkpoint). A label too long for one line in a longer language wraps to a second line and
  every pill in the row grows to match. Short labels keep their full screen-reader label ("Navigate
  to this place"). A POI description adds at most two lines between the rows.
  When those two lines cut the text, or the POI has a source page (a GPX `<link>`,
  stored as `website`), a small chevron follows them and a tap anywhere on the card
  body expands it (`PhoneMapPoiCardExpansion.kt`); a tap again or Back collapses it,
  and a new POI opens collapsed. The close and action buttons keep their own taps.
  Expanded, the card shows the whole text with its line breaks, then an "Open on
  refuges.info" row named after the source's host; it is capped at 60% of the window
  between the system bars and scrolls inside. Empty and short descriptions without a
  source page keep the collapsed card with no chevron. The text is plain text with
  links (`parsePoiDescription`, `PoiDescriptionPart.kt`): HTML entities are decoded,
  `<br>` and stored line separators become line breaks, BBCode `[url=X]label[/url]`
  becomes a "label" link, and bare web addresses, `+` international or labelled
  ("Tél :") phone numbers and email addresses become links opened through the normal
  Android intents. HTML and script are never run: tags stay literal, and a link to any
  scheme but `http`, `https`, `tel` or `mailto` stays plain text.
  Checkpoint is offered only while the Activity has a route loaded and that route is
  drawn on this map (GPX tracks shown and its track switched on,
  `PhoneMapPlaceOverlayInputs.checkpointsAvailable`), the same rule as its flags, so it never
  adds a checkpoint to a route you cannot see.
  Tapped offline map features, POIs and search results share the same Navigate and Save
  shortcuts (`phoneMapPlaceShortcuts`): Navigate routes from your location to the place
  (`PhoneMapNavigationTarget`), Save opens POI creation there with its name filled in.
  A POI card offers Save only for a point in none of the POI files, such as a waypoint of
  a GPX opened for preview (`PhoneMapPoi.canSaveAsUserPoi`); a POI from a file, your own
  saved places included, would only be duplicated. The shortcuts sit in the card's
  button row, which stays visible below the description whether it is collapsed or
  expanded.
- **Prompt:** an icon tile, a bold title and a hint, then a tonal primary action (Use
  pointer, Use map centre) and Cancel.
- **Result:** label-over-value columns, or a bold title when there are no
  values, a round close button labelled for screen readers ("Clear" for a measurement),
  optional custom content and an optional primary action.
- **Notice:** an amber warning tile, the message, an optional action and a round dismiss
  button. It is a polite live region, so screen readers announce it.

Each value chip or column is one semantics node, so label and value are read together
and tests can match both (`hasText("Elevation A") and hasText("0 m")`).

## Stacking

Only one notice shows at a time. The order is: offline map error, then online render
errors, then the location message. The saved-route card, in the result position, waits until
the offline map error and the location message are dismissed. A notice shares the result position, below the top
controls, so it covers a measurement until dismissed.
`PhoneMapNotices.kt` presents these notices and the hike notice in their existing priority order.

## Add POI

The Add POI chooser (pick on map, type coordinates, from a file), the coordinate form and
the name step are one modal floating card in the same shell, 72 dp below the top controls where
the Add POI prompt sits, so the whole flow stays in one place: the compact shared header (icon tile,
bold title, hint, round close button), tonal choice rows with the icon tile, and an outlined secondary
plus filled primary action row. The name step shows the point's coordinates in its header instead of
latitude and longitude chips, labels the field "Name (optional)", and offers **Change location** then
**Save**. A tap outside or Back closes it unless a save is running. Picking on the map then
hands over to the prompt card.
`PhonePoiCreationCoordinator.kt` manages the screen's existing form state, guarded dismissal and
background save; the map screen retains the saved map-picking flag and owns camera movement and
the file-import action. The chosen place, the open form and the typed name are also kept on recreation; a save under
way and its error are not.

## Panel grip hint

The first time a panel is docked to the toolbar, a card in the same shell (20 dp corners,
surface colour, soft shadow) sits just above the bar (`MapToolGripHintCard`). It has no title
row; "Panel grips" is only its spoken name. The first row says to hold a grip and drag it up or
down to resize, drawn as a grip with an up and down arrow, with **Got it** at its end, top right
like the other map popups. The second row holds both taps, each on its grip's side and drawn as
on the bar: tap left switches between full and back to custom (your size), tap right closes or reopens. Two
arrows under the card point down at the bar's grips, which are outlined while it shows. **Got it**
hides it for good (`tool_panel_grip_hint_seen`).

## Long-press hints

`PhoneMapButtonHints` explains once each long press that nothing on screen shows: the centre button (offered on a tap),
the full-screen button (when full screen is first entered) and the magnifier (when its shortcut is first switched
on). They share one card in the place of the Measure hint, with one row per gesture, and only one is open at a time.
The magnifier's waits until no other card is in that place. **Got it**, or switching the feature off, ends a hint
for good (`phone_map_button_hints` preferences).

The Layers panel's one-time card about its hidden tiles is part of the panel, not a map popup; see "Hidden tiles" in
`phone-layer-panel.md`.

## Anchored callouts

The checkpoint callout is the one popup anchored to a map point instead of a screen edge. It
reuses the card style and is described in `phone-hike-checkpoint-callout.md`.

## Distance measurement

Measure uses the shared result card and two hollow A/B rings. The map stays visible
inside each ring, including during a drag. A contrasting outline and a center dot
mark the coordinate, with the label above it. The selected endpoint shows a halo
around the ring during a drag. MapLibre and Mapsforge use the same light and dark theme colors,
and draw the thin connector over a contrasting casing. The existing 36 dp grab
radius and two-finger gesture also apply to the smaller markers.

The card is one low row: the heights of A and B, the distance, the height difference from A to B, and the average
slope in percent and degrees together, so there is no unit to choose. The slope is the height difference over the
straight-line distance, without a sign. It shows a dash when a height is unknown or the points are less than 30 m
apart, where the error of the height data is larger than the slope. The height difference is taken from the two
rounded heights on the card, so the numbers add up. The numbers have the size of the other result
cards, or one size smaller when long values need the room. With a large text size the row wraps instead of cutting a value.
A tap on the card opens or closes a drawing of the same values on a triangle (`PhoneMapMeasureDrawing.kt`), and the
choice is kept in the Layers preferences. The triangle is steeper for a steeper slope, in nine steps
(`PhoneMapMeasureStep`) and not to scale, and turns around when B is lower than A. A slope shown as 0% is a plain line,
even when the heights differ by a few metres, and a dashed line means a height is unknown. A small arrow at the
bottom shows that the card opens. Screen readers skip it, because the row says the same.

The card's A and B heights come from the offline DEM first. End points without an offline height are
read from the online DEM together, so neither waits for the other's download, and without asking the offline
DEM again. `PhoneMapMeasurementElevationLoads` keeps each end point's tile download running while that point
is dragged within its tile, and cancels a tile no end point needs any more.

The card stays still during a drag. The end point that does not move keeps its height, and the moved one keeps its
last height for up to 0.6 seconds while the new one is read; after that it shows a dash until the reading is there.
A reading that says there is no height shows the dash at once, and changed elevation data starts without heights.
Each column of the row, and each label the triangle is placed around, keeps the widest size it has had while the card
or drawing is open (`MeasureWidestWidths`), so a value that gets shorter moves nothing and the text size stays the same.

A measurement stays on the map until the card's Clear button is tapped. A single tap on
the map leaves it in place and does nothing else (no toolbar toggle, POI or feature
selection) while it is shown. Turning Measure off, starting route tools or adding a POI
still clear it.

## Route analysis

`PhoneMapRouteAnalysisState.kt` owns the remembered selection slots and selection validation,
restoration and publication checks. `PhoneMapRouteAnalysisEffectEnvironment.kt` connects those checks to
the screen's live GPX, settings and tool state with the original effect keys.
`PhoneMapRouteAnalysisActions.kt` coordinates request generation, cancellation, background
computation and cleanup. Both recheck live track and selection state before displaying a result.
`PhoneMapGpxPanelActions.kt` clears or invalidates inspection before GPX visibility, track or
inspection settings change.

The route analyser stays a separate long-press tool, apart from the GPX tap card. Its card
(`PhoneMapRouteAnalysisPopup.kt`) is kept as small as possible, in the result card's place and shell:

- **First row:** a short bar in the GPX track colour, the GPX name on one line (ellipsized), a small pill
  and the close button. With only A set the pill is a filled **+ B** ("Add point B"), which starts point B
  selection; with B set it is an outlined **✕ B** ("Remove point B"), which drops B and keeps A. A long press
  still adds or replaces B as before.
- **Header:** icons only over the value columns: distance (ruler), climb, descent and time.
- **One row per section,** in fixed-width columns that never wrap: the label ("S → A", "A → B", "B → E";
  the start and end letters are translated, "D" and "F" in French), the distance with its unit, climb and
  descent as bare numbers in metres or feet, and the time as h:mm.
- **Your position:** when your map location is on this GPX, by exactly the Activity screen's rule
  (`phoneHikeOnRoutePosition`: the nearest point of the route within `PHONE_HIKE_ON_ROUTE_METERS`, 40 m),
  it is one more point, shown with the location icon. The rows are then the consecutive sections between S,
  A, B, your position and E in track order (`PhoneMapRouteAnalysisSections.kt`), such as S → 📍, 📍 → A,
  A → E. It follows the same map location as the Activity screen, so both update at the same pace
  (`PhoneMapRouteAnalysisYou.kt`). Off the track, or without a location, the card is as without it.
- **Highlight:** one row in the accent colour and medium weight, the others in the secondary colour: the
  section that starts at your position when you are on the track, otherwise the one between A and B, otherwise
  A → E.

Distances, climbs and times keep the analysis's profile and ETA model: each point's totals from the start
come from the computed legs (B's from B → E), and a section is the difference between two consecutive points.
When B lies before A along the track, the rows follow the track: S → B, B → A, A → E.

## Map pointer

The centre pointer (`PhoneMapPointerOverlay.kt`) is a 32 dp fine cross: four thin dark slate arms and a
small open ring in the app green at the middle, all over a white casing so it stays legible on light and
dark maps. The open centre leaves the exact point visible. 2D shows it once the map is moved away from
your location; 3D only while live elevation or live distance is on. While the search is open, the pointer and the
Add POI prompt are hidden, because they would show on top of the results; both return when it closes. In 3D it reads the ground drawn under it, so a ridge in front of the camera's target counts.

## Live metric chips

With live elevation or live distance on and the map moved away from your location, the
pointer's values show as one centred row of chips near the top (`PhoneMapLiveMetricChips`):
an icon, a small label and a bold value each, in the card style. They rest just below the
menu, search and compass row. Every top-aligned card reports its bottom edge to
`PhoneMapTopOverlays`, and the chips slide just below the lowest open one (8 dp gap), then back
when it closes. A short card that ends above the chips' resting place does not move them.
`PhoneMapLiveElevationInputs.kt` owns the live elevation sampling effect used by these chips.
When the offline DEM has nothing, the online reading picks its DEM zoom from the map scale
(`phoneOnlineDemReadingZoom`): the coarsest zoom whose pixels are no larger than one screen pixel at the
pointer, capped at the detailed zoom 14. Hiking scales therefore read zoom 14 as before, while a zoomed-out
map reads a few large tiles that cover the whole view instead of downloading a new detailed tile at every
step. The 3D view does not report a scale and keeps zoom 14. `PhoneMapLiveOnlineElevationReads` keeps an
online reading running when the pointer moves on within the same tile, so its download finishes into the
tile cache that the newer reading uses; moving to another tile cancels it. The online reading does not ask
the offline DEM a second time.
While a phone diagnostics capture runs, each live elevation reading logs
`[LiveElevation] event=live_elevation` with its source (`offline_dem`, or `online_dem` when the offline DEM has
nothing), its outcome (`found`, `none`, or `cancelled` when the map moved on before it finished), how long it
waited, for an online reading the DEM zoom it read (`dem_zoom`), and for an empty online reading the wait
before that point is asked again (`PhoneMapLiveElevationCapture.kt`). The line has no coordinates; online tile downloads keep their own
`tile_read` and `tile_decode` lines.

## Live routing

The Layers shortcut enables an offline-first BRouter preview on either 2D map renderer. The card
appears as soon as the shortcut is on: on the bare map and beside the split Layers panel that holds
the toggle (`showsLiveRoute`), but not beside another tool or over a full-screen panel. It
immediately asks the user to pan the map or reports that it is waiting for GPS. Showing the card
also installs the bundled routing profiles and parses the active preset's profile into BRouter's
shared profile cache in the background (`warmUpOfflinePreview`), so the first route does not pay for
that parse; routing data is still read per route. It uses the current trusted GPS fix and the
detached map pointer. Offline routing starts after 150 ms of pointer stillness. The card reports that it is finding a route as soon as
a destination is available, with a small spinner. While the next route is found, the card stays in
place with the last route's figures and its Lock and Save buttons turned off; the old line leaves the
map. An error clears the kept figures. When the foreground 2D map owns location updates, enabling Live
Routing selects the high-accuracy profile. It requests a fix every 2 seconds without a
minimum movement distance and treats fixes as fresh for 10 seconds. The camera keeps its
current follow mode. Active recording or guidance supplies fixes at its own cadence, with
the existing interval-based freshness window. GPS movements under 15 m reuse the current
origin for that target. Leaving the map, turning GPS off, opening a competing map
tool, starting a storage move, or changing the target cancels the old request. The preview
tries installed routing data for every target. Going online uses the one Online routing switch in Route
creation settings, shared with Route creation and off by default (`PhoneGeneralSettingsPreferences.isOnlineRoutingEnabled`;
it replaced a separate live routing fallback switch). When packs are missing and the switch is off, the card
explains what going online sends and offers to enable it; the button turns the switch on and keeps it on. While it
is on, a missing pack extends the settle time to 2 seconds before the app sends the current GPS fix
and pointer coordinates to BRouter, without asking again. Turning the setting off brings the offer
back. Other local routing errors stay local.

The active route is drawn through the map's GPX overlay. The result card shows distance,
ascent, descent, and estimated time in one row. Estimated time uses the phone pacing settings for the card's hike or ride.
Once a route exists, the card has exactly two rows, the stats and one row of controls
(`PhoneLiveRouteActions.kt`), so it keeps one height while routes are found. The controls are a Point | GPS
start switch (icons only, so Save fits on a 360 dp wide phone), a Hike / Bike icon, a lock icon, a start-over icon and Save route. The Hike / Bike icon finds the
route again as Balanced hike or Touring bike and times it so; it starts on the last new route's choice, is off
while the route is locked, and the saved route keeps it. While the next route is found, the
start-over arrow spins as the loading sign and the hike / bike icon, lock and save are off; there is no status line. Locking
holds the exact preview and pauses new calculations while the user pans, zooms or recenters. Unlocking
resumes routing to the pointer. Start over drops the lock and any picked start, so routing restarts from
GPS to the pointer. Turning Live Routing off clears the lock. The card does not flag a gap between the
route's endpoint and the pointer; the drawn line shows it. Save route stores the preview's GPX in the
Route Library.

Every drawn GPX track, the live route preview included, has a green S marker on its first point and a red
E marker on its last, as on the watch (`PhoneMapGpxEndpoints.kt`). The live recording and the route tools
preview, which has its own A, B and destination markers, get none. A start picked on the map shows the same
S marker while live distance or live routing is on, so the user can check where the tap landed. These
markers go under the other selection markers. While a trip is open in the Trip tab, its own start, night and
finish markers replace them, also on the trip's day files in the Library: a saved track gets no S or E within
25 m of a place where one of the trip's days starts or ends.
