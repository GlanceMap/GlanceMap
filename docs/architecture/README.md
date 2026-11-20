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

- `activity-elevation-profile.md`
  - Corrected distance, grey gap connectors, loading, and display sampling for saved activities.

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

## Contribution Rule

If you change architecture (new package boundaries, major flow changes, protocol responsibilities), update the matching document in this folder in the same PR.
