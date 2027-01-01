# Phone map start centering

The phone map follows the watch startup-centering rules (`NavigateStartupCentering.kt`,
`OfflineStartCentering.kt` and the offline start-center bookkeeping in the watch `OfflineStartCenterTracker`, owned by `MapViewModel`).
The phone policy lives in `PhoneMapStartCentering.kt`; `CompanionMapScreen` owns the saved state,
and `PhoneMapStartCenterEffects.kt` coordinates the startup effects using that state.
`PhoneMapOfflineStartupActions.kt` coordinates offline map discovery and folder synchronization;
it keeps a source choice made while discovery is running.

## Last place

- `PhoneMapLastPlace.kt` saves the camera's place and zoom, on this phone only, whenever the app is left. The next
  start opens there, north-up and in follow mode, and moves to the location with the first usable fix.
- Without a last place the camera is the world view, `defaultPhoneMapCamera`. It is covered while a position can still
  come (see below) and is never saved, also where a tall window has moved it up or down.
- A map left farther out than about a 1 km scale takes the usual start scale when that first fix moves it, unless the
  user has moved it before. After a start with the world view the first position also takes it when the user moved the
  map first and then taps the centre button.

## Location fixes

- The map starts in follow mode. Follow mode centers the camera on every usable fix.
- Until this map session has accepted a fix, a fix older than the marker freshness window
  (`phoneMapMarkerFreshnessMaxAgeMillis`) is ignored for the marker and the camera. This drops
  an old Android last-known location on cold start, as the watch drops a stale pre-wake fix.
- Once a fix has been accepted, the last fix stays the retained position when the app returns from
  the background, until a newer fix arrives. Turning GPS off ends the session.
- The compass still uses the raw fix for magnetic declination.

## GPS on

- A usable fix centers follow mode on the location; a first fix does not force a detached camera to follow.
- If no fix arrives after 15 seconds, the map may center once on active GPX tracks overlapping the
  selected offline map, or on that map's center. With no selected offline map it uses the active GPX center.
- A user pan or accepted location cancels this startup fallback. GPX tracks are not fitted to the screen.

- This wait and its fallback only run at a start without a last place. Meanwhile `PhoneMapStartCover.kt` lays a plain
  screen over the map, so the world view, or an offline map's own start, is not seen first. After 2 seconds it says that
  the position is being looked for. It goes when the map shows the first position at the start scale, when the user
  moves the map, or when the 15 seconds are over, and does not come back in this session. Touches reach the map below.
- On a fresh install the app asks for location while the map starts. `LocalPhoneLocationExpected` tells the map that the
  answer is still open, so the cover is there from the first frame; the 15 seconds only start with the permission.
- When the user refuses location there is nothing to wait for: the cover goes and the map takes its fallback at once.
  In GPS-off mode there is no cover.
- With no track or offline map to centre on, the fallback leaves the world view on screen. A track is shown at the start
  scale, not at the world view's zoom.

## GPS-off mode

- The camera centers once per selected offline map and active GPX context. It uses the bounding-box
  center of tracks overlapping the map, falling back to the map center when none overlap.
- Changing the selected map or active tracks creates a new context. The last GPS-off center and zoom
  are remembered and restored when reentering that same context.
- Online map sources have no offline map bounds, so their startup center uses all visible GPX tracks.
- Auto-recenter returns to follow mode after its delay even without a fix, as on the watch.

Real-device validation is required for a fresh install (location allowed and refused), cold start with and without GPS, with GPX tracks, after
long background periods and when toggling GPS-off mode.
