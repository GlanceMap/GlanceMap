# Plan: GlanceMap complications and watch face

Status: proposal, nothing implemented. Based on `claude/watch-tech-debt` at `f6af28ba5`. Platform facts
were checked against the Android developer documentation in December 2026; see "Sources".

## Goal

- Show GlanceMap's hike state on the watch face, so a glance at the face (or the always-on screen)
  answers "am I recording, how far, how much climb is left" without opening the app.
- A tap on any GlanceMap element on the face opens the app on the map.
- Add no GPS, sensor or guidance work: the face shows values the watch already calculates.

## Non-goals

- No map on the watch face. A watch face cannot run our renderer, and complications update far too
  rarely for a moving position.
- No turn-by-turn instructions on the face in the first phase (see "Turn-by-turn progress").
- No change to recording, guidance, GPS cadence, Stay or the ongoing activity.

## Platform constraints

- **New watch faces are Watch Face Format (WFF) only.** Since 14 January 2026, Google Play no longer
  installs AndroidX or Wearable Support Library watch faces or accepts updates to them. A WFF face is a resource-only
  APK: XML, images and fonts, with no Kotlin. It cannot read GlanceMap's state itself.
- **WFF needs Wear OS 4 (API 33) or newer.** The watch app's `minSdk` is 28. Complications provided by
  the app do not have that limit, so they would reach older watches too, shown on any face they use.
- **Complications are how app data reaches a face,** WFF or not. The app provides a
  `ComplicationDataSourceService`; the face asks it for data.
- **Updates are rationed.** A scheduled `UPDATE_PERIOD_SECONDS` may not be below 300 s. With 0 the app
  drives updates through `ComplicationDataSourceUpdateRequester.requestUpdate()`, which should average
  no more than one call per 5 minutes. The system serves updates less often in ambient mode and when
  the watch is not worn.
- **Some text can tick without updates.** `TimeDifferenceComplicationText` (stopwatch or countdown
  style) and `TimeFormatComplicationText` are rendered by the face from a reference time, so active
  time can count every second with no update from us.

## Where the data comes from

The phone's Live Watch already needs "the current hike state without the map screen", and the watch
answers that from process-wide state (`active-hike-sync.md`). The complications reuse that path:

- `AppContainer.currentActiveHikeSnapshot()` (`navigate/activehike/WatchActiveHikeSnapshotResolver.kt`)
  resolves idle, recording, guidance and paused guidance into one `ActiveHikeSnapshot`, with phase,
  distances, progress, ETA, remaining climb and descent, active time, speed, altitude and off-route.
- It reads `startedRecordingState()` and `startedGuidanceSession()`, which never create the recording
  or GPX view model. A face asking for data after the process was killed must not restore a recording
  draft or start sensor bridges, for the same reason the phone request must not. A process with no
  started view models answers idle.

The complication code therefore needs no new contract and no changes to `TraceRecordingViewModel`
(2,968 lines) or `GpxViewModel` (2,131 lines), both of which are over the 1,500-line limit and only
allowed to shrink.

### Turn-by-turn progress

Guidance progress is calculated only while the map screen is composed. The face is shown exactly when
the map screen is not, so route values on the face would be those of the last time the user looked
at the map. The resolver already treats guidance older than 60 s as stale and falls back to a running
recording.

Options:

1. **First phase (recommended):** route complications show the last calculated progress only while
   it is fresh (for example under 10 minutes), and otherwise fall back to the recording values or to
   "—". The face never shows old route numbers as if they were current.
2. **Later, separate design:** move guidance progress calculation into a non-UI owner that runs on
   recording or guidance location fixes. This touches guidance and its screen-off GPS cadence, so it
   needs its own plan, regression tests and battery measurements on a watch. It would also make the
   phone's Live Watch fresher with the screen off.

Note that with **Stay** on, the app stays in front during a hike and the face is mostly shown before
and after it, or when the user leaves the app. Real-watch use will show how much the route
complications matter compared with the recording ones.

## Phase 1: complications from the watch app

Four data sources, each a small service. Every one has a monochrome GlanceMap icon, a content
description, and a tap action that opens `MainActivity` on the map.

| Source | Types | Idle | Recording | Guidance (fresh) |
|---|---|---|---|---|
| **Activity** | `SHORT_TEXT`, `LONG_TEXT` | icon, "GlanceMap" | stopwatch active time (ticks on its own); "Paused" + time when paused | route title + stopwatch if recording, else ETA |
| **Distance** | `SHORT_TEXT` | "—" | recorded distance | distance left |
| **Route progress** | `RANGED_VALUE` (0–1) | empty | empty | progress fraction, text: ETA as clock time; off-route shows a warning icon |
| **Climb left** | `SHORT_TEXT` | "—" | ascent so far | remaining ascent (descent in the long form) |

Rules:

- Values use the watch's own unit and time-format settings and the same rounding as its dashboards,
  so face and app never disagree.
- ETA is shown as a clock time ("14:35"), not "2 h 10 left": a clock time stays true longer between
  rationed updates.
- Active time uses a stopwatch text with `reference = now − activeDuration` while running, and fixed
  text while paused, so it never drifts.
- Empty or unavailable values return `NoDataComplicationData` or "—", never a guess.

### Update strategy

`UPDATE_PERIOD_SECONDS = 0` for all sources; one owner decides when to ask for an update.

- **On state changes, at once:** recording started, paused, resumed, stopped or saved; guidance
  started, paused or ended; off-route entered or left. These are a handful of events per hike.
- **While recording or guidance is active:** one refresh every 5 minutes, so distance and climb keep
  moving. None while idle.
- **Nothing per GPS fix.** The face ignores extra requests anyway, and the 5-minute average is the
  documented budget.

The owner, `WatchComplicationUpdater`, lives in a new package
`presentation/features/complications/` with the services and the pure `snapshot → ComplicationData`
mappers. `AppContainer` starts it next to the existing recording bridge; it collects the existing
public flows (`recordingPresentationState` for phase only, `turnByTurnGuidanceSession`,
`turnByTurnGuidancePaused`) and only ever calls `requestUpdate`. It adds no state to the view
models.

### Dependencies and manifest

- `androidx.wear.watchface:watchface-complications-data-source-ktx`, added to the version catalog.
  Check its `minSdk` against the app's 28 when adding it.
- Four `<service>` entries with `ACTION_COMPLICATION_UPDATE_REQUEST`, the supported types and
  `UPDATE_PERIOD_SECONDS = 0`, plus previews (`getPreviewData`) for the face's picker.
- Translatable strings go through the existing translation flow (`TRANSLATING.md`).

### Tests

- Unit tests for the mappers: idle, recording running and paused, guidance fresh, stale and paused,
  off-route, missing values, both unit systems and both time formats.
- A unit test that the updater requests on each state change and at most once per 5 minutes while
  active, using virtual time.
- A test that answering a complication request with no started view model returns idle and does not
  initialise either view model.

### Real-watch validation

- Values appear on a third-party face and on the system faces, refresh within the expected window,
  and the active time ticks in ambient mode.
- A tap opens the map; after the process is killed, the face shows idle and no recording is restored.
- Battery over a recorded hike with and without the complications on the face, compared like for like
  (`docs/performance-benchmarking.md`).

## Phase 2: a GlanceMap watch face

A WFF face designed around the Phase 1 sources, for watches on Wear OS 4 or newer.

- **Layout:** large time and date, a ring slot for **Route progress**, three small slots defaulting to
  **Activity**, **Distance** and **Climb left**, and a battery indicator. The defaults point at
  GlanceMap's sources with a system fallback (`DefaultProviderPolicy`), and every slot stays
  user-editable. A simpler always-on variant shows time, the activity slot and the ring.
- **Built-in data** (battery, steps, heart rate) comes from the platform's own sources, not from us.
- **Module:** a new `:watchface` module that builds the resource-only APK, with its own package name.

Distribution, one of:

1. **Separate Play listing** for the face. Works on any Wear OS 4+ watch; the user installs it
   separately and picks it on the watch.
2. **Watch Face Push** from the GlanceMap watch app (Wear OS 6 / API 36 only). The app installs and
   updates the face itself, the user grants `SET_PUSHED_WATCH_FACE_AS_ACTIVE` to make it active, and
   the face's package must follow `<app package>.watchfacepush.<name>`. Each pushed APK must pass
   Google's validator, which produces the token the install call needs. Wear OS 6 gives an app one
   slot. The API is meant for marketplace apps, so check the Watch Face Push policy for a single
   first-party face before choosing this.

Option 1 is simpler and reaches more watches. Option 2 could be added later for Wear OS 6 watches.

## Open questions

1. Phase 1 route complications: ship with the "fresh only" rule, or wait until guidance runs without
   the map?
2. Which four sources, or should Bike recordings show speed instead of climb?
3. Phase 2: separate Play listing, Watch Face Push, or both?
4. Should the face use the app's theme colours (`shared-theme-assets`) or the system's?

## Sources

- [Expose data to complications](https://developer.android.com/training/wearables/complications/exposing-data)
- [Building complication data sources for Wear OS](https://android-developers.googleblog.com/2025/08/building-complication-data-sources-wear-os.html)
- [Upcoming changes to Wear OS watch faces](https://android-developers.googleblog.com/2025/06/upcoming-changes-to-wear-os-watch-faces.html)
- [Watch Face Push](https://developer.android.com/training/wearables/watch-face-push) and its
  [policies](https://developer.android.com/watch-face-push-policies)
