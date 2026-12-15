# Opening GPX files on the phone

A GPX opened or shared from another app opens a bottom sheet (`gpxopen` package) instead
of going straight to Send to Watch. Other file types, such as `.map`, and mixed shares
still go to Send to Watch. The sheet opens at full height in every state (loading, unreadable,
ready), so it never grows or flickers while open; the options scroll and the action row stays at
the bottom.

## Flow

1. `MainActivityMobile` checks the incoming files off the main thread. When all are GPX it
   calls `PhoneGpxOpenViewModel.open`. An intent delivered again by rotation, process
   restore or Recents does not reopen the sheet.
2. `PhoneGpxOpenReader` reads each file without storing anything: points, waypoints,
   figures, the file name a transfer would use, and the Library route with exactly the
   same content, if any.
3. The sheet offers **Save to Library** and **Send to Watch** as two ticks.
   `phoneGpxOpenPlan` decides what the main button does. The ticks and Show on map are
   remembered; the folder and activity are not.
4. Confirming stores files first, then `PhoneGpxOpenHost` applies folder, activity and
   visibility, and finally starts the transfer or frames the route on the map.

## Rules

- A file already in the Library is never saved again unless **Save a second copy** is on.
- With **Show on map** off, the route is imported without becoming the Library selection,
  because a newly selected route is turned on automatically.
- `PhoneMapGpxViewModel.setVisible` records the choice by id, so it also holds for a route
  the map list has not loaded yet.
- The watch row is hidden when no watch is known or the Watch switch is off, and disabled
  while no watch is reachable or a transfer runs. A remembered tick is then ignored.
- **Send** in the sheet starts the transfer at once (`FileTransferViewModel.sendOpenedGpx`).
  Files saved with their waypoints left out are sent without extracting POIs.
- A GPX of waypoints only is saved as a POI file, as from the POIs tab.

## Just look

The files stay in `PhoneGpxOpenViewModel` and are drawn as a temporary overlay. Tracks are
split into dashes geometrically, so every map renderer shows them dashed. Waypoints of a
GPX without a track appear as POIs, which turns the POI layer on. The place card offers
Send and Save; closing it removes the files. Guidance needs a saved route and is not
offered. Opening another GPX replaces the preview.

Framing uses one camera command with a computed zoom (`requestTrackTarget`), so MapLibre,
Mapsforge and the 3D view behave alike.
