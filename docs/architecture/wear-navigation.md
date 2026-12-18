# Wear Navigation Architecture

This document describes the watch-side navigation feature in `:app`.

## Goal

`NavigateScreen` is the entry experience on Wear. It combines:

- live location tracking,
- compass-based orientation,
- offline map rendering,
- GPX overlays and inspection,
- battery-sensitive behavior (ambient mode, tracking controls).

## Package Layout

Main package:

- `app/src/main/java/com/glancemap/glancemapwearos/presentation/features/navigate`

Key files:

- `NavigateScreen.kt`: top-level orchestration and UI wiring.
- `NavigateContent.kt`: on-screen controls and `MapView` interaction layer.
- `NavigateGesturePolicy.kt`: pure rules for map gestures (pan slop, pinch, double tap, long press) and the time chip.
- `screen/NavigateGuidanceSideEffects.kt`: guidance side effects after the ambient return (adaptive turn-by-turn screen-off GPS interval, active-hike publishing).
- `screen/NavigateStayFlowState.kt`: Stay (keep-app-open) flow owner, created before the ambient return: the setting, the location/notification permission requests it triggers, and its two explanation dialogs.
- `screen/NavigatePoiTapPopupState.kt`: POI tap popup owner (tapped marker, popup text, expansion, scroll-paused timeout) and its focus-target and timeout effects.
- `screen/NavigateTimeChip.kt`: centered time/recording chip at the top of the map and its clock and tap policies.
- `MapOverlays.kt`: GPX lines/markers and inspection overlays.
- `NavigateEffects.kt`: orientation/rotation map effects.
- `effects/NavigateCompassEffects.kt`: compass lifecycle + low-power mode coordination.
- `effects/NavigateCalibrationEffects.kt`: calibration prompt state machine.
- `effects/NavigateLocationEffects.kt`: location fusion, marker updates and wake anchors.
- `effects/NavigateGpsIndicatorState.kt`: GPS indicator rules (fresh, stale or lost, and how it is shown).
- `effects/NavigateInteractiveStaleRefresh.kt`: when an interactive screen asks for a fresh fix.
- `NavigateViewModel.kt`: UI mode/zoom/calibration state.
- `LocationViewModel.kt`: binding bridge to `LocationService`.
- `motion/LocationFusionEngine.kt`: extrapolation and smoothing engine.

## Data Flow

1. `NavigateScreen` subscribes to settings and feature state (`SettingsViewModel`, `NavigateViewModel`, `GpxViewModel`, `MapViewModel`).
2. `LocationViewModel` exposes location updates from `LocationService`.
3. `effects/NavigateLocationEffects.kt` fuses GPS + heading and drives marker/map centering state.
4. `MapOverlays.kt` renders GPX + inspection UI on top of `MapView`.
5. `NavigateContent.kt` handles user gestures (pan/zoom/recenter/menu/toggles) and sends intent callbacks to viewmodels.

When foreground location permission is missing, continuing first-run setup or choosing Later on the navigation screen enables the existing GPS-off mode. The user can turn GPS back on from the home menu. If location permission is missing, the home menu explains the permission and requests it before enabling GPS.

Map focus mode is retained by the Navigate destination's `NavigateViewModel`, so returning from the menu restores the focused map. Full-screen recording and guidance dashboards temporarily take visual precedence without clearing map focus; the mode ends only when the user explicitly exits it.

Optional full-screen auto-mode is off by default. While the interactive map is in normal mode, it enters map focus after the configured idle delay (1–20 seconds, default 5). Touch and rotary interaction restart the delay; the countdown is suspended while a touch is held, the map is not interactive, or a dashboard or map workflow is open. Exiting map focus starts a fresh countdown. The setting does not keep the screen awake.

When auto-recenter is enabled, panning starts an idle countdown. Touching the navigation screen suspends the countdown while any pointer is held; after release it starts again at the configured delay. Offline mode continues to disable automatic recentering.

## Responsibilities

`NavigateScreen.kt` should remain an orchestrator:

- collect state,
- call side-effect composables,
- pass final state/callbacks into `NavigateContent`.

Effect files under `navigate/effects` should remain focused and side-effect-only.  
Domain math and geometry should stay outside UI composables where possible (`motion/`, overlay helpers).

## Extension Guidelines

- Add new side-effect behavior to `navigate/effects` instead of growing `NavigateScreen.kt`.
- Keep map drawing code in `MapOverlays.kt` (or dedicated overlay helper files).
- Avoid service calls directly from UI widgets; route through viewmodels/callbacks.
- Maintain compile-time safety by centralizing route/state constants and avoiding string duplication.

## Additional Contributor Docs

- `docs/compass/ARCHITECTURE.md`
- `docs/compass/CONTRIBUTING.md`
- `docs/compass/THRESHOLDS.md`
