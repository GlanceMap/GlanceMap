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
  chooses its GPX in the GPX tools panel, which then closes. Coordinates and the modify tools stay in that panel.
- The last mode that starts on the map is remembered (`PhoneRouteToolsPreferences`).
- Deleting, closing, Back and changing mode ask first once there are two points.

## Routing choices

Settings > GPX creation is the one place for them: route type, online routing, flatter routes, forest paths,
ferries, the live routing fallback and the advanced hike tuning. They live in the `phone_route_tools` store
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

The card's gear opens GPX creation in the bottom panel, under the route that stays on the map
(`openGpxCreationSettings`). The view model listens to both stores, so each change routes the draft again at
once. Back from that page returns to the map and the unfinished route (`MapToolPanelState.openedOnSection`).
The old GPX list panel is gone: routes are managed in the Library, and a `MapTool.GPX` panel without route
discovery leads there.

## Draft lifetime

The draft belongs to the view model, so opening Library, Layers, settings or Add POI, or leaving the map, keeps
it. Other map prompts hide the builder until they finish. The draft ends when it is saved, deleted or closed,
or with the app process. A mode that lives in the GPX tools panel still ends when the panel closes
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

The saved card then offers Rename and Open in Hike.
