# Phone route builder

A route is built on the map, without a panel: a small card below the top controls and three buttons above the
toolbar. The UI is in `PhoneRouteBuilder.kt` and `PhoneRouteBuilderModes.kt`. `PhoneRouteBuilderHost.kt`
connects it to the map screen, and `PhoneRouteToolsViewModel` owns the state.

## On the map

- **Card:** the mode and point count (tap to change mode), settings, delete and close, then distance, ascent,
  descent and time in one row. Before the second point it shows what to place. Routing errors appear there
  with Retry. It gives its place to a place, search or measurement card. The mode menu also holds Back to start
  and Reverse direction for a multi-point route, and Plan across days.
- **Buttons:** undo, add (under the crosshair), save, in a row just above the map mode button, which stays
  available to recenter. Undo and add stay available while the route is calculated.
  A tap on the map also adds a point. While a portrait panel leaves too short a strip of map for them below the
  card, they are hidden until it closes (`routeBuilderControlsFit`).
- **Points:** a green start dot, white in-between dots and a numbered last point. Every point-selection marker
  keeps a constant size on both renderers.
- **Modes:** multi-point, to a destination, A to B and extend use the same card and buttons. Extend first
  chooses its GPX in the Route tools panel, which then closes. Coordinates and the modify tools stay in that panel.
- **Hike | Bike:** one icon with an arrow beside the mode on the card's first row (`PhoneRouteActivityMenu`), so the
  card stays two rows high. Its list names both with the route type each uses from Settings > Route creation; the
  type in use also stands before the hint until there is a route. A change routes and times the draft again, and the
  route is saved in the Library with it. The panel shows the choice as a switch (`PhoneRouteActivityChoice`) for
  Coordinates and the modify tools. A route picked to extend or modify brings its own choice.
- The last mode that starts on the map and the last Hike | Bike of a new route are remembered
  (`PhoneRouteToolsPreferences`).
- Deleting, closing, Back and changing mode ask first once there are two points.

## Routing choices

Settings > Route creation is the one place for them: route type, online routing, flatter routes, forest paths,
ferries, the live routing fallback and the advanced hike tuning. Hike | Bike at its top only picks which of the two
sets is shown and edited; forest paths and the advanced tuning are for hikes only. They live in the `phone_route_tools` store
(`PhoneGpxToolPreferences`) and, for online routing, in the general settings. The builder only reads them
(`PhoneRouteToolsPreferences.loadOptions`), so it can never save a style over the one chosen there.

Online routing is the one switch shared with live routing, off by default; a phone keeps it on if Online routing
had been switched on by hand or live routing's former online fallback was on. Off, routing uses the routing
files (`.rd5`, 5° each) on the phone, and when files are missing the card offers **Download files**, which opens the map's offline download dialog
with routing ticked (then **Retry** takes its place), and **Go online**, which turns the switch on and routes again. With it on, a request whose
waypoints' box lies inside routing files on the phone is routed with them first, and BRouter online only answers if
that fails (no route found, or the route leaves the files); otherwise it goes online as before
(`PhoneRoutingSource.kt`). A December 2026 capture had the hosted server stop a multi-point route with
HTTP 400 (`thread-priority-watchdog`) while the area's files were on the phone. The phone's bundled profiles stand
in for the server's, so the same points can route a little differently offline. Each request logs
`[PhoneRouting] event=route source=offline|online|offline_then_online points=… duration_ms=… result=ok|failed|cancelled`,
without coordinates or server text.

Hiking and bike routes avoid via ferratas, whatever the style or SAC limit; there is no setting for it. The rule is in
the bundled profiles and serves both apps. `hiking-mountain.brf` has it from BRouter 1.7.11
(`via_ferrata_scale_limit = -1`, without that version's changed access rules). The five bike profiles forbid the same
ways; that line is our own, BRouter's bike profiles do not have it. What it covers depends on the data:

- A way mapped as `highway=via_ferrata` is avoided with any routing file.
- A ferrata mapped as a path that only has `via_ferrata_scale` needs a routing file built with BRouter's tag table
  11.3. In December 2026 brouter.de still built its files with 11.2. The bundled `lookups.dat` is already 11.3 (BRouter
  commit `a53f1228`, which puts back an entry order that 1.7.11 had changed) and reads older files as before.
- BRouter online uses the server's own profiles. In December 2026 those had no via ferrata rule yet.

If a ferrata is the only way to a point, BRouter ends the route at the nearest place it can reach, as it does for
any point it cannot reach.

The card's gear opens Route creation in the bottom panel, under the route that stays on the map
(`openGpxCreationSettings`). The view model listens to both stores, so each change routes the draft again at
once. Back from that page returns to the map and the unfinished route (`MapToolPanelState.openedOnSection`).
The old GPX list panel is gone: routes are managed in the Library, and a `MapTool.GPX` panel leads there.

## Draft lifetime

The draft belongs to the view model, so opening Library, Layers, settings or Add POI, or leaving the map, keeps
it. Other map prompts hide the builder until they finish. The draft ends when it is saved, deleted or closed,
or with the app process. A mode that lives in the Route tools panel still ends when the panel closes
(`phoneRoutePanelAction`).

## Routing

`PhoneRouteDraftRouter` routes one section between two points at a time and keeps each result for the draft's
lifetime. Adding a point calculates one section, undo calculates none, and a section in progress continues when
another point is added. A changed style, elevation, ferry, hike tuning or online choice is part of a section's
key, so it calculates every section again. A section that is not routed yet is drawn straight; it never counts in the totals.
A multi-point route has at most 100 points.

A route to a destination starts at the location known when the destination was placed, or at the first fix after.

## Saving

Save writes the exact points shown on the map. They are not routed again, so the saved route matches the preview.
Sections are read back from BRouter's GPX to keep its turn hints. Only the last section keeps its "arrive" hint.
Hints are written for new routes; extended and modified routes are written without hints, as before, because a
changed or reversed line can contradict them. BRouter's from, via and to waypoints are not saved.

The saved card then offers Rename and Open in Activity.

## Snap to trails

A recorded activity in the Library has **Snap to trails** under its details' other actions
(`library/LibrarySnapToTrailsButton.kt`): a recording in the Library, a recording from the chosen GPX folder, or a
GPX received from the watch. A received GPX is checked when it is read and refused with a short message if it is a
planned route (no activity statistics and no times). It turns the GPS recording into a clean planned route that
follows the trail network, and saves it as a **new** route in the Library: the recording, wherever it is, is never
changed.

The work is pure functions in `map/routetools/PhoneSnapTrails.kt` and `PhoneSnapTrailsGeometry.kt`, run by
`PhoneSnapTrailsViewModel` off the main thread. Every threshold is in `PhoneSnapTrailsThresholds`; change it and
this section together.

1. **Via-points.** The recording is cut at every turn sharper than 60° (direction measured over 25 m before and
   after, at the turn's sharpest point, never within 30 m of the previous via or the end), otherwise every 150 to
   250 m, at the sharpest bend over 15° in that window or nearest 200 m. Start and end are always vias. Vias at
   turns and switchback apexes keep each leg inside the corridor walked.
2. **Routing.** With the routing files of the recording's area on the phone, each leg between two vias is routed on
   its own (`PhoneBRouterRoutePlanner.createOfflinePreview`), even with Online routing on. Where a file is missing,
   the card offers to download it or to go online, which turns on the Online routing setting; once that is on, it
   does not ask again. Online (`PhoneSnapOnlineRouting.kt`) one request carries 40 legs, about 8 km, as via-points,
   and the answer is cut at them again, because one recording has hundreds of legs, too many requests for the free
   hosted server. A request without a route is asked in halves until the one leg that cannot be routed is alone.
   Requests follow each other, at most 30 for one recording; legs left over are kept as recorded. Any other failure,
   such as no internet, stops with a message. No `[PhoneRouting]` line is logged. The style is Settings >
   Route creation's for the recording's Hike or Bike type as the Library shows it (a bike recording never uses a hike
   style, nor the reverse: it then falls back to trekking bike or balanced hike). Hike is the default.
3. **Acceptance.** A routed leg is used only if no part of it lies more than 35 m from the recorded leg and no part
   of the recorded leg lies more than 35 m from it (both lines sampled every 10 m), and it is at most 1.3 times the
   recorded length plus 15 m. Otherwise, or when BRouter finds no route, the recorded points of that leg are kept:
   off-trail pieces, summits and detours stay as walked, and a shortcut across a switchback is refused because the
   apex is far from it. The result never takes another way than the one walked.
4. **Joining.** Legs are joined in order; points closer than 0.5 m to the previous one are dropped. Routed points
   keep BRouter's elevation (from its elevation data); a routed point without one takes the nearest recorded
   point's. Kept legs keep the recorded elevation. Times, turn hints and segment breaks are dropped.

If a routing file the recording's box spans is missing, the Library card asks first and offers **Download files**
(the map's offline download dialog, as the route builder's) and **Continue**, which checks the files again and
snaps. While legs are routed the card shows progress and Cancel. The preview draws the recording faded grey with the
snapped route over it, and the card shows distance, ascent, descent, time and the share on trails by distance
("92% on trails": never 100% while anything is kept, never 0% once anything snapped). The map above the panel frames
the route and the recording once, when the preview appears (`map/PhoneMapPreviewEffects.kt`). **Save** writes
`<recording name> (snapped)` as a planned route without timestamps, files it in the folder the recording shows in,
in the Library, with the same Hike or Bike type (for a folder or received GPX, the Library's Hike/Bike choice for
it, Hike by default), and selects it; **Cancel** saves nothing. If no leg can be snapped, or reading the recording
fails, a short message says so and nothing is saved.

The debug capture gets one line per run, without coordinates:
`[PhoneSnap] event=snap result=ok|missing_data|no_trails|not_recording|cancelled|failed activity=hike|bike`
followed by `points_in=… legs=… online_requests=… (online only) snapped_legs=… kept_far=… kept_long=… not_routed=… points_out=… snapped_pct=…
routing_ms=… duration_ms=…`.
