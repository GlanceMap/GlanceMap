# Watch online maps

Online maps on the watch: OpenTopoMap, OpenStreetMap, CyclOSM and Esri World Imagery, chosen in the
first row of the Maps list, whose arrow opens the four maps. Addresses and zoom limits match the phone's map list.

They are part of every build of the watch app. Nothing online is fetched until an online map is chosen, or until
"Auto-switch to online" or "Online routing" is switched on.

## How it works

- The chosen map is still one stored string. `online:<map id>` (`OnlineMap.selection`) takes the place of a file
  path.
- Map settings, Online maps chooses which maps the drop-down lists (`OnlineMapSettings`). All are listed by default,
  and the map in use stays listed so that it can be switched off.
- Map files come first. With "Auto-switch to online" (off by default) `OnlineMapChooser` shows another map while the
  user is outside the chosen map file: the smallest installed map file that covers them, else the online map used
  last. The chosen file returns once they are back. The stored choice does not change, and a map file standing in is
  drawn with the chosen map's theme. The position used is that of the dot on the map, also when its fix is old, so
  the dot never sits on an empty map. Nothing switches while GPS is off. Leaving counts from about 200 m past the
  edge. A file picked by hand stays, even from far away, until the user has been inside it. The area is the file's
  bounding box, which can be larger than what it really covers.
  With no map chosen, the online map used last is shown where no installed map covers the user, so also when no map is
  installed. Where an installed map does cover them, the map stays black: they left it unchosen. Nothing switches while
  the installed maps are being read, or when the area of one of them is unknown.
- `OnlineMapLayerOwner` puts a Mapsforge `TileDownloadLayer` under the tracks and places. Beyond the deepest zoom a
  server has, tiles are enlarged, as the phone does for its overlays.
- `MapRenderer` draws no map of its own then, but still adds hill shading and slope over it. Buttons, taps, settings
  and route tools behave as with a map file.
- "Online elevation" (on by default) fetches the elevation that hill shading, slope, live elevation and 3D need.
  While one of them is on and an online map is shown, `OnlineElevation` builds the 1° areas in view from Mapterhorn,
  one at a time, with the code and into the folders of the normal elevation download. So it is kept, works without
  internet later, serves map files too, and follows the Standard or Detailed choice. It fetches nothing when more
  than four areas are in view. A failed area is tried again after a minute. The Mapterhorn tiles along the edges of the
  latest area are kept for five minutes after the view is complete, in a hidden `.online.tiles` folder, so moving the
  map on to a neighbouring area does not download them again (see `MapterhornSharedTiles` in
  `phone-offline-map-data.md`). That is about 1.7 MB for Standard. If the app closes sooner, they go five minutes
  after the map is next opened, or with the seven-day clean-up of unfinished downloads. Live elevation alone needs only the area at the
  centre, and its height is read from the first downloaded tile (`MapterhornStagedHeights`): each area starts with the
  tile at the centre, so the height does not wait for the other 14 or so. The note on the map counts all missing areas
  together, never counts back, and goes once that height is there. The 3D view starts once the
  area at the centre is there, and waits up to ten seconds for the map position to be restored after a start (it is
  briefly at 0,0). With the switch off, any installed data counts and places without data show the map without terrain.
- "Online routing" (off by default, as in the phone app, because it sends the route's points to brouter.de) lets
  `OnlineFallbackRoutePlanner` ask BRouter's server. Routing files on the watch come first when they cover the route;
  the server answers when they do not, or when they give no route. This works with any map. A loop takes up to three
  requests, each correcting the search radius with the length of the last answer.
  Via ferratas are only left out of hikes by the files on the watch, not yet by the server (`phone-route-builder.md`).
- 3D drapes the online tiles over the terrain (`OnlineTilePixels`), four downloads at a time.
- Hill shading works on online maps whatever the theme: `OnlineData.mapShown` lifts the per-theme limit.
- Themes, map label size, the 3D hiking theme and the zoom-out limit change map files only. Changing one while an
  online map is on the screen opens a pop-up that says so, once per visit of the page
  (`rememberOfflineMapOnlyNotice`). The Theme page has an info button on top, which opens by itself the first time.
- Online maps zoom out to level 1.
- `OnlineTileHttp` stores tiles on the watch for as long as each server's cache headers allow, up to 48 MB in all.
  There is no "save this area": the services do not want mass downloads. A tile that failed is asked for again after
  10 seconds, not at every redraw.
- The credit shows for six seconds on the map and always in the drop-down. Esri also asks for a credit that stays:
  `PermanentMapCredit` keeps "Powered by Esri" along the lower left edge, flat and in 3D, at the same small size
  whatever the text size, once the full credit is gone. Esri wants its data providers' names always visible too; that does not fit and is open.
- The "No map for this area" prompt stays away while an online map is chosen.

## Recording what happens

A full diagnostics capture (Settings, Debugging) also holds `OnlineMap` lines: every tile request with its server,
zoom, connection, time and size, how long each view took to complete, and which map was shown. `event=elevation`
gives the time each elevation area took (`firstTileMs`, `downloadedMs`, and `ms` with the conversion) and its result (`cancelled` when the map moved on before it was finished), and
`RouteTools event=route` where a route was calculated and how long it took. These lines leave out tile numbers, because they would show where
the wearer was; other parts of a full capture may still do so.

The export goes to the phone app like any other diagnostics export.

## Before a public release

Settle the Esri licence (see `online-map-providers.md`), add online routing and elevation on the watch to the privacy policy,
translate the texts, offer the offline map when internet is lost, share the source list and the zoom helpers with the
phone, and use the app's own name in the User-Agent as the phone does.
