# Phone route library

The Library's Routes tab works like a file manager: routes live at the root or in
folders, and the user moves them with Move to folder. Placement is stored in
`PhoneLibraryOrganization` (SharedPreferences `phone_library_organization`), keyed by
`organizationKey()`; route files themselves never move.

Each tab adds from its ⋮ list menu and from a bar below the list (`LibraryAddEntry`): Add route, which opens the file
picker, and Create folder; Add POI, Download POIs and Create folder; Import map and Download map. Create folder makes it
in the open folder. Beside each menu entry is a switch for its button in the bar (`LibraryAddButtonPreferences`,
SharedPreferences `phone_library_add_buttons`): all are on until switched off, so a new user finds them, and the menu
stays open on a switch, so the button is seen to come and go. The entries stay in the menu either way. With all of a
tab's switches off there is no bar. Three buttons stand with their icon above the name, to fit a narrow phone. While
routes are selected, the bar holds the actions for all of them instead (`LibrarySelectionBar`): Show or Hide, Send to
watch once a watch is known, Move, and More with Set to Hike, Set to Bike, Route appearance, Share, Export GPX and
Delete. It sits below the list, so it stays in reach while the list is scrolled. Show, Hike, Bike, appearance, Share and
Export keep the selection, so several can follow each other. A change of appearance sets only what was changed; the rest
stays as each route had it. Export asks for one folder and gives every file a free name, so it never replaces one. Delete
asks once with the number of routes, warns about files of the user's own GPX folder, and is off during guidance.
Each tab remembers how far its list is scrolled, and so does each place opened in it, such as a folder, a POI file or
the Maps tab's Offline data (`PhoneLibraryListPositions`): going back finds the list where it was left, and opening a
place again starts at its top.
The header keeps the ⋮ button's place before the list publishes its menu, so the tabs do not move when the
Library opens or comes back from settings.

## Preset folders

Three folders always exist on the Routes tab, listed in this order above user folders: My
creation, Activity Hike and Activity Bike (`PhoneLibraryPresetFolder`, in enum order). They have fixed ids under `preset/routes/`, are
rebuilt on every load rather than read, and cannot be renamed or deleted; their menu
only says so. Their saved name is a fixed English one and the shown name comes from
the current language, so a user folder of the same name never makes a saved Library
unreadable: preset folders are left out of the duplicate-name check. The activity
folders draw a hiking or bike badge on the folder icon. Folders a trip made draw the trip mark,
Material's calendar with a pen (`EditCalendar`), the one trip icon used across the app (main menu,
Activity Trip tab, Plan as a trip).

Routes sort into them on their own (`presetRouteFolder`), computed when the Library is
read, not saved:

- a recording goes to Activity Bike when its activity is Bike, otherwise to Activity
  Hike; the activity is the user's choice, else the recorded `gmap:activityProfile`;
- a route drawn or generated in the app (`RouteLibraryRoute.createdInApp`) goes to My
  creation;
- anything else, such as an imported GPX, a file received from the watch that is not
  in the managed library or any file of the chosen GPX folder, stays at the root.

A GPX-folder file with GlanceMap's recording data is still a recording (`phoneGpxFolderTrackLoad`): it shows its
statistics, answers to the Recorded chip and counts as the activity it was recorded with. Only its place is left alone.
The same goes for a recording received from the watch that could not be imported and is still listed as its own file,
once its figures are read (`PhoneLibraryGpxSummary`). A received GPX without that data answers to neither
the Planned nor the Recorded chip.

`saveGeneratedRoute` records `createdInApp = true` and discovered trails record
`false`. Other saves leave it unset, like routes indexed before the field existed,
and are checked once when the library next loads:
a route that is not a recording, came neither from the watch nor from a published
trail, and whose GPX `creator` is GlanceMap or BRouter counts as made in the app.

Moving a route sets `folderChosen` on its entry, and that choice wins over automatic
sorting from then on, including a move back to the root. Entries saved before
auto-sorting count as chosen only when they already held a folder.

## Stored route files

Every saved GPX goes through `storeRouteGpx`: it is written beside the route, forced to disk, read back and only
then moved into place. Recordings do the same in `saveRecordedGpx`. If the phone shuts down during a save, no cut or
empty route is left under the final name.

A stored route can still be damaged. The map then leaves it out and loads the other tracks, as it does for a GPX
in a linked folder (`phoneGpxTrackLoad`). The `gpx_load` diagnostic gives the reason: `no_track` for an empty file
or one of waypoints only, `parse_error`, `too_large` above 32 MiB, and `read_error` when the file or the Library
index cannot be read. Only `read_error` and `unavailable` are tried again at the next load. The user's file is
never deleted or changed.

## Preset folder appearance

Preset folders offer Customize appearance like user folders; only rename and delete
are blocked. Until the user saves an appearance, each draws its routes in its own
colour from the track palette (`PHONE_GPX_COLOR_PALETTE_ARGB`): Activity Hike orange,
Activity Bike blue, My creation red. These defaults are computed, not saved
(`PhoneGpxCustomizationState.folderStyle`), so existing installs get them too. A saved
folder style replaces the default completely. Reset color in the folder's appearance
brings its own default colour back; on a route or a user folder it follows the folder
above, or the general style. Applying a general change to all saves the defaults first,
so a new general colour also reaches them, until Reset color is used.

The route open in Activity is drawn as a line of its own (`hike/<id>`) in place of the Library's line. It takes the same
appearance, the route's own or its folder's, so a change shows at once there too. A route that is not in the Library
follows the general style.

A recording in progress is not a Library route yet: the map draws it in the watch
trace's green (`PHONE_RECORDING_TRACK_COLOR_ARGB`), above the other tracks, whatever the
general colour, colour mode and opacity. Its width and arrows follow the general
settings. Once saved it takes its folder's appearance.

## Hike or Bike

There is no app-wide hike or bike mode on the phone (the watch keeps its own). Each route has its own choice, the
Hike | Bike in its Library details, or a recording's Activity line (`PhoneLibraryEntryOrganization.activity`). Without a choice a recording counts as
the activity it was recorded with and any other GPX as a hike. `routeActivity` is the one place that decides this,
and everything about the route uses it: its Library and map card times, route analysis, the Activity, phone guidance
started on it, and a trip day's times and calories. The route list and the open trip are read again when a choice
changes (`PhoneLibraryOrganizationStore.activityChanges`); an Activity tab already open keeps its pace until the route
is opened again. The Hike / Bike switch in the Activity's header is a choice for that plan only and wins there.

Where a choice starts, and what it changes:

| Place | Starts on | Changes |
| --- | --- | --- |
| User profile, weights | Record's last choice | only which weights are shown: body and backpack for a hike; luggage and bike too for a ride |
| New route, live routing, Navigate to this place | the last new route's choice (`PhoneGpxToolPreferences.lastRouteActivity`) | the route type, the time, and the choice the route is saved with |
| Route tools on an existing route (Extend, Modify) | that route's own | that new route only |
| Record card and panel | Record's last choice (`PhoneGeneralSettings.recordingActivity`) | the recording's GPS preset, auto-pause, smoothing and dashboard |
| Route creation, GPX speed, Recording and dashboard settings | the choice in use there | only which set is edited |

The first two fall back to Record's last choice until one was made; it is stored under the old mode's key
(`activity_profile`), so an update starts where the old mode was. Day files a trip writes start with the choice of the
route they are cut from (`activitiesOf`), and a trip's own copy of a day keeps that day's (`withActivityOf`).

A ride counts the backpack and the luggage (`luggageWeightKg`, the bags on the bike) together, in calories and in
remaining time; a hike leaves luggage and bike out. Older versions kept one weight for both, which stays the
backpack's, and luggage starts at zero, so an update changes no figure.

The map resolves a route's folder with `PhoneLibraryOrganization.folderIdForFile`.
Route library tracks carry `PhoneLibraryRouteSortFacts` (recording, recorded
activity, made in the app), so a route sorted into a preset automatically takes that
folder's appearance, just as the Library shows it. Files from a chosen GPX folder
follow saved placement only: their facts hold just the recorded activity.

## Direction arrows

When a route's arrows are on (general Route settings or its folder's appearance; trip
stages follow the general setting, while the GPX open sheet and trip overview draw none),
the map draws black chevrons with a thin light outline centred on the coloured line, so
they read on every track colour. They are drawn in screen space, not as map geometry
(`map/gpx/PhoneGpxDirectionArrows.kt`), so they keep the same size at every zoom:

- Size: the chevron is as wide as the line, from 7 dp on thin lines (where it is wider than
  the line) to 13 dp, and half as deep along it (`phoneGpxArrowStyle`).
- Spacing: by screen distance along each run between gaps, starting half a spacing in,
  with no cap, so a long multi-day track has arrows to its end. A run too short on screen
  to reach the first arrow has none. Gaps get no arrows.
- Online (`MapLibreGpxArrows.kt`): a symbol layer just above the GPX lines with
  `symbol-placement: line`, 90 dp `symbol-spacing` and `icon-rotation-alignment: map`.
  Each run is one line feature in GPX order, so the chevron points along increasing
  distance. The icon, sources and layers are added again on each style load. The newest points
  of a live recording have a source and layer of their own, so a position sends only those.
- Offline (`PhoneOfflineGpxArrowLayer`): a Mapsforge layer just above the GPX lines.
  Each run is projected once per rendered zoom level, points closer than 3 dp are merged
  so zoomed-out GPS jitter does not turn the arrows, and runs off screen are skipped.
  Arrows are placed every 64 dp of the rendered zoom level, which the map stretches up to
  twice between levels, so they appear every 64 to 128 dp and stay still while pinching;
  their size is counter-scaled to stay fixed. `trackWidth` is in dp on both maps, so a
  track and its chevrons are as wide offline as online (offline lines used to be drawn
  `trackWidth` pixels wide, about half as thick on the Galaxy S8).
- 3D (WorldWind) draws no direction arrows.

Arrows follow the track opacity. Because they no longer add line segments, a live
recording with arrows on still extends its offline line in place.

## Open folder header

An open folder's header row holds Back, the folder path, the Show all on map chip
(`LibraryShowAllChip`: an eye and the shown/total count, tri-state like a checkbox,
covering the folder and its subfolders, hidden while selecting) and, for route
folders, the appearance palette. A POI file or category drill uses the same chip in
its header. Every Library list row (routes, POI files, categories and POIs,
folders and offline maps) uses `libraryRowContent`: at least 52 dp tall with
2 dp vertical padding, and controls keep their 48 dp touch targets.

## Filter chips

The chips read, left to right: the on-map counter, the on-watch count, Planned, Recorded, Hike,
Bike and, where trips exist, Trips. Each one toggles. While any file chip is
on (on map, planned/recorded, hike/bike or on watch), the list shows every matching route from every
folder, whichever folder is open, and folder rows step aside. A search keeps its own
rule: the open folder and its subfolders. The on-map chip stands alone: turning it on
clears the other file chips, so it always lists every route on the map, and turning
another on clears it (`PhoneLibraryBrowseState.toggled`). While a file chip is on, the
chip row is a sticky header that stays at the top of the list. Each chip row (Routes,
POIs) comes back scrolled where it was left, even after the list scrolled past it or
Trips swapped the list (`rememberLibraryChipScroll`).

The on-watch chip (`LibraryOnWatchChip`) lists the routes whose row shows the watch
icon (`rememberLibraryOnWatchKeys`, see `watch-route-sync.md`). It is hidden while no
watch is known to hold one, and stays while it is selected so it can be turned off.

Trips is a toggle chip like the others (`PhoneLibraryBrowseState.trips`); it
swaps the file list for the route folder each trip made (see
`trip-library-link-plan.md`) and keeps the same chip row above them. Those rows are
the ordinary `LibraryFolderRow`: same icon, count, show-on-map checkbox and menu, and
tapping one opens the folder in the file list, where Back returns to the Routes list.
A folder the user deleted is not listed. Tapping a file chip from the trip list
leaves it and turns that filter on.

## Route menu

Every GPX, planned or recorded, opens the same compact details dialog (`LibraryGpxDetails`): its figures, its
activity, the main action (Open in Activity; Import for a GPX
received from the watch; none for a folder GPX), then Send to watch, Open in Activity (only where it is not
already the main action), Route appearance and Edit route two to a row, each only where it applies. A recording adds
its full statistics under a divider, so it can be used like any other GPX.

The figures and the activity tell the two apart (`showsAsRecording`):

- a planned route has one summary line with its estimated time (~) and the Hike | Bike switch, which changes it;
- a recording has "Recorded 1 h 16", its real time, above its distance and climb. Instead of the switch, a small
  "Activity: Hike" line opens a Hike / Bike menu, only to correct a wrong type (`LibraryRecordingActivity`). It saves
  the same choice as the switch and never changes the recorded time. There is no estimate for doing it again.

A recording is a saved one, a GPX-folder file with GlanceMap's recording data, or a GPX received from the watch whose
own file has that data. The Library rows do not name the time as recorded; they only leave out the ~.

The summary's estimate follows the Hike | Bike switch at once. Hiking and cycling each have their own speed on the
flat (`PhoneMapGpxSettings.flatSpeed`, 3.5 and 15 km/h by default), which the activity screen uses too
(`phoneGuidanceEtaConfig`). Hike | Bike above the speed in GPX settings only picks which one is edited. The one speed
of older versions goes to cycling when it is above 10 km/h, else to hiking. The Library adds the climbing time to the
flat time; the activity screen times each stretch by its slope, so the two can differ.

A folder GPX and a GPX received from the watch are summarised with their own Hike | Bike (`estimateActivity`, part of
`PhoneLibrarySummaryKey`). A saved route is timed from its saved distance, ascent and descent with the present speeds
(`withSavedRouteEstimate`), so its GPX is not read again. The time stored in the route index is not shown: the
repository replaces it whenever it publishes the list (`timedWith`). A recording always shows its recorded time.

Edit route (`editLibraryGpx`) closes the dialog and the Library and opens Route tools on the map on Modify route with
this GPX already chosen (`PhoneRouteEditRequest`, taken once by `PhoneRouteBuilderEffects` as Route tools opens, then
the builder's own `openBuilder`, `chooseToolKind(MODIFY)` and `selectRoute`). It is offered for a saved route,
recordings included, and for a folder GPX the app may write; a GPX received from the watch, or a read-only folder
file, has no Edit route. An unfinished route on the map is replaced, as when Modify is chosen in the panel.

A route's ⋯ menu (`LibraryGpxOverflowMenu`) goes from use to removal, in groups split by thin dividers:
Open in Activity and Send to watch; Rename, Route appearance and Edit route; Move to folder and Select;
Share, Open in another app and Export GPX; then Delete alone at the bottom in the error colour. A row that does not
apply is left out (no Send to watch before a watch is known, no Move to folder outside folders), and so is a
divider whose group would be empty.

Open in another app (`PhoneLibraryRouteSharing.kt`) sends `ACTION_VIEW`, while Share sends `ACTION_SEND`: an app
of another watch brand can import a GPX through "Open with" (COROS documents it) without accepting a shared file. It
hands over a cached copy named after the route and leaves GlanceMap out of the app list.

The other Library ⋯ menus follow the same groups with the same dividers, ending with Delete in the error colour
(`LibraryMenuDeleteItem`): an offline map has Details and Download data, then Rename, then Delete
(`LibraryOfflineMapMenu`); a POI file has Rename (not for My places), then Move to folder, then Delete
(`LibraryPoiFileMenu`); a single user POI has Rename, then Delete (`LibraryUserPoiMenu`); and a user folder of any
tab has Rename, then Delete.

Open in Activity opens the route on the activity (hike) screen in its own plain tab, like a long press
on the row (`PhoneHikeViewModel.openNewTab`): the Active activity is left as it is, and a route that is already open
switches to its tab. It does not start turn-by-turn; the activity screen's own button starts guidance later.
The details dialog's Open in Activity, for a folder GPX or one received from the watch, opens it the same way, and
Navigate starts guidance, which makes the route the Active activity.

Send to watch is offered once a watch is known (`rememberPhoneWatchKnown`), and the details dialog offers
it first among its smaller actions. It is offered for every GPX that has a file to
send (`canSendToWatch`): a saved route goes through the Library's content URI, while
a GPX from the chosen folder or one received from the watch is sent as its own file
(`watchGpxFile`, the same files the Activity tab's Send to watch uses). The send
selects the file and opens Send to watch (`PhoneLibraryGpxWatchSender`, which the map's GPX track card also uses).

A GPX track tapped on the map opens a card with the same figures, Open in Activity, Send to watch and a Show on map
switch that turns off the same map visibility as the row's eye (`PhoneMapGpxViewModel.setVisible`); see
"GPX track card" in `phone-map-popups.md`.

Route appearance and Edit route are the details dialog's actions of the same name, reachable without opening it.

## Trip folders

Each trip with a routed day gets an ordinary top-level route folder named after it,
holding one GPX per hiking day ("Day N", plus the day's name), and a POI folder with
its nights. The link is one-way: trip edits rewrite these files, and Library edits
never flow back. The map shows the day files instead of the full GPX they are cut
from, which stays in the Library. See `trip-library-link-plan.md` for the rules
and their implementation.
Both folders' menus also offer Open in Activity, which opens the trip as Activity's trip tab
(`PhoneHikeViewModel.openTrip`), the same as opening it from the trip plan.

## Loading a GPX into a trip

Trip Plan's Load route pickers (a day, the whole trip, and the New trip popup) list the same GPX as
the Library's GPX list, whichever folder they are filed in: saved routes, GPX-folder files (phone recordings
among them) and files received from the watch. They read the map's shared GPX state, so opening a picker scans
nothing again. A picked file that is not yet a saved route is saved to the Library first, as Save does there
(`TripRouteSource.File`); a received file keeps its export id, so the Library lists it once.
