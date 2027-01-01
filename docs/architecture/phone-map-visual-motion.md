# Phone map visual motion

The phone's 2D Mapsforge and MapLibre maps use the watch's shared visual trajectory and cadence model for display only. A fresh, sufficiently accurate fix with reliable speed and bearing can move the marker between updates; the trajectory eases to a stop after the expected fix interval and has a 12-second maximum horizon. Successive nearby fixes blend into the displayed trajectory. Missing, old or uncertain motion data does not produce predicted motion. The trajectory resets when the map becomes inactive or fully covered by a panel (see `phone-map-visible-area.md`), GPS is disabled or location ownership changes.

The map camera and marker consume the same displayed position. Recording, turn-by-turn guidance and live tracking retain their original location data and request cadence. The 3D terrain renderer continues to use the actual fix. Motion frames run only while prediction or correction is active; follow mode updates at 100 ms (33 ms at 5 m/s or more) and free mode at 250 ms.

Device testing is required to assess visual smoothness, GPS behavior in motion and power use; no battery saving is assumed.

### Differences from the watch, and the capture line

The phone shares the watch's trajectory and cadence classes but not its marker motion controller, which decides what the trajectory receives. The phone moves the marker ahead only when the fix itself reports a speed between 0.35 and 85 m/s with a speed accuracy better than that speed, plus a bearing no worse than 45°. On top of the shared trajectory, the watch keeps a GPS speed unless its accuracy is worse than max(1.5 m/s, 75% of the speed). When the GPS gives no usable speed or bearing, it derives a walking speed and bearing from the previous fix, and it can carry the last bearing forward. It also detects confirmed stops, rejects outlier jumps, holds stationary jitter and spreads corrections over most of the GPS interval. Whether these differences explain the phone's stop-and-go movement has not been measured.

### Vehicle speeds

To keep the marker, and the map following it, moving smoothly on a bike, in a car or on a train, the phone adapts its display-only motion to speed and to how often fixes actually arrive. Walking keeps its earlier behaviour unless fixes arrive more slowly than requested.

- **Speed limit:** prediction runs up to 85 m/s (about 300 km/h) instead of 25 m/s.
- **Prediction horizon:** it covers the average of the last four fix intervals of up to 15 s each when that is longer than the requested interval, up to 8 s. Fixes every 5 s on a 2 s request keep the marker moving for 7.5 s instead of stopping after 3 s and then jumping.
- **Blend limit:** the marker glides to a new fix within 50 m as before, or within 1.5 times the distance covered over the prediction horizon at the current speed, up to 600 m. That speed is the reported speed or, when that is not used, the speed between the two fixes, capped at 85 m/s.
- **Catch-up:** the shared trajectory's catch-up limit is now a parameter. The watch keeps 4 m/s; the phone uses the current speed when that is higher.
- **Corrections:** from 5 m/s (18 km/h) they are spread like the watch over 75% of the interval, 1.2 to 2.4 s, instead of a fixed 1.2 s.
- **Frame rate:** while following at 5 m/s or more, the marker and camera update about every 33 ms instead of every 100 ms.

The 33 ms rate redraws the map about 30 times a second at speed, so rendering cost and battery use on the Galaxy S8 must be checked. The motion summary also reports `horizon_expired` (fixes that arrived after the marker had stopped moving ahead) and `effective_interval_avg_ms`. None of this has been tried in a vehicle yet.

While a phone debug capture runs, `PhoneMapMotion event=marker_motion_summary` reports every 10 seconds, and when the capture stops: the fixes received, how many let the marker move ahead and why the others did not (`blocked_*`), and how many the watch's rules would have moved ahead (`watch_would_predict`). It also reports how many fixes were blended or jumped to, with the largest distances, the fix interval, and average speed, speed accuracy, bearing accuracy and position accuracy. `watch_would_predict` is an approximation that leaves out the watch's stop detection, outlier rejection and bearing carry-over. The line contains no coordinates.

## Zoom buttons

Map settings can show both buttons, hide both, or hide only + or only −. A tap on + or − zooms one level. Holding a button past the system long-press delay zooms continuously instead of repeating whole levels: the map that owns camera commands (the online base map, or the comparison map while it owns commands over an offline base) changes zoom by a fraction every frame, like a pinch. The speed starts at 40% of 4 levels per second and reaches full speed after 400 ms; a late frame advances at most 50 ms. Before this, a hold sent a one-level command every 120 ms through the map screen state, which the offline map applied as instant jumps and the online map as animations that restarted before they ended. The 3D view does not apply holds, so its buttons still repeat whole levels. The feel on a device, especially the Galaxy S8, still needs checking.

The zoom buttons and the centre button look 40 dp large but answer taps in a larger square around them
(`Modifier.phoneMapTouchArea`): 56 dp for + and −, which reaches exactly to the touch area of the button nearest to
them, and 60 dp for the centre button. Their places and the space around them do not change.

## North indicator

Tapping the north indicator (`PhoneMapNorthIndicator`, a 48 dp round button) turns the map back to north-up through `PhoneMapUiState.faceNorth()`. In heading-up mode it switches to north-up and keeps following the location. On a map turned by hand in free mode it turns the map to bearing 0 and keeps the centre, zoom, tilt and free mode. An offline map does what the offline map mode button does. A map that is already north-up and not turned does not change. The online map and the 3D view leave a free camera where it is, so a turned free map also gets a `PhoneMapCameraCommand` with `northUp`: MapLibre animates the bearing to 0, the 3D view sets heading 0 and keeps its tilt, and the offline map rotates to 0 without changing zoom. The watch's compass is not tappable. The tap still needs checking on a phone online (following and free), offline and in 3D.

### North lock

A long press on the north indicator turns the 2D map north-up and locks it there; another long press unlocks it and leaves the map north-up. While locked, a two-finger twist, heading-up (the map mode button's second state) and programmatic moves cannot turn the map; zoom, pan, tilt and location follow work as before, and the location marker still turns with the phone's heading. A tap on the locked indicator does nothing.

- **State:** the choice is `PhoneMapSettings.northLocked` (`north_locked` in the phone map preferences), read in `load()` before `loadStored()` saves without it. `PhoneMapNorthLock` copies it to `PhoneMapMode.northLocked`, the lock in effect, whenever the two differ: at start, after a flyover restores an earlier mode, and when 3D opens or closes. `PhoneMapMode` refuses every bearing and heading-up while locked.
- **Renderers:** Mapsforge takes bearing 0 from the compass presentation, stops its rotation detector and drops pending rotation reports. MapLibre (online and MBTiles) turns off its rotate gesture and moves to bearing 0 when the lock takes effect, also on a free camera (`PhoneMapMode.holdsBearing`). Camera copies between the base and comparison maps are north-up too.
- **3D view:** it keeps its own camera, so the lock is suspended there, without icon or long press, and returns with the 2D map. A 3D flyover therefore still turns; a 2D flyover never turned the map.
- **Indicator:** it shows a small lock on its rim and points straight up instead of following the phone's heading. It stays visible whatever the north indicator setting, also in full screen, because it is the only way to unlock. TalkBack reads "North locked" and names the long press.

The gestures and the look of the lock still need checking on a phone.

## Two-finger zoom on the online map

The online map (MapLibre) pinches like the offline map (Mapsforge 0.30, which sets no pivot and ignores scrolls and flings until the next first finger goes down), in follow mode and while browsing:

- **Zoom centre:** once two fingers are down, `uiSettings.focalPoint` is the centre of the visible area, derived from the map padding that the marker anchor and covering panels set. A pinch and a two-finger twist therefore turn and zoom around that centre, not around the fingers, so zooming straight into a spot under the fingers is no longer possible. Follow mode keeps the centre at all times. While browsing it is cleared again when the last finger lifts (`phoneMapUsesCenteredFocalPoint`).
- **No drift:** `PhoneOnlineCenteredGestures` disables MapLibre's `moveGestureDetector` and its fling (which MapLibre runs outside the move detector) from the second finger until the SDK has processed the last finger's lift (`PhoneMapCenteredTouchSequence(locksWhileBrowsing = true)`). Fingers drifting sideways do not move the map, and the finger left after a pinch does not pan or fling. A one-finger pan that starts after every finger has lifted pans and flings as before. Because the move detector never reports a locked translation, a browsing pinch reports no user pan to `ObserveOnlineUserPan`; `shouldSuppressPan` still only matters in follow mode.
- **No momentum:** MapLibre's scale and rotate velocity animations are off, so the map stops zooming and turning when the fingers lift, in every mode. The one-finger fling keeps its momentum.
- **Double tap:** MapLibre zooms a double tap around the fixed focal point when one is set. While browsing, none is set outside a pinch, so a double tap still zooms on the tapped point, and a double-tap-drag (quick zoom) still zooms around the middle of the map view as before. In follow mode both use the visible centre, as before.
- **Unchanged:** rotation thresholds (`phoneMapRotationActivationDegrees`), and the offline map, which keeps its own lock only in follow mode. A follow-mode pinch whose twist detaches the map from the location now keeps zooming around the visible centre until the fingers lift, instead of switching to the fingers mid-gesture. In follow mode the finger left after a pinch can no longer fling the map away from the location either.

The base and comparison online renderers use the same gesture handling, and the comparison map still follows the camera of whichever map owns commands. The feel on a device, especially the Galaxy S8, still needs checking.

## Rotation at the end of a pinch

A pinch is never perfectly straight, so past the rotation threshold (3°, or 8° in north-up while following) its twist turns the map. The offline map (Mapsforge) turns at once, but each bearing reaches the map screen state later: `PhoneMapsforgeRotationGestureTracker` reports a bearing once it moved at least the 0.5° sync tolerance, `publishUserCameraInput` posts the report, and the state comes back through recomposition. When the fingers lifted, the release render applied the state's older bearing, then the queued reports turned the map forward again: a visible jiggle.

`PhoneMapUserRotationEcho` keeps the bearings reported during a rotation, in order, from the moment they are posted. When the fingers release the rotation, the view also reports the bearing they left if it differs from the last report. While a requested bearing (`compassPresentation`, or the comparison camera override) equals one of those reports other than the last, within the 0.5° tolerance, the state is lagging behind the fingers: the map keeps its current bearing, and the reports before the matched one are dropped. Once the state shows the last report, or asks for a bearing that matches no report (compass, the north-up button, a camera command), the request applies as before and the reports are cleared. The bearing at the start of the rotation is not tracked, so a state that never receives the rotation (for example while the comparison owns follow) still turns back as before. In the unlikely case that a new request coalesces with the last reports before any recomposition and lies within 0.5° of an earlier report, it waits for the next bearing change in the state.

The online map (MapLibre) reports every rotation step synchronously to the state, so its state does not lag behind the fingers. Its remaining source of a late turn was the rotate velocity animation, which kept turning the camera after release without reporting it; that animation is now off (see above). The rotation thresholds, the 0.5° tolerance and the location-follow detaching rules are unchanged. The feel on the Galaxy S8 still needs checking.

## GPS ring on the map mode button

The map mode (recenter) button shows the watch's GPS ring, with the same rules and colours as the watch's recenter button. A fix is late once it is older than the expected interval plus half of it, at least 3 seconds (3 s while following, 15 s while browsing). With a fresh fix no worse than 12 m there is no ring; a fresh fix worse than 12 m shows an orange caution ring at once. Without a fresh fix the ring pulses light blue every 420 ms while the map is resumed, turns orange after 12 seconds and red (lost) after 30. A missing location permission shows red at once, as the watch does for unsatisfied location settings, and turning location off removes the ring. The ring is separate from the marker colour, which keeps its own freshness rule of three expected intervals, between 10 and 30 seconds. How the ring looks and how often it shows on a real phone still needs checking on the Galaxy S8.

## GPS accuracy circle

With Maps settings > GPS accuracy circle on, every map draws a circle of the shown fix's reported accuracy around the location marker, in the same blue fill (`argb(42, 25, 118, 210)`) with a 1.5 dp outline (`argb(160, 25, 118, 210)`); the colours and the rules are in `map/overlays/PhoneAccuracyCircle.kt`. A circle whose radius on screen would not reach past the marker is not drawn, so a visible circle always means "the position could be off by this much". The marker radius is the dot's outer edge or the triangle's farthest corner at the shared marker scale (about 7.3 dp and 13.2 dp), not the compass cone.

- **Online (MapLibre):** the LocationComponent's own accuracy circle has a colour and an opacity but no outline, so it is turned off (`accuracyAlpha(0)`) and `SynchronizeOnlineAccuracyCircle` draws a 64-point GeoJSON polygon as a fill and a line layer, below the location component's layers. It follows the shown fix, is emptied and hidden when the setting is off, the marker is hidden or there is no fix with an accuracy, and is added again after a style reload (`styleReplayKey`). Instead of checking each camera move, each fix sets the layers' minimum zoom to the zoom at which the circle reaches the marker's edge (`phoneAccuracyCircleMinZoom`), so MapLibre hides it while zoomed out. The puck, the cone and the marker are unchanged.
- **Offline (Mapsforge):** `PhoneOfflineAccuracyCircle` is the earlier Mapsforge circle with the shared outline width (it was 2 px). Each frame it compares its radius with the marker at the zoom shown, so zooming hides or shows it without a new fix.
- **3D:** see `experimental-phone-worldwind-3d.md`.

The visual-motion trajectory moves the marker between fixes, while the online and offline circles stay on the last fix, so the marker can sit slightly off the circle's centre while moving fast. How the circle looks on a real phone still needs checking on the Galaxy S8.
