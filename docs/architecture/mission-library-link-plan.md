# Plan: Mission ↔ Library link (changes 9 and 9b)

Status: implemented on `claude/feat-library-batch-621dd1`. The user answered the open questions (see
"Decisions" at the end); "Implementation notes" lists where the code differs from this proposal and why.
Originally based on trailcore `bc660ef10`: `routes/RouteLibraryRepository`,
`library/PhoneLibraryOrganization` and `PhoneLibraryPresetFolder`, `routes/MissionAdventure` and `MissionPlan`,
`map/poi/PhoneMapPoiRepository`.

## Goal

- **9:** when a mission is created and its GPX is split into days, the Routes Library gets a folder named after
  the mission, holding one GPX per day ("Day 1", "Day 2", …), and the POI Library gets a folder holding the
  mission's nights and checkpoints.
  - The link is one-way: mission or activity-screen edits rewrite those files, and Library edits never flow back.
  - Deleting a mission asks separately whether to delete or keep the route folder and the POI folder.
  - No missions exist yet, so there is no backfill.
- **9b:** after a day is removed from a mission, its route leaves the map. The map shows the day files. The
  original full GPX stays in the Library, hidden from the map.

## Data model and where the link lives

The link is stored on the mission side only, because the mission owns the files and the Library must stay
unaware of missions. A new optional field on `MissionAdventure`, absent in older JSON (absent means no link):

```kotlin
data class MissionLibraryLink(
    val routeFolderId: String?,           // a PhoneLibraryFolder (category GPX), null once the user deleted it
    val poiFolderId: String?,             // a PhoneLibraryFolder (category POIS)
    val dayRouteIds: Map<String, String>, // MissionPlanDay.id -> RouteLibraryRoute.id of that day's GPX
    val poiFileName: String?,             // the generated POI source in the POI folder
    val sourceRouteIds: Set<String>,      // the original full GPX(s), hidden from the map
)
```

- **Folders:** ordinary user folders in `PhoneLibraryOrganization.folders`, with `parentId = null`, not presets.
  The user may rename or move them, and the link follows the folder id, not its name.
- **Day GPX:** a normal `RouteLibraryRoute` saved through `saveGpxRoute`. Its bytes are `MissionPlanGpxExporter`'s
  output for that day, the same exporter `contentUriFor(day)` already uses. Its organization entry is
  `folderId = routeFolderId` with `folderChosen = true`, so it never auto-sorts into Activity Hike/Bike or My
  creation.
- **POIs:** one generated POI source file holding the nights (each day's finish with `overnight`) and the
  checkpoints, filed in the POI folder.
- `MissionPlanDay.routeId` keeps pointing at the original GPX. Planning still slices the full route, so splitting,
  night drags and undo work unchanged. The day files are outputs, never inputs.

## Sync triggers (mission → Library only)

One helper, `MissionLibrarySync.sync(adventure, days)`, owned by `MissionPlanRepository`, runs after a successful
save of:

1. the first split of a mission's GPX into days, which creates the folders, day files and POI file;
2. a day edit that moves a boundary (a night drag on the map or the profile, a stage split, undo of a night move);
3. adding, removing or reordering days, plus the rename and renumber rule below;
4. a mission rename, which renames the route and POI folders only if their names still match the old mission
   name, so a folder the user renamed keeps its name;
5. edits from the activity screen that change days (they go through the same repository save).

The helper diffs the wanted files against `dayRouteIds`:

- It rewrites a changed day's GPX in place and keeps its route id, so map visibility and Library position survive.
- It creates missing days.
- It deletes files of days that no longer exist (9b).
- It regenerates the POI file.
- A file the user deleted from the Library is recreated on the next mission edit (the link is one-way).

It runs off the main thread under the repository mutex. A failure leaves the mission saved, logs the error, and
retries on the next trigger.

## File naming and collisions

- **Route folder:** the mission name. If a top-level GPX folder already has that name, append " (2)", " (3)" and
  so on. Never reuse an existing folder.
- **POI folder:** the same rule, in the POI tab.
- **Day GPX:** named "Day N", plus " – <day name>" when the day has one. Stored file names come from the route id,
  as today, so display names may repeat across missions without clashing on disk.
- **Renumbering:** removing or reordering days renames the remaining files to their new "Day N".
- **Rest days:** they get no GPX, but keep their number in the sequence.

## Delete-mission popup

When a linked mission is deleted:

- The confirm dialog shows two checkboxes, "Delete route folder '<name>' (N GPX)" and "Delete POI folder '<name>'",
  both unchecked by default. Keeping data is the safe default.
- A folder the user already deleted is not offered.
- Confirming deletes the mission, then deletes each checked folder with its linked files.
- Files the user moved out of a linked folder are kept.
- Unchecked folders stay as normal Library folders, and the link is dropped.
- The original full GPX is never deleted by this flow. It becomes visible on the map again only if no other mission
  still lists it in `sourceRouteIds`.

## Map display rule (9b)

- While a mission is linked, the map's GPX visibility (`gpxModel.setVisible`) hides the `sourceRouteIds` and shows
  the day routes instead. The POI file is shown through `poiModel.setSourceVisible`.
- Removing a day deletes its GPX, so its line leaves the map at once. The other days stay as they were.
- The full GPX stays in the Library, unchanged and hidden. The user can still show it by hand, and the sync never
  turns it back off after that, so the user's later choice wins.
- The Mission tab overlay (`MissionTripMapLayer`) is unchanged. It keeps drawing from the plan, so the live preview
  while dragging a night does not wait for file rewrites.

## Test plan

**Unit tests (JVM):**
- Diffing the wanted day files against `dayRouteIds`: create, rewrite in place, delete, renumber.
- Collision naming for folders and day files.
- Mission JSON round trip with and without `MissionLibraryLink`; an absent link means unlinked.
- Delete-popup choices map to the right deletions, and moved-out files are kept.
- A source GPX shared by two missions stays hidden until the last link is gone.

**Repository tests:**
- The first split creates both folders with `folderChosen = true`, so no preset sorting happens.
- A night drag rewrites only the two affected days.
- Removing a day removes exactly its file.

**Manual / device checks:**
- Create a mission, then check that the Library folders and the map show the days, not the full GPX.
- Drag a night and check that the Library files update.
- Rename a day file in the Library, edit the mission, and check that the name is restored (one-way link).
- Delete the mission with each combination of popup choices.

## Decisions

The user's answers to the proposal's open questions:

1. **Library edits are overwritten.** A later mission edit rewrites a day's GPX and restores its name even if the
   user changed it in the Library. The link is strictly one-way.
2. **The POI folder holds only the mission's own points.** The route's GPX waypoints keep today's behaviour and
   appear in their own folder, not in the mission folder.
3. **One-day missions get folders too**, as soon as a day has a route.
4. **The delete popup starts with both choices unchecked**, so the folders are kept by default.
5. **Day files stay on the phone** until the user sends them; nothing goes to the watch automatically.
6. **A mission built from several GPX files gets one route folder.**

## Implementation notes

- **Where the link lives.** Links are stored in their own preferences file (`MissionLibraryLinkStore`, keyed by
  mission id), not as a field on `MissionAdventure`. A field would be copied when a mission is duplicated, so two
  missions would share and overwrite the same files. With a separate store, a duplicate starts unlinked and gets
  folders of its own. This also keeps the mission plan's JSON and `MissionPlanRepository` unchanged. A missing
  link means the mission is unlinked. Links that cannot be read stop the sync instead of filing every mission again.
- **Who runs the sync.** `MissionLibraryViewModel` follows `MissionPlanViewModel.uiState` (every mission and
  every day, once loaded), so every save path triggers it without changing the plan's repository or ViewModel.
  Those already carry class-level complexity suppressions. Only the newest plan is synced after a running sync,
  and each day file carries a content key (source route, stretch, day number), so only changed days are
  rewritten. `MissionLibraryHost`, at the activity level, applies the resulting map changes through
  `PhoneMapGpxViewModel.setVisible` and rereads POI files through `PhoneMapPoiViewModel.refresh`.
- **Rewriting in place.** `RouteLibraryRepository.saveGpxRoute` takes a `RouteLibraryReplacement`. It saves under
  a fixed id without selecting the route, and it parses the new GPX before writing, so a broken export never
  replaces a good file.
- **Planned breaks have no place.** The plan stores them as minutes per day (`breakMinutes`), with no location,
  so the POI file holds the nights only: each overnight day's finish, named after its stop or "Night N".
- **A folder the user deleted.** The mission stops filling it and does not recreate it, so the user's delete
  wins. A day file deleted on its own is recreated on the next mission edit.
- **Organization writes.** Mission sync and the Library screen both write `PhoneLibraryOrganization`.
  `PhoneLibraryOrganizationStore.update` reads, changes and saves as one locked step. The Library screen uses it
  and follows the saved organization, so neither writer overwrites the other's folders.
- **Retry-safe writes.** Each sync step saves the link as soon as its files are on disk: folders, then day files,
  then hidden sources, then the POI file. A new day file's route id is saved before its GPX is written, with an empty
  content key that marks it unfiled. A POI file name is claimed the same way. If a later step fails, the next sync
  rewrites and files those same files instead of writing second copies. Day GPX and POI files are written to a
  temporary file and moved into place, so a failed write never damages the file it replaces.
- **POI file names.** A new mission POI file is named after the mission. Each candidate is compared with the POI
  folder as a finished file name, ignoring case, so a mission called "Alps.poi" gets "Alps (2).poi" beside the
  user's Alps.poi. Only the file the link names is ever rewritten.
- **Days that become none.** A linked mission keeps syncing after its last routed day goes, so the old day files
  and nights leave the Library and the map, and its full GPX shows again. Missions never linked still wait for
  their first routed day.
- **Mission days as inputs.** The Load GPX pickers list every Library GPX, mission day files included. A day file is
  its mission's output, rewritten on edits and deleted with its day. So when a plan picks one, it gets a copy of
  its own, named "<mission folder> – <day>", and plans from that.
- **Mission deletes.** The popup records its choices with `MissionLibraryViewModel.chooseDeletion`. They apply once
  the plan no longer lists the mission. Missions deleted without choices keep their folders, and the link is dropped.

## Open questions for the user (answered above)

1. When a day's GPX is renamed or edited in the Library, should a later mission edit overwrite it (the proposal:
   yes, one-way), or skip days the user touched?
2. Checkpoints: which points count? Only `MissionNightHandle` nights and planned breaks, or also the route's own
   GPX waypoints?
3. Should the folders be created on mission creation even before a split, for a one-day mission, or only once
   there are two or more days?
4. Delete popup default: both unchecked (keep), as proposed, or checked?
5. Should the day GPX files also go to the watch automatically, or stay phone-only until sent?
6. A mission built from several GPX (days with their own route): one route folder for all of them (proposed), or
   one per source?
