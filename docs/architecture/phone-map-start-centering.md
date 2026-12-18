# Phone map start centering

The phone map follows the watch startup-centering rules (`NavigateStartupCentering.kt`,
`OfflineStartCentering.kt` and the offline start-center bookkeeping in the watch `OfflineStartCenterTracker`, owned by `MapViewModel`).
The phone policy lives in `PhoneMapStartCentering.kt`; `CompanionMapScreen` owns the saved state,
and `PhoneMapStartCenterEffects.kt` coordinates the startup effects using that state.
`PhoneMapOfflineStartupActions.kt` coordinates offline map discovery and folder synchronization;
it keeps a source choice made while discovery is running.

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

## GPS-off mode

- The camera centers once per selected offline map and active GPX context. It uses the bounding-box
  center of tracks overlapping the map, falling back to the map center when none overlap.
- Changing the selected map or active tracks creates a new context. The last GPS-off center and zoom
  are remembered and restored when reentering that same context.
- Online map sources have no offline map bounds, so their startup center uses all visible GPX tracks.
- Auto-recenter returns to follow mode after its delay even without a fix, as on the watch.

Real-device validation is required for cold start with and without GPS, with GPX tracks, after
long background periods and when toggling GPS-off mode.
