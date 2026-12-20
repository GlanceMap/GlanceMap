# Health Connect implementation plan

**Goal:** Share selected recorded activities with Health Connect from the companion.
**Architecture:** Parse the existing recorded GPX at the Android feature boundary, convert its timed points to a Health Connect exercise session, and use a stable identifier for repeat sends. Place permission controls in General settings and share actions in the library.
**Stack:** Kotlin, AndroidX Health Connect 1.1.0, Compose.
**Spec:** docs/superpowers/specs/2026-12-10-health-connect-design.md

1. Test and implement bounded GPX activity parsing, including timed coordinates, invalid inputs, profile and stable identity.
2. Add Health Connect dependency, manifest declarations and permissions flow; implement insert and permission errors.
3. Connect the settings and activity library UI for phone and watch GPX; preserve the saved file.
4. Document behavior and run focused tests, quality gate and diff checks. Real-device and Play Console validation remain separate.
