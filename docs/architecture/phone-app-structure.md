# Phone app structure and naming

How the phone companion app (`glancemapcompanionapp`) is laid out, where a change belongs, and how
files, types and functions are named. Read this before adding a page, splitting a file or reviewing
a phone UI pull request.

The goal is that a contributor can find the code for something they see in the app from its name,
change it in one place, and not grow a file nobody can read.

## Principles

1. **A file matches something the user sees or does.** A page, a panel, a dialog, a flow such as
   "save on phone" or "start guidance". Never a kind of code (`Helpers.kt`, `Utils.kt`,
   `Extensions.kt`): nobody can guess what is in those.
2. **State lives with the code that uses it.** A flag only Send to watch reads belongs to Send to
   watch, not to the screen around it.
3. **Pages talk outward only through callbacks.** A page never changes another page's state or the
   current destination itself; it calls an action such as `onSendToWatch()`, and the host decides.
4. **Move first, improve later.** A split keeps behaviour identical so it can be checked by using
   the page as before. Behaviour changes go in their own commit or pull request.
5. **Small enough to read, big enough to own a feature.** Aim for roughly 100 to 600 lines per
   file. Do not split a feature into a dozen tiny files of a few callbacks each.

## Layers

From the outside in:

| Layer | Does | Examples | Must not |
|---|---|---|---|
| Host | Shows one destination at a time, owns what several pages share (current destination, drawer), connects pages | `FilePickerScreen` (the app shell), `CompanionMapScreen` (the map and its tool panel) | Contain a page's UI, a feature's state, or IO |
| Destination | Connects one full page to its view model and state owner, and turns its callbacks into navigation | `WeatherDestination`, `SendToWatchDestination` | Draw much UI itself |
| Screen, panel, sheet, dialog | Draws UI from the state and callbacks it is given | `TripPlanScreen`, `PhoneLibraryPanel`, `ManagePhoneFilesDialog` | Read a view model it was not given, start navigation itself |
| State owner | Holds the UI state of one feature that must outlive one drawing: menus, scroll positions, a pick in progress | `SendToWatchState`, `TripMapState`, `CompanionDialogsState` | Do IO or business logic |
| View model, controller | Loads and saves data, runs long work, survives rotation | `FileTransferViewModel`, `TripPlanViewModel`, `LocationWeatherController` | Know about layout or Compose |
| Repository, store, preferences | Reads and writes data | `RouteLibraryRepository`, `PhoneGuidanceSessionStore`, `PhoneGeneralSettingsPreferences` | Know about the UI |

Only a `Destination`, or a map tool panel acting as one, is given view models. Everything below it
gets UI state and callbacks, never a view model
([Android architecture recommendations](https://developer.android.com/topic/architecture/recommendations)).
This also keeps `Inputs` classes free of view models.

Shared UI used by several pages (for example `CompanionPageHeader`) lives in the package of the
host that shows those pages.

A view model that runs several unrelated jobs keeps its public API and hands each job to a
controller it creates with its own `viewModelScope`. `FileTransferViewModel` owns the binding to
`FileTransferService`, the live-hike sync and the transfer controls, and delegates:

| Job | Controller |
|---|---|
| preparing picked files and handing the newest selection to the service | `transfer/TransferSelectionController` |
| listing the selected watch's maps and coverage | `transfer/WatchInstalledMapsController` (helpers in `transfer/GeneratedFileSelection.kt` are shared by the controllers) |
| Refuges.info / OSM POI imports | `refuges/PoiImportController` (steps in `PoiImportSteps.kt`) |
| BRouter routing-pack downloads | `routing/RoutingDownloadController` |

A controller gets the view model's state through small lambdas (`transferState`, `selectFiles`) and
never holds the view model itself.

## Where state goes

Decide by how long the state must live:

| It must live... | Put it in |
|---|---|
| only while the page is on screen | `remember` inside the page |
| while other pages are open, then come back as it was | a state owner created by the host (`rememberXxxState()`) |
| across rotation and process death | `rememberSaveable` inside the state owner |
| until work finishes even if the page closes (sending, saving, clearing) | the view model, or the host's coroutine scope passed in |
| for the whole process, shared by unrelated screens | a `Store` object |

Rotating, folding or resizing rebuilds the screen, so whatever the user typed or chose in a pop-up, and
the flag that opens the pop-up, use `rememberSaveable`:

- Save an id, not the object, and look it up in the current list. Until the list has loaded, keep the pop-up
  closed rather than open it on the wrong thing (`TripEditorTarget`, `PhoneMapContentDialogState`).
- Keep a pop-up's state above a lazy list, not in the row that opens it: after a rotation that row may be off
  screen (`PhoneLibraryRouteRename`).
- Leave out busy flags and errors: the request behind them stops with the screen.
- Never save passwords. The live tracking form is held in memory instead (`LiveTrackingTypedFormHolder`), and
  only while the screen is rebuilt.

Connecting or removing a keyboard does not rebuild the screen (`configChanges` of `MainActivityMobile`).

Effects (`LaunchedEffect`, `DisposableEffect`) move together with the state they read or write, and
keep the same keys, so they run at the same moments as before.

Pages read flows with `collectAsStateWithLifecycle()`, which stops collecting while the app is in the
background. A few places keep `collectAsState()` because an effect does work when the value changes and
must not miss a change made while the app is in the background: the map host (`CompanionMapScreen`), the
app shell (`FilePickerScreen`: refreshing POIs after an import, bringing the map
forward for a bundle request) and `LiveTrackingScreen` (clearing the plan draft once tracking stops).
Before moving one of them over, check every effect its value reaches, including in child composables.

A view model is a plain `ViewModel` that receives what it reads or starts (stores, repositories,
settings loaders, string lookups, service requests, the IO and Default dispatchers) in its
constructor, grouped in a small dependencies class when there are many. A `Factory` in its companion
object (`viewModelFactory { initializer { … } }`, reading `APPLICATION_KEY`) builds them from the app,
and the host creates it with `viewModel(factory = XxxViewModel.Factory)`. Unit tests then build it with
in-memory stand-ins and `Dispatchers.setMain`. `PhoneHikeViewModel` (`PhoneHikeDependencies`) is the
example; no Hilt.

## Packages

Code goes in the package of its feature: `map`, `library`, `routes` (trips and the route
library), `hike` (planning a hike on the phone), `livehike` (following a hike the watch is recording),
`weather`, `livetracking`, `transfer` (`transfer.files` for file details, copying and checksums),
`gpxopen`, `discovery`, `refuges`, `brouter` (BRouter routing tiles and route planning),
`diagnostics`. `mappicker` holds the area pickers other features open (bbox,
routing tiles, watch map coverage); `layout` holds the adaptive layout spec. The root package
keeps only what the manifest names: `PhoneGlanceMapApp`, `MainActivityMobile` and
`PrivacyPolicyActivity`.

`filepicker` is the app shell: the host (`FilePickerScreen`), the drawer, the list of destinations
(`CompanionHomeArea`), first-run sheets and the dialogs any page can open. The name is historical.
A page or flow that belongs to one feature moves to that feature's package; see
[Migration](#migration).

`map` holds the map screen (`CompanionMapScreen`) and the host-level actions, dialogs and panel
inputs that tie the features together. Everything else has a subpackage:

| Subpackage | Holds |
| --- | --- |
| `map.offline`, `map.offline.bundle` | offline map store, themes and startup; bundle downloads and their service |
| `map.mapsforge`, `map.maplibre`, `map.worldwind` | the three renderers and their layers |
| `map.render`, `map.online` | renderer choice and surface; the online base map and its preview |
| `map.camera`, `map.gestures` | camera position, centering and motion; touch detectors and gesture routing |
| `map.controls`, `map.popups`, `map.overlays` | on-map buttons and notices; place popups and cards; track, route, checkpoint and location overlays |
| `map.layers`, `map.measure`, `map.location` | layer panel and preferences; distance measuring; the phone location source |
| `map.settings`, `map.source` | general and map settings, clock format; data folders and file pickers |
| `map.diagnostics` | map diagnostics and telemetry for the debug capture |
| `map.storage` | data storage move and portable file names |
| `map.terrain` | DEM data, online elevation and relief |
| `map.gpx`, `map.poi`, `map.search` | GPX tracks, POIs, place search |
| `map.recording`, `map.guidance`, `map.compass` | recording service, UI and settings, guidance, compass |
| `map.routetools`, `map.routeanalysis`, `map.comparison` | route builder, route analysis, map comparison |
| `map.tools` | the map tool scaffold, panels and settings pages |

Classes Android or R8 refer to by name move together with their reference: the manifest names
`map.recording.PhoneRecordingService` and `map.offline.bundle.PhoneOfflineBundleDownloadService`, and
`proguard-rules.pro` keep rules name the package that declares each class.

## Naming

### Files

- A file is named after its main declaration: `PhoneMapZoomButton.kt` holds `PhoneMapZoomButton`.
  detekt enforces this when a file has one public type (`MatchingDeclarationName`).
- No dotted file names (`FilePickerScreen.Dialogs.kt`). Split by feature instead.
- Tests mirror the file they test: `PhoneMapZoomHoldTest.kt` for `PhoneMapZoomHold.kt`.
  Unit tests (`src/test`) and on-device tests (`src/androidTest`) also sit in the package of the code they
  test, so `map/poi` tests are under `map/poi`. A test that drives the whole map screen stays in `map`.

### Prefixes

| Prefix | For | Example |
|---|---|---|
| `Phone` | phone-side types whose plain name would be ambiguous with the watch app or the shared modules | `PhoneMapCameraState`, `PhoneGuidanceRouteDraft` |
| `Companion` | the app shell only: host, drawer, destinations, app-wide layout and dialogs | `CompanionHomeArea`, `CompanionNavigationDrawer`, `CompanionDialogsState` |
| A domain noun | types that only exist on the phone and already carry their domain | `TripPlanViewModel`, `RouteLibraryUiState`, `LocationWeatherController` |

Do not add a prefix that only repeats the package name.

New code takes `Phone` only when the plain name would be ambiguous: a watch or shared type of the same
name exists, or the class talks about the watch side too (`PhoneWatchActivitySync`). Many older files
in `map`, `hike`, `library` and `gpxopen` carry the prefix without that need; they keep it, since
renaming hundreds of files would conflict with every open branch. Do not rename them in passing.

### Composables

Composables follow the [Compose API guidelines](https://developer.android.com/develop/ui/compose/api-guidelines):

- A composable that draws UI or runs effects and returns `Unit` is a PascalCase noun:
  `WeatherDestination()`, `CompanionPageHeader()`, `TripMapPickEffects()`. detekt's `FunctionNaming`
  check skips `@Composable` functions for this reason; every other function stays lowerCamelCase.
- A composable that returns a value is lowerCamelCase. One that only remembers something is
  `rememberXxx()` and returns it.
- Do not add lowerCamel composables that return `Unit`. When a data class already has the PascalCase
  name, name the composable after what it draws instead (`WeatherDetailTile` is the data,
  `WeatherDetailTileCard()` draws it).
  Composables need no `@Suppress("FunctionNaming")`; do not add one.
- A composable that draws UI takes `modifier: Modifier = Modifier` as its first optional parameter
  and applies it to its outermost layout. A modifier for an inner part is named after it
  (`headerModifier`).
- A `Screen` has no view model and no state of its own beyond `remember`, so it can be previewed:
  its preview is `XxxScreenPreview()`, private, in the same file.

Suffixes say what a composable is:

| Suffix | Meaning |
|---|---|
| `Destination` | one full page as the host shows it: connects a screen to its view model and state owner |
| `Screen` | the UI of a full page, from state and callbacks |
| `Panel` | content of the map's tool panel (Library, Hike, Layers) |
| `Tab` | one tab inside a panel or page (`TripTab`, `PhoneHikeTodayTab`) |
| `Sheet`, `Dialog` | a bottom sheet or a dialog |
| `Host` | shows a flow's sheets and dialogs over whatever page is open (`PhoneGpxOpenHost`); call it beside the page column, not inside it, since a full-screen layout in the column takes the height pages give their content with `weight(1f)` |
| `Section`, `Card`, `Header`, `Row`, `Button` | parts of a page |
| `Effects` | effects only, no UI |

### Types

| Suffix | Meaning |
|---|---|
| `ViewModel` | an AndroidX view model |
| `UiState` | the immutable state a view model exposes |
| `State` | a Compose state owner: a `@Stable` class holding mutable Compose state, made by `rememberXxxState()` |
| `Actions` | an immutable data class of callbacks a UI takes |
| `Inputs` | an immutable data class of values (no callbacks) a UI needs from outside |
| `Controller` | a plain class that runs one long-lived operation for a view model |
| `Repository` | reads and writes one kind of data, with IO, behind a view model |
| `Store` | one process-wide holder of shared state or a small persisted record, used without a view model |
| `Preferences` | a user settings file |
| `Service` | an Android `Service` |
| `Request`, `Snapshot` | an immutable request to do something, a copy of state at one moment |

### Functions and properties

- Callbacks are `onXxx`, named after what happened or what is asked: `onBack`, `onSendToWatch`,
  `onDismiss`.
- Booleans read as a statement: `isLoading`, `hasNotificationPermission`, `showRefuges`,
  `canRefreshLastRouting`.
- A function that builds a value from others is named after the value: `libraryGuidanceDraft()`,
  not `buildDraft()`.

## Colours

`ui/theme/Theme.kt` sets every surface, container and outline role for light and dark. A role left out is
filled with Material's purple-grey, which clashes with the greens. Use `MaterialTheme.colorScheme`, not a fixed
`Color(...)`, for anything drawn on a page, sheet or dialog. A colour with its own meaning (success, GPS off,
freezing level, night) goes in `ui/theme/AdaptiveColors.kt` with a value for each theme.
`CompanionColorSchemeTest` checks the tint and the contrast. Colours drawn on the map itself stay fixed, since
the map does not follow dark mode.

The launch window and system bars follow dark mode through `Theme.GlanceMap` in `values`, `values-v27` and
`values-night`; `window_background` must match the theme's background.

## Spacing

Paddings and gaps between parts use six sizes:

| Size | Use |
|---|---|
| 2 dp | A title and the small text under it |
| 4 dp | Parts that belong together, such as a small icon (16 dp or less) and its text |
| 8 dp | Rows of a list, chips and buttons side by side, an icon and its text in a button or row |
| 12 dp | Inside cards, and the left and right margin of the main panels |
| 16 dp | Dialogs, sheets and full pages |
| 24 dp | Between large sections, and the end of a sheet |

Every phone screen follows this. Between the columns or buttons of a narrow row, use 4 dp where 8 dp would cut a text on
a 360 dp wide phone in one of the app's languages. Sizes that keep content clear of map buttons, the size of a drawn part
(an icon, a track, a tick, the dots of a grip), an inset that lines a divider up with the text beside it and distances
inside a graph are not part of this scale.

The Library lists are the one exception: the user chose 6 dp between their rows (`LIBRARY_ROW_GAP`). Filter chips are
drawn 32 dp high in a 48 dp touch area, which leaves 8 dp free above and below them. A Library list therefore adds no gap
of its own around its chip row (`withoutLibraryRowGapBelow`), so 8 dp is what you see.

## Settings controls

- A number whose exact value matters (speeds, vertical rates, weights, resting energy) uses
  `PhoneNumberSetting` in `map/tools/PhoneNumberSetting.kt` (rules in `PhoneNumberSpec.kt`): − and + move one step, and the value can be
  typed (dot or comma). A valid value in range saves as it is typed; out-of-range text shows the allowed
  range and leaves the saved value alone. Keep sliders for visual settings judged by eye (opacity,
  line width, label size).
- A tool panel's own settings pages (Library, Layers, Activity and the other tools) show a General
  settings icon in the panel header, so General is one tap away from any settings page, as on the watch.
  `MapToolPanelState.showsGeneralSettingsShortcut()` decides where it shows: not on the full-screen pages
  opened from the left menu's settings, where Back already returns to General. The icon sits at the title
  row's trailing edge, and General opens at the panel's current height
  (`openGeneralSettingsAtCurrentSize()`); the menu's General settings page still opens full.
- General settings' main page has a magnifying glass right of its title. It opens the search page
  (`GENERAL_SEARCH`, `MapToolSettingsSearchPage.kt`) at full height, so the keyboard does not cover it. A result
  opens the page its setting is on, also in the Route, POI and Map settings, and Back returns to the results
  (`openedFromSearch` in `MapToolPanelState`). `MapToolSettingsSearchIndex.kt` and `MapToolSettingsSearchContentIndex.kt` list what can be found, by the
  labels the pages show, so it follows the app's language. Settings shown for hike or bike only are always listed:
  their page has a Hike | Bike switch. A new setting or page needs its entry there; `MapToolSettingsSearchIndexTest`
  checks pages and labels.
  A new settings file must also be added to that test's list.
- Every settings page, General settings included (not the map legend or the search), has an "i" in its header, just left
  of the cross, or at the header's end when the cross is on the toolbar (`MapToolSettingsHelp.kt`). It opens
  a short sheet saying what a setting changes that its label does not say, and when to change it. A page
  with choices to explain uses a list in `settings_help.xml`: two to four lines split by `\n`, each "Setting: what it does", with the name as shown on the page (the sheet makes it
  bold). Other pages keep two or three sentences on one line. Never just restate the labels. A new settings
  section needs its entry there; `MapToolSettingsHelpTest` fails until it has one, and checks that every
  language has the same list lines.
- General settings > Advanced > Lock to portrait (off by default) keeps the app upright when the phone turns
  (`layout/CompanionPortraitLock.kt`, stored by `CompanionPortraitLockPreferences`). `MainActivityMobile` applies
  it at start and whenever it changes, and a reset to defaults turns it off. Android 16 and later ignore an app's
  orientation lock on large screens (600 dp or more on the shorter side), so an unfolded foldable or a tablet may
  still turn.
- A − / + number shown with one decimal steps by 0.1, so the buttons reach every value the field shows.

## Bottom sheets

A `ModalBottomSheet` that can open at half height (any sheet without `skipPartiallyExpanded = true`) is laid
out at full height and moved down, so its own navigation bar padding is below the screen and its content
would show behind the system buttons. Its content column uses, in this order,
`clipSheetContentAboveNavigationBar()` (`layout/CompanionSheetNavigationBar.kt`) and `verticalScroll`.
Sheets that always open fully do not need the clip.

Material's sheet turns every upward drag of its content into opening the sheet fully. A sheet whose list should
scroll at half height uses `halfHeightSheetScroll(sheetState, scrollState)`
(`layout/CompanionHalfHeightSheetScroll.kt`) in place of `verticalScroll`; its handle still opens it fully, and
dragging down from the top of the list still closes it.

## Limits

Checked by `scripts/quality-gate.sh` and CI:

- a production Kotlin file stays under 1,500 lines (`scripts/check-code-size.py`); a file already
  over it may shrink but not grow;
- a function stays under 60 lines, has at most 5 parameters and a cyclomatic complexity under 15
  (detekt);
- no new `@Suppress` of a complexity rule; the count may only go down.

When code hits a limit, split it along the layers above: a new state owner, destination or section.
Group values and callbacks into `Inputs` and `Actions` classes rather than suppressing
`LongParameterList`.

The size limit stops files from growing; it is not a target. Split a file only where a
responsibility can stand on its own, something you could name and test without the rest of the file:
a protocol, a decision engine, a notification, a feature's state. Never cut a file just to get under
the number:

- a piece named after where it sat in the file (`...Wiring`, `...Part2`, `...Helpers`) is a sign the
  split follows line count, not meaning;
- a split that passes many loose values back and forth, or that makes a reader jump between files to
  follow one flow, is worse than the long file;
- a file already over the limit (listed in `code-size-baseline.json`) may stay over it: it must not
  grow, and it shrinks as real responsibilities move out. Being over the limit is no reason on its
  own to move code that touches GPS continuity, recording timing or other validated hardware
  behaviour.

A good split leaves the original file doing one thing (a service that only coordinates, a screen that
only lays out its parts) and usually makes something testable that was not before.

## Splitting a large file, step by step

1. List what the user sees in the file: each page, panel, dialog and flow.
2. For each one, list the state, effects and callbacks it uses, and how long each must live
   ([Where state goes](#where-state-goes)).
3. Move one feature at a time into its own file with its state owner. Keep effect keys and the order
   of calls unchanged.
4. Replace the moved code in the host with one call and the callbacks it needs.
5. Run the focused checks (`compileDebugKotlin`, `ktlintCheck`, `detekt`, the size check), then the
   full gate, then use every moved page on a phone.
6. In the pull request, list each moved page and what to try on it.

## Migration

Code written before this guide does not all follow it yet. Known gaps, to fix when the code is next
worked on:

- `FilePickerScreen` is still one long function with a file-level complexity suppression. The current
  destination, the open map tool, the drawer and the pending trip route choices are loose
  variables in it; one navigation owner should hold them, leaving the host a thin router.
- `FilePickerDialogs.kt` still holds the long dialogs (debug capture, manage phone files,
  quick guide, What's new) under one file-level complexity suppression. Their smaller parts have
  moved to files of their own (`QuickGuidePages`, `QuickGuideLineText`, `QuickGuideInlineIcons`,
  `LiveTrackingInfoDialogs`, `WhatsNewReleaseNotes`, `CancelTransferDialog`); each remaining dialog
  should follow once it is short enough to need no suppression. The quick guide has the Send to
  watch, Live Tracking and Map legend pages; the side menu's guide button opens the first-launch
  `CompanionWelcomeDialog` instead. `FilePickerSections`, `FilePickerComponents` and `FilePickerSupport` hold page parts that feature packages now
  import (`SectionCard`, `PageScrollbar`, the Send to watch sections); they should move next to the
  page that uses them, or to one shared components file.
- `CompanionMapScreen` is being split into owners for offline maps, selection and the
  camera. The storage move (`PhoneMapStorageMoveState`), base map switching
  (`PhoneMapSourceSwitching`), the Maps panel actions, search actions and the theme and download
  dialogs have their own files. The screen still declares about 70 loose state slots and passes
  them one by one; grouping them into a few state owners comes next, before the map and panel
  content can move out. The folder, tool header and panel action types now live with their owners
  (`PhoneMapFolderActions`, `PhoneMapToolHeaderActions`, `PhoneMapToolPanelActionInputs`); the
  remaining `*Actions` files serve several callers, mostly `CompanionMapScreen`, and fold in as the
  screen's state owners take them over.
  Do not cut the screen into blocks by position just to reduce its size: the state owners come first,
  done when feature work next touches the map, and the content moves out with them.
- The Library panel (`PhoneLibraryPanelInputs`) still receives four view models; its content should
  get UI state and callbacks instead.
- `PhoneRecordingService` holds both recording and phone turn-by-turn guidance. The session store and
  draft types (`PhoneRecordingSessionStore.kt`), the saved-recording summary
  (`PhoneRecordedTraceSummaryInput.kt`), the recording and guidance notifications
  (`PhoneRecordingNotifications`, same request codes and channels; while guidance and recording
  both run, the foreground notification shows guidance with its pause and stop, and recording has
  its own notification, id 4204, with pause/resume and save, because Android shows at most three
  actions per notification; id 4205, `PhoneRecordingInterruptedNotice`, says that Android stopped the
  recording), the reading of a saved draft (`PhoneRecordingDraftRecovery`) and the `fix_summary` counts
  (`PhoneRecordingCounters`; for fixes rejected as too early it also logs how soon after the last
  accepted point they came, their accuracy, and the gap until the next accepted point) have their own files, and the guidance voice and vibration output
  (`PhoneGuidanceFeedbackOutput`, `map.guidance`) with the decisions on when to give it
  (`PhoneGuidanceFeedback`, using the service's own scope and location lock), and guidance's state
  with its publishing, location expiry and progress saving (`PhoneGuidanceRuntime`, `map.guidance`;
  the service's guidance fields delegate to it), and the handling of each guidance fix: start and
  reverse decisions, progress, ETA, turn alerts and the next GPS interval
  (`PhoneGuidanceFixProcessor`, still called under the location lock before recording sees the fix).
  The guidance lifecycle (start, restore, pause, resume, stop and the start-here/reverse decisions)
  is `PhoneGuidanceLifecycle`; callers still hold the location lock. Recording and guidance stay in
  one foreground service sharing one location subscription. Auto-pause and auto-resume decisions
  (stop windows, bike stillness, movement and step evidence, the replay of fixes buffered while
  paused) are `PhoneRecordingAutoPause`, with a JVM test (`PhoneRecordingAutoPauseTest`); its stop
  reasons and `auto_pause_evidence` lines are `PhoneRecordingAutoPauseEvidence.kt`. The mapping of a
  platform fix to the map fix and the preliminary track point is `PhoneRecordingFixMapping.kt`, and the
  settings diagnostics are `PhoneRecordingSettingsDiagnostics.kt`. The
  auto-pause GPS cadence and the draft stay in the service. The service decides what GPS it needs;
  `PhoneLocationSubscription` owns the registration and keeps it when a guidance request is unchanged (see
  `phone-live-tracking-location.md`). The file may stay over the size limit afterwards.
- `LiveTrackingService` is being split the same way. Its cycle data types and the send/refinement
  helpers live in `LiveTrackingCycleModels.kt`, its error texts in `LiveTrackingFailureText.kt` and
  its notification in `LiveTrackingNotifications` (same request codes and actions), and its start
  and alert-settings intents with their extras in `LiveTrackingServiceIntents`. Update delivery and
  the stored-position replay are in `LiveTrackingUploader`, the pause/resume/start control queueing
  and sending in `LiveTrackingControlSender`, and the network watch with the upload recovery and
  control-retry jobs in `LiveTrackingRecoveryRunner`; the service keeps the send mutex and its
  session fields, which the owners read and write through their `...Host` classes. The temporary
  GPS bursts and stop confirmation stay in the service unless they are reworked for their own
  reasons.
- View models are moving to injected dependencies and a factory in batches. Done: `PhoneHikeViewModel`,
  `PhoneMapSearchViewModel`, `LocationWeatherViewModel`, `RouteLibraryViewModel` (reads the library
  through `RouteLibrarySource`), `FindTrailsViewModel`, `PhoneMapGpxViewModel`,
  `PhoneMapPoiViewModel` (reads POI files through `PhoneMapPoiFiles`), `PhoneOfflineBundleViewModel`
  (steers downloads through `PhoneOfflineBundleDownloads`), `PhoneLibraryViewModel` (scans files through
  `PhoneLibraryItemSource`), `PhoneGpxOpenViewModel`, `PhoneWatchActivitySyncViewModel`,
  `PhoneRouteToolsViewModel`, `TripLibraryViewModel` (updates files through `TripLibraryUpdater`) and
  `TripPlanViewModel`; none is on `AndroidViewModel` any more. Every creation site passes the model's
  `Factory`: the default factory can no longer build them and fails at runtime, not at compile time.
  `scripts/check-viewmodel-factories.py`, run by the quality gate and CI, fails on a `viewModel()` call
  that creates a view model with constructor parameters without `factory =`. Tests
  use `InMemorySharedPreferences` for preference classes that take a `SharedPreferences`, and create models
  through a `ViewModelStore` they clear afterwards, so no model keeps following app-wide flows.
