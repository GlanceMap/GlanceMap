# Architecture Index

This folder documents the watch-side architecture and major runtime flows.

## Documents

- `wear-navigation.md`
  - Navigation screen orchestration, map overlays/effects, and state flow.

- `wear-location-service.md`
  - Watch location service, update policy, activity tracking, telemetry, notifications.
  - High-level service/runtime flow and package boundaries.

- `wear-transfer-service.md`
  - Watch transfer handling (Data Layer + channel + LAN HTTP), session state, lock policy.

- `trailcore.md`
  - Shared, platform-neutral trail geometry boundary used by the phone and watch.

- `active-hike-sync.md`
- `todays-hike-weather.md`
  - Watch-owned live navigation snapshot shared with the companion dashboard.
- `live-conditions-investigation.md`
  - Companion radar and thermal-anomaly layers, source terms, timestamps and limitations.
- `weather-map-overlay.md`
  - Forecast rain, snow and storms on the phone map, the time bar and the route coloured by its weather.
- `activity-elevation-profile.md`
  - Corrected distance, grey gap connectors, loading, and display sampling for saved activities.

- `phone-app-structure.md`
  - Phone app layers, where state and code go, naming conventions and size limits. Read before adding or splitting phone UI.

- `phone-offline-map-data.md`
  - Per-map elevation and routing downloads and their recovery path.

- `phone-offline-map-feature-identify.md`
  - Tapping named features drawn on the phone's offline map.

- `gpx-open-sheet.md`
  - Opening or sharing a GPX to the phone: overview, Library, watch, and Just look.

- `phone-debug-capture.md`
  - Reading a phone debug capture whose process ended: crash lines, memory warnings and the resume gap.

- `phone-gps-chip-capture.md`
  - Debug capture of how often the phone's GPS chip wakes, for example while only the watch
    records.

- `phone-clock-format.md`
  - The profile's 12/24-hour time format and where displayed times use it.

- `phone-hike-checkpoint-callout.md`
  - Tapping a hike checkpoint flag on the phone map: live distance, climb, time and ETA.

- `phone-map-new-button.md`
  - The toolbar's New button: record, add a POI, or create a route.

- `phone-route-builder.md`
  - Building a route on the phone map: the card, the buttons, section-by-section routing and saving.

- `phone-route-library.md`
  - The Library's Routes tab: preset folders, their colours and automatic sorting, filter chips, the route
    menu, and trip folders.

- `trip-library-link-plan.md`
  - Trips to Library: day GPX and night POI folders, the one-way sync, the delete popup and the map rule.

- `wear-complications-watch-face-plan.md`
  - Proposal: GlanceMap complications on any watch face, then a GlanceMap Watch Face Format face.

- `phone-map-popups.md`
  - The four phone map popup standards: place, prompt, result and notice cards.

- `phone-map-visible-area.md`
  - Full-height map renderers under the docked portrait panel and how they centre on the visible area.

- `phone-layer-panel.md`
  - Layers panel shortcuts, quick map switching, two-map comparison and the on-map blend slider.

- `watch-route-sync.md`
  - Watch GPX transfers into Routes, and watch activity sync: listing, choosing and automatic import.

- `phone-poi-library.md`
  - POI sections, category drill-down and per-category visibility on the phone.
- `recording-gpx-metadata.md`
  - Recorded GPX metadata, auto-pause restart recovery and GPS-gap segment rule.

- `recording-sensor-pipeline.md`
  - Sensor ownership, freshness, callback/publication diagnostics and SmartTrack motion evidence.
- `recording-health-services.md`
  - Experimental capability-gated health metrics, foreground ownership, batching and diagnostic builds.

## Location Contributor Docs

- `docs/location/ARCHITECTURE.md`
  - Contributor entry point for location package ownership and runtime pipeline.

- `docs/location/CONTRIBUTING.md`
  - Location-specific validation commands and PR evidence checklist.

- `docs/location/THRESHOLDS.md`
  - Rationale for battery/accuracy-sensitive constants and change template.

- `docs/location/gps-profiles-design.md`
  - Proposal: GPS profiles tuned to the watch chip's sleep point, TBT GPS modes, and batching.

## Compass Contributor Docs

- `docs/compass/ARCHITECTURE.md`
  - Contributor entry point for compass runtime flow and ownership boundaries.

- `docs/compass/CONTRIBUTING.md`
  - Compass-specific validation checklist and PR evidence expectations.

- `docs/compass/THRESHOLDS.md`
  - Rationale for heading-quality and power-sensitive compass constants.

## Source Anchors

- Watch app module: `app/src/main/java/com/glancemap/glancemapwearos`
- Core services: `app/src/main/java/com/glancemap/glancemapwearos/core/service`
- Feature UI: `app/src/main/java/com/glancemap/glancemapwearos/presentation/features`
- Shared transfer contract: `transfercontract/src/main/kotlin/com/glancemap/shared/transfer`
- Shared trail core: `trailcore/src/main/kotlin/com/glancemap/trailcore`

## Contribution Rule

If you change architecture (new package boundaries, major flow changes, protocol responsibilities), update the matching document in this folder in the same PR.
