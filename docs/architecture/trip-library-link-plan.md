# Plan: Trip ↔ Library link (changes 9 and 9b)

Status: implemented on `claude/feat-library-batch-621dd1`. The user answered the open questions (see
"Decisions" at the end); "Implementation notes" lists where the code differs from this proposal and why.
Originally based on trailcore `bc660ef10`: `routes/RouteLibraryRepository`,
`library/PhoneLibraryOrganization` and `PhoneLibraryPresetFolder`, `routes/Trip` and `TripPlan`,
`map/poi/PhoneMapPoiRepository`.

## Goal

- **9:** when a trip is created and its GPX is split into days, the Routes Library gets a folder named after
  the trip, holding one GPX per day ("Day 1", "Day 2", …), and the POI Library gets a folder holding the
  trip's nights and checkpoints.
  - The link is one-way: trip or activity-screen edits rewrite those files, and Library edits never flow back.
  - Deleting a trip asks separately whether to delete or keep the route folder and the POI folder.
  - No trips exist yet, so there is no backfill.
- **9b:** after a day is removed from a trip, its route leaves the map. The map shows the day files. The
  original full GPX stays in the Library, hidden from the map.

## Data model and where the link lives

The link is stored on the trip side only, because the trip owns the files and the Library must stay
unaware of trips. A new optional field on `Trip`, absent in older JSON (absent means no link):

```kotlin
data class TripLibraryLink(
    val routeFolderId: String?,           // a PhoneLibraryFolder (category GPX), null once the user deleted it
    val poiFolderId: String?,             // a PhoneLibraryFolder (category POIS)
    val dayRouteIds: Map<String, String>, // TripPlanDay.id -> RouteLibraryRoute.id of that day's GPX
    val poiFileName: String?,             // the generated POI source in the POI folder
    val sourceRouteIds: Set<String>,      // the original full GPX(s), hidden from the map
)
```

- **Folders:** ordinary user folders in `PhoneLibraryOrganization.folders`, with `parentId = null`, not presets.
  The user may rename or move them, and the link follows the folder id, not its name.
- **Day GPX:** a normal `RouteLibraryRoute` saved through `saveGpxRoute`. Its bytes are `TripPlanGpxExporter`'s
  output for that day, the same exporter `contentUriFor(day)` already uses. Its organization entry is
  `folderId = routeFolderId` with `folderChosen = true`, so it never auto-sorts into Activity Hike/Bike or My
  creation.
- **POIs:** one generated POI source file holding the nights (each day's finish with `overnight`) and the
  checkpoints, filed in the POI folder.
- `TripPlanDay.routeId` keeps pointing at the original GPX. Planning still slices the full route, so splitting,
  night drags and undo work unchanged. The day files are outputs, never inputs.

## Sync triggers (trip → Library only)

One helper, `TripLibrarySync.sync(trip, days)`, owned by `TripPlanRepository`, runs after a successful
save of:

1. the first split of a trip's GPX into days, which creates the folders, day files and POI file;
2. a day edit that moves a boundary (a night drag on the map or the profile, a stage split, undo of a night move);
3. adding, removing or reordering days, plus the rename and renumber rule below;
4. a trip rename, which renames the route and POI folders only if their names still match the old trip
   name, so a folder the user renamed keeps its name;
5. edits from the activity screen that change days (they go through the same repository save).

The helper diffs the wanted files against `dayRouteIds`:

- It rewrites a changed day's GPX in place and keeps its route id, so map visibility and Library position survive.
- It creates missing days.
- It deletes files of days that no longer exist (9b).
- It regenerates the POI file.
- A file the user deleted from the Library is recreated on the next trip edit (the link is one-way).

It runs off the main thread under the repository mutex. A failure leaves the trip saved, logs the error, and
retries on the next trigger.

## File naming and collisions

- **Route folder:** the trip name. If a top-level GPX folder already has that name, append " (2)", " (3)" and
  so on. Never reuse an existing folder.
- **POI folder:** the same rule, in the POI tab.
- **Day GPX:** named "Day N", plus " – <day name>" when the day has one. Stored file names come from the route id,
  as today, so display names may repeat across trips without clashing on disk.
- **Renumbering:** removing or reordering days renames the remaining files to their new "Day N".
- **Rest days:** they get no GPX, but keep their number in the sequence.

## Delete-trip popup

When a linked trip is deleted:

- The confirm dialog shows two checkboxes, "Delete route folder '<name>' (N GPX)" and "Delete POI folder '<name>'",
  both unchecked by default. Keeping data is the safe default.
- A folder the user already deleted is not offered.
- Confirming deletes the trip, then deletes each checked folder with its linked files.
- Files the user moved out of a linked folder are kept.
- Unchecked folders stay as normal Library folders, and the link is dropped.
- The original full GPX is never deleted by this flow. It becomes visible on the map again only if no other trip
  still lists it in `sourceRouteIds`.

## Map display rule (9b)

- While a trip is linked, the map's GPX visibility (`gpxModel.setVisible`) hides the `sourceRouteIds` and shows
  the day routes instead. The POI file is shown through `poiModel.setSourceVisible`.
- Removing a day deletes its GPX, so its line leaves the map at once. The other days stay as they were.
- The full GPX stays in the Library, unchanged and hidden. The user can still show it by hand, and the sync never
  turns it back off after that, so the user's later choice wins.
- The Trip tab overlay (`TripOverviewMapLayer`) is unchanged. It keeps drawing from the plan, so the live preview
  while dragging a night does not wait for file rewrites.

## Test plan

**Unit tests (JVM):**
- Diffing the wanted day files against `dayRouteIds`: create, rewrite in place, delete, renumber.
- Collision naming for folders and day files.
- Trip JSON round trip with and without `TripLibraryLink`; an absent link means unlinked.
- Delete-popup choices map to the right deletions, and moved-out files are kept.
- A source GPX shared by two trips stays hidden until the last link is gone.

**Repository tests:**
- The first split creates both folders with `folderChosen = true`, so no preset sorting happens.
- A night drag rewrites only the two affected days.
- Removing a day removes exactly its file.

**Manual / device checks:**
- Create a trip, then check that the Library folders and the map show the days, not the full GPX.
- Drag a night and check that the Library files update.
- Rename a day file in the Library, edit the trip, and check that the name is restored (one-way link).
- Delete the trip with each combination of popup choices.

## Decisions

The user's answers to the proposal's open questions:

1. **Library edits are overwritten.** A later trip edit rewrites a day's GPX and restores its name even if the
   user changed it in the Library. The link is strictly one-way.
2. **The POI folder holds only the trip's own points.** The route's GPX waypoints keep today's behaviour and
   appear in their own folder, not in the trip folder.
3. **One-day trips get folders too**, as soon as a day has a route.
4. **The delete popup starts with both choices unchecked**, so the folders are kept by default.
5. **Day files stay on the phone** until the user sends them; nothing goes to the watch automatically.
6. **A trip built from several GPX files gets one route folder.**

## Implementation notes

- **Where the link lives.** Links are stored in their own preferences file (`TripLibraryLinkStore`, keyed by
  trip id), not as a field on `Trip`. A field would be copied when a trip is duplicated, so two
  trips would share and overwrite the same files. With a separate store, a duplicate starts unlinked and gets
  folders of its own. This also keeps the trip plan's JSON and `TripPlanRepository` unchanged. A missing
  link means the trip is unlinked. Links that cannot be read stop the sync instead of filing every trip again.
- **Who runs the sync.** `TripLibraryViewModel` follows `TripPlanViewModel.uiState` (every trip and
  every day, once loaded), so every save path triggers it without changing the plan's repository or ViewModel.
  Those already carry class-level complexity suppressions. Only the newest plan is synced after a running sync,
  and each day file carries a content key (source route, stretch, day number), so only changed days are
  rewritten. `TripLibraryHost`, at the activity level, applies the resulting map changes through
  `PhoneMapGpxViewModel.setVisible` and rereads only the trip POI files it wrote or deleted
  (`TripLibraryMapChanges.poiFileNames`) through `PhoneMapPoiViewModel.refreshFiles`, not every POI file.
- **Rewriting in place.** `RouteLibraryRepository.saveGpxRoute` takes a `RouteLibraryReplacement`. It saves under
  a fixed id without selecting the route, and it parses the new GPX before writing, so a broken export never
  replaces a good file.
- **Planned breaks have no place.** The plan stores them as minutes per day (`breakMinutes`), with no location,
  so the POI file holds the nights only: each overnight day's finish, named after its stop or "Night N".
- **A folder the user deleted.** The trip stops filling it and does not recreate it, so the user's delete
  wins. A day file deleted on its own is recreated on the next trip edit.
- **Organization writes.** Trip sync and the Library screen both write `PhoneLibraryOrganization`.
  `PhoneLibraryOrganizationStore.update` reads, changes and saves as one locked step. The Library screen uses it
  and follows the saved organization, so neither writer overwrites the other's folders.
- **Retry-safe writes.** Each sync step saves the link as soon as its files are on disk: folders, then day files,
  then hidden sources, then the POI file. A new day file's route id is saved before its GPX is written, with an empty
  content key that marks it unfiled. A POI file name is claimed the same way. If a later step fails, the next sync
  rewrites and files those same files instead of writing second copies. Day GPX and POI files are written to a
  temporary file and moved into place, so a failed write never damages the file it replaces.
- **POI file names.** A new trip POI file is named after the trip. Each candidate is compared with the POI
  folder as a finished file name, ignoring case, so a trip called "Alps.poi" gets "Alps (2).poi" beside the
  user's Alps.poi.
- **POI file ownership.** A linked name alone does not make a file the trip's: the user may have deleted or renamed
  the trip's file and imported another under that name. Each trip POI file therefore carries its trip id in its own
  metadata (`glancemap_trip_id`). The sync and the trip delete only rewrite or delete a file with the right id. Any other
  file stays untouched, and the nights go to a new unique name. Files written before the id was stored count as the trip's
  when they are marked as trip nights and hold what the link last saved. If an interrupted write left no saved
  content, the mark is enough. The next rewrite adds the id. The check and the rewrite or delete run under
  `phoneMapPoiFileNameLock`, which Library renames and deletes of POI files also take, so a rename cannot give
  the trip's name to another file between them. POI imports and downloads pick a free name on their own and
  do not take it.
- **Days that become none.** A linked trip keeps syncing after its last routed day goes, so the old day files
  and nights leave the Library and the map, and its full GPX shows again. Trips never linked still wait for
  their first routed day.
- **Trip days as inputs.** The Load route pickers list every Library GPX, trip day files included. A day file is
  its trip's output, rewritten on edits and deleted with its day. So when a plan picks one, it gets a copy of
  its own, named "<trip folder> – <day>", and plans from that.
- **Trip deletes.** The popup records its choices with `TripLibraryViewModel.chooseDeletion`. They apply once
  the plan no longer lists the trip. Trips deleted without choices keep their folders, and the link is dropped.

## Open questions for the user (answered above)

1. When a day's GPX is renamed or edited in the Library, should a later trip edit overwrite it (the proposal:
   yes, one-way), or skip days the user touched?
2. Checkpoints: which points count? Only `TripNightHandle` nights and planned breaks, or also the route's own
   GPX waypoints?
3. Should the folders be created on trip creation even before a split, for a one-day trip, or only once
   there are two or more days?
4. Delete popup default: both unchecked (keep), as proposed, or checked?
5. Should the day GPX files also go to the watch automatically, or stay phone-only until sent?
6. A trip built from several GPX (days with their own route): one route folder for all of them (proposed), or
   one per source?
