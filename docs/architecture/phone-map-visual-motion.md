# Phone map visual motion

The phone's 2D Mapsforge and MapLibre maps use the watch's shared visual trajectory and cadence model for display only. A fresh, sufficiently accurate fix with reliable speed and bearing can move the marker between updates; the trajectory eases to a stop after the expected fix interval and has a 12-second maximum horizon. Successive nearby fixes blend into the displayed trajectory. Missing, old or uncertain motion data does not produce predicted motion. The trajectory resets when the map becomes inactive, GPS is disabled or location ownership changes.

The map camera and marker consume the same displayed position. Recording, turn-by-turn guidance and live tracking retain their original location data and request cadence. The 3D terrain renderer continues to use the actual fix. Motion frames run only while prediction or correction is active; follow mode updates at 100 ms and free mode at 250 ms.

Device testing is required to assess visual smoothness, GPS behavior in motion and power use; no battery saving is assumed.

## Zoom buttons

A tap on + or − zooms one level. Holding a button past the system long-press delay zooms continuously instead of repeating whole levels: the map that owns camera commands (the online base map, or the comparison map while it owns commands over an offline base) changes zoom by a fraction every frame, like a pinch. The speed starts at 40% of 3 levels per second and reaches full speed after 400 ms; a late frame advances at most 50 ms. Before this, a hold sent a one-level command every 120 ms through the map screen state, which the offline map applied as instant jumps and the online map as animations that restarted before they ended. The 3D view does not apply holds, so its buttons still repeat whole levels. The feel on a device, especially the Galaxy S8, still needs checking.
