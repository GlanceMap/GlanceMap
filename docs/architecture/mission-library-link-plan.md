# Plan: Mission ↔ Library link (changes 9 and 9b)

Status: proposal for review. No code yet. Based on trailcore `bc660ef10`: `routes/RouteLibraryRepository`,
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

## Open questions for the user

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
