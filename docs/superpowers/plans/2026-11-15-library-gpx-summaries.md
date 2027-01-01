# Library GPX Summaries Implementation Plan

**Goal:** Show and sort consistent Trailcore summaries for readable GPX sources.
**Architecture:** Compute source summaries asynchronously from parsed GPX points using current pacing settings; retain recording metadata and attach results to library items. Render missing elevation and duration as unavailable, retaining fallbacks for unreadable files.
**Tech Stack:** Kotlin, Compose, Trailcore, JUnit.

- [ ] Test summary calculation, missing elevation, recordings, malformed input and sorting.
- [ ] Compute and cache folder and received summaries outside the UI thread.
- [ ] Render and sort all available summaries; preserve existing source behavior.
- [ ] Update Trailcore architecture documentation and run focused tests and quality gate.
