# Phone POI library

The OSM import has a **Climbing** category (`OsmClimbingSites.kt`) and separate free-flying
takeoff and landing categories. Imported sites are offline snapshots of community data.

Climbing selects `climbing=crag|area|boulder|sector`, plus `sport=climbing` places with no
`climbing` tag: in a check of four areas on 2026-12-17, many crags had only the latter.
Single routes (`route`, `route_bottom`, `route_top`) are left out, because a busy area has
hundreds, and so are gyms, sports centres, buildings, shops, cafés and huts. The query and
`isOsmClimbingSite` apply the same rules. A climbed summit stays a peak when Peaks is
imported too. These places get their own icon.

The same check found, with these rules, 81 places around Fontainebleau, 68 around Chamonix,
108 on Kalymnos and 244 in part of the Frankenjura, nearly all named. Grades were tagged on
48 places in the Frankenjura, 2 around Chamonix and none in the other two.

The POI card (`PhoneMapPoiNotes.kt`) puts the recorded climbing styles, grades, route count,
access and free-flying tags into words, never as raw tags. It always adds that the data is
from OpenStreetMap and that local rules must be checked: a mapped point does not establish
access, and a mapped flying site does not mean that flying is allowed. The map credits
OpenStreetMap while its imported POIs are visible.

The Library's POIs tab follows the watch: files are grouped as My creation
(`my-places.poi`), GPX waypoints (`*__waypoints.poi`) and POI files, and a file
opens like a folder onto its category tree, read from the Mapsforge
`poi_categories` table. A single `root` category, as GlanceMap and Mapsforge
writers add, is dropped so its children become the top level. A category with
no sub-categories, or a file with only one category, lists its POIs; tapping a
POI centres the map on it by default, and places in My creation can be renamed or deleted.
The POI settings can disable this list-row action independently of the POI visibility switches.

Each file keeps its existing on/off switch. Categories can also be hidden per
file; they are stored with the hidden files as `file#categoryId` entries and
follow renames and deletes. The map's viewport query excludes POIs filed under a
hidden category in SQL, so hidden categories never use up the per-file viewport
limit. Showing a category also shows its file. Counts read `shown/total`, summed
from each category's direct POI count, so a POI filed under several categories
is counted in each.

Single POIs can be switched off too. They are stored as `file#poiId` entries
(the id from `poi_index`), follow renames and deletes like categories, and the
source keeps the categories each hidden POI is filed under so counts and the
category's partly-shown state stay right. The viewport query reads past the
hidden POIs of a file and drops them, so they do not take visible POIs' places.
A POI can also be switched on inside a hidden category: it is stored as a
`file#poiId` entry in a second "shown" set, the viewport query reads those POIs
by id first (chunked under SQLite's bound-argument limit) and then the file's
other visible POIs, and counts add them back. Switching one POI on in a hidden
file turns the file on with all its categories off, so only that POI appears.
Switching a category on or off, from its row or Show all, clears the POIs
switched one by one inside it in both directions.
Likewise, switching a category on while its file is hidden turns the file on
with every other category off, so only that category appears instead of all
of its siblings; the file's own switch still covers the whole file. A leaf category's switch
shows the category's own on/off, not its partly-shown state, so hiding one POI
leaves it on and its next tap hides the category rather than undoing the hide.
A category's POIs (at most 300) are loaded above the Library's lazy list and
each one is its own lazy row, so opening a large category only composes the
rows on screen; a POI's switch flips at once and settles on the saved state.
Deleting a place in My creation takes it off the list and the map at once; the
file is rewritten in `PhoneMapPoiViewModel`'s scope, since the row leaves
composition straight away. Only `my-places.poi` is re-read afterwards, and the
other sources and markers stay as they are: rescanning every region file and
clearing all markers is what made each delete slow. A reload of the same
category keeps its rows until it is done. If the write fails, every source is
re-read, the place comes back and a message says so.
Creating a place on the map works the same way: `refresh(changedFileName)` re-reads
only `my-places.poi` (adding it in name order when it is the first place) and
leaves the other markers on screen, so the new place appears without a rescan.
Deleting a POI file, alone or with its Library folder, takes only that file out of the source list
and its markers off the map (`deleteSource`); the other files are not re-read, which took several
seconds with many region files, mostly reading their categories.
A full re-read of the sources, which an import, a download, opening the Library or a new map screen still
starts, opens only new or changed files: `PhoneMapPoiFileContentsCache` keeps each file's readability, POI
count and categories while its path, size and modified time stay the same, for the whole process. The user's
choices (shown files, hidden categories, POIs switched one by one) are applied again on every read.
`refresh(changedFileName)` always reads that file again. On a Galaxy S8, reading ten region files' categories
took 5 to 9 s each time.

My creation is always listed at the top of the tab, with an empty row that
opens Add POI, unless a search, a folder or a section chip narrows the list.
The Checkpoints chip lists, first, the POI folder each trip made (its nights),
drawn with the ordinary `LibraryFolderRow`, so it shows, hides and opens like any
other folder, then one folder per route with saved checkpoints
(`PhoneHikeCheckpointFolder.kt`), drawn like the other folder rows with a flag on the folder icon and
a checkpoint count. Opening one lists its checkpoints in route order, each as a POI-style row with
the map flag's badge and "Checkpoint n"; a row opens it in the Activity, and the pin button reuses
it on the route open there.
Next to Checkpoints, a GPX waypoints chip lists only the `*__waypoints.poi`
files. List rows use the same coloured badge as the map marker for the POI's
icon; category rows use the icon their name maps to.

Marker and badge icons come from the phone-only `PhoneMapPoiIcon`, which splits
the shared trailcore `PoiType` without changing it for the watch: a Refuges.info
type (`refuges_info:type` / `gpx:type`, or a category of that name) decides
first — cabane non gardée is a shelter, refuge gardé a hut, gîte d'étape
lodging, bâtiment en montagne a building, plus cave, delicate passage, summit
and water point — then `tourism=wilderness_hut` / `amenity=shelter`, lodging
`tourism` values and `natural=cave_entrance`, otherwise the type's own icon.
The new SVGs live in the companion's `assets/osm/`.

Add POI can also take a file from storage: a waypoint-only GPX (such as a
Refuges.info Garmin export), a GeoJSON or a Mapsforge `.poi`. A GPX imported this
way becomes a POI file named after it, with each waypoint filed under its
`<type>` (or Garmin `<sym>`) as its own category, so the file name never decides
an icon. `<cmt>` is read as the description when there is no `<desc>`, and the
waypoint's own type decides its OSM tag before its free text. Re-importing a file
replaces it and resets its switches, because its ids may have changed.

POI settings › POI sources can also link a storage folder, like the map and GPX
folders (`PhonePoiFolderSource`, `MapToolPoiFolderSettings.kt`). It is an import
source: opening the page, choosing the folder and Rescan pass each new or changed
`.poi` and `.geojson` file in it (direct children only) through the same file
import, then refresh the map's POI sources. A file is skipped while its size and
date match its last import and its POI file still exists. GPX files stay with the
GPX folder, whose waypoints already reach the POIs. A file removed from the folder
stays among the phone's POI files until deleted there, and clearing the folder
keeps the imported files.

The POI import dialog (`refuges/RefugesImportDialog`) owns the form state: watch, source, area
method, bbox, file name and the selected types. Its parts live beside it:
`PoiImportSelectionChips.kt` (preset chips and type or category checkboxes),
`PoiImportProgressSection.kt` (status, progress and result), `RefugesTypePreset.kt`
(Refuges.info type presets) and `PoiImportFormRules.kt` (the import area, the
required selections and when the busy spinner shows).

The separate POI tools panel is no longer offered from the Library: its global
switch is the Layers POI setting, and file visibility, rename and delete live in
the Library.

## OpenStreetMap import files

`OsmOverpassPoiImporter` runs the Overpass POI import: the count preflight, the tile plan,
retries and adaptive splitting, the HTTP requests, response parsing and the streaming POI
writer. Its pure parts live beside it in the `refuges` package:

- `OsmOverpassQueries.kt`: the Overpass QL queries, the endpoint and output file names;
- `OsmOverpassPoiTags.kt`: the tags written to the POI file;
- `OsmOverpassRetryPolicy.kt`: which failures retry, wait for a slot or split the tile, and
  the retry messages;
- `OsmOverpassProgressSegment.kt` and `OsmOverpassImportProgress.kt`: progress segments and status
  messages;
- `OsmOverpassRequests.kt`: tile splitting, count and status parsing, and failure
  summaries.
