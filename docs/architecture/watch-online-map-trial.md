# Watch online map trial

A trial of one online map, OpenTopoMap, on the watch. It answers two questions before a full feature is built: how
fast tiles arrive over Bluetooth, Wi-Fi and the watch's mobile data, and what downloading them costs in battery.

Only the `onlineMapTrial` build type contains it (`BuildConfig.WATCH_ONLINE_MAP_TRIAL`). That build has its own
application id, so it installs next to the normal app and shares none of its maps, tracks or settings:

    ./gradlew :app:assembleOnlineMapTrial

## How it works

- The chosen map is still one stored string. `online:opentopomap` takes the place of a file path.
- `MapRenderer` is told that no map is chosen, a state it already handles. Hill shading, slope, live elevation and 3D
  are therefore off with the online map.
- `OnlineMapLayerOwner` puts a Mapsforge `TileDownloadLayer` under the tracks and places. Beyond zoom 17, the deepest
  the server has, tiles are enlarged, as the phone does for its overlays.
- `OnlineTileHttp` stores tiles on the watch for as long as the server's cache headers allow (7 days), up to 48 MB.
  There is no "save this area": the service does not want mass downloads. A tile that failed is asked for again after
  10 seconds, not at every redraw.
- The credit shows for six seconds on the map and always in the Maps list.
- The "No map for this area" prompt stays away while an online map is chosen.

## Tests on the watch

Maps, "Speed and battery test":

- Speed: eight mountain views, each loaded from nothing, then again from stored tiles. Reports the time to the first tile
  and to a full view; the second pass shows how much of it is the watch itself.
- Battery: ten minutes along a 15 km path with downloads, then the same path from stored tiles. The difference is the
  cost of downloading. The watch must be off its charger with the screen at a fixed brightness.

Each test asks Android for the chosen connection and says so when there is none. Results are shown on the watch and
written to `Android/data/<application id>/files/online-map-trial/` (`results.txt`, `tiles.csv`). The files hold times,
sizes and connection types, not tile numbers, because those would show where the wearer was.

A computer connected over Wi-Fi keeps the watch's Wi-Fi awake, so disconnect it before a Bluetooth or battery test.

## Before a real feature

Choose from several maps, translate the texts, offer the offline map when internet is lost, share the source list and
the zoom helpers with the phone, and use the app's own name in the User-Agent as the phone does.
