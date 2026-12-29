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
follow renames and deletes. Showing a category also shows its file.

A POI is on the map while at least one of its categories is on; one filed under no
category always shows. `viewportPoiSql` matches this in SQL
(`EXISTS … category NOT IN (hidden)`), so hidden categories never use up the per-file
viewport limit. Its inner query settles which POIs to show from the index alone, and only
those rows' data is read.

Counts read `shown/total` and count different POIs: one filed under several categories
counts once in each folder and once in the total. They come from `PoiPlaceCounts`, which
holds the number of POIs for each combination of categories, read in one scan
(`PoiPlaceCounts.FILE_SQL`) and kept with the file's other contents, so opening or switching a
folder counts nothing again. A folder that is off reads 0, even when some of its POIs show
through another folder; in its list those POIs' own switches are on, since they are on the
map. A folder's own state follows only the categories that hold POIs.

## Folders of OpenAndroMaps files

OpenAndroMaps files list each kind of place once per activity: "Drinking water" is under
Cycling, Hiking, Camping and more, with the same places. Shown as they are, the Andorra file
has 29 folders and 243 sub-folders, 43 of them repeated. Both apps show the 9 folders and 52
sub-folders of `PoiFolder` and `PoiSubfolder` in `trailcore` instead (`PoiFolders.kt`), where
every kind has one place. That list is the only copy; each app has its own translated labels
(`poi_folders.xml`) and icons (`PhoneMapPoiFolderAppearance.kt`, on the watch
`PoiFolderAppearance.kt`) for its ids.

`oamPoiFolders` (`OamPoiFolders.kt`) sorts a file:

- An OpenAndroMaps file is recognised by its numbered folders ("010: Cycling / Radfahren"),
  which must be most of its top level, with at least one name of the list inside. All other
  files (My creation, GPX waypoints, Refuges.info, the OpenStreetMap import) keep their own
  folders.
- A name is matched by its English part, before " / ", without regard to case or spacing.
- A name that is not in the list goes by the number of its folder in the file: a new kind
  under "130: Shops" goes to Other shops. When that says nothing either, it goes to an extra
  sub-folder, Other places, which is otherwise never shown. Each unknown name is written to the
  debug capture (`event=unknown_poi_kinds`) so it can be added.
- "noexit yes" (notes for map editors) and "Motorway Junctions" are left out: not shown, not counted,
  and not added to the phone's place search when a file is indexed. They are in `LEFT_OUT_NAMES`.
- Folders and sub-folders without places are not listed. The order is that of the list, not
  alphabetical.

The ids of the shared folders are negative and never change, so a saved choice means the same in
every file. The file's own ids are positive, and a query always uses those:
`PoiSqliteCategory.fileCategoryIds` holds the ones a shared folder stands for.

Choices saved before this list existed are carried over once per file, when the file is next read
(`PhoneMapPoiCarriedChoices.kt`). A sub-folder starts on when any folder it replaces was on, and
shows from far away when any of them did. The hidden file switch and the POIs switched one by one
are not touched.

### On the watch

`PoiCategoryMetadata.kt` lists the shared folders for an OpenAndroMaps file. Any other file keeps its
own categories, same-named ones merged, inside the app's six groups (`SyntheticTopGroup`). In both,
`PoiCategoryMetadata.aliases` holds the file's own categories behind each row, for the queries, and
`places` the counts, so ticking or opening a folder counts nothing in the file. Both are kept in
memory and in `cache/poi-metadata/categories`. They are read again after a change of the shared list,
as its `oamPoiListFingerprint` is part of `PoiCategoryMetadataCodec.version`; raise `LAYOUT` there when
what is stored changes. The phone reads every file again after each app update.

The watch stores what is ticked, not what is hidden, per file name in `enabled_categories_*`. A group
or shared folder holds no POIs itself: `PoiCategoryTree` ticks it while something inside is ticked,
and it brings nothing else on the map. A file's own category with others inside keeps its own tick,
as it can hold POIs too. Ticks from before the shared folders are converted when the file is next
listed (`listedCategoryIds`), and a newer file with the same name keeps them. A kind that only the
newer file has starts off.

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
of its siblings; the file's own switch still covers the whole file. Switching the last
folder off leaves the file with nothing to show, so its switch reads off and the map no longer reads it
(`isOnMap`); switching such a file on again shows all of its folders. A leaf category's switch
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
re-read, the place comes back and a message says so. The new file is written beside the old one, synced and
renamed over it (`replaceUserPoiFile`); deleting the last place deletes the file, since a POI file cannot be empty.
No import, download or linked folder can take the name `my-places.poi` (`importedPoiFileName`): such a file
is stored as `my-places-imported.poi`, next to the user's own places.
Creating a place on the map works the same way: `refresh(changedFileName)` re-reads
only `my-places.poi` (adding it in name order when it is the first place) and
leaves the other markers on screen, so the new place appears without a rescan.
Deleting a POI file, alone or with its Library folder, takes only that file out of the source list
and its markers off the map (`deleteSource`); the other files are not re-read, which took several
seconds with many region files, mostly reading their categories.
Settings' Reset to defaults reads no POI file either (`resetVisibility`): it lists the folder for the names,
saves the new choices (every file hidden except `my-places.poi`, category and one-by-one choices cleared) and
applies them to the loaded source list. A read still running is neither waited for nor repeated: any read takes
the choices saved when it lands, not those it started with.
A full re-read of the sources, which an import, a download, opening the Library or a new map screen still
starts, opens only new or changed files: `PhoneMapPoiFileContentsCache` keeps each file's readability, POI
count, folders and place counts while its path, size and modified time stay the same. They are also saved for the next start
of the app (`PhoneRebuildableCacheFile`): the saved copy has a checksum and belongs to one installed version, so after
an update or damage the files are simply read again. A file that did not open, or changed in the last few seconds, is
not saved. The user's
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
icon; category rows use the icon their name maps to, or the one set for a shared folder.

Marker and badge icons come from the phone-only `PhoneMapPoiIcon`, which splits
the shared trailcore `PoiType` without changing it for the watch: a Refuges.info
type (`refuges_info:type` / `gpx:type`, or a category of that name) decides
first — cabane non gardée is a shelter, refuge gardé a hut, gîte d'étape
lodging, bâtiment en montagne a building, plus cave, delicate passage, summit
and water point — then `tourism=wilderness_hut` / `amenity=shelter`, lodging
`tourism` values and `natural=cave_entrance`, otherwise the type's own icon.
The new SVGs live in the companion's `assets/osm/`.

The POIs menu has Download POIs under Add POI. It opens the same downloader as Send to watch
(`RefugesImportDialog`, Refuges.info and OpenStreetMap), starting with the map to pick the area on instead of the
maps on the watch. The file is written to the POI library either way; opened from here
(`CompanionDialogsState.poiDownloadForLibrary`) it ends with Done and is not added to what is picked for the watch.

Every import writes its places through `installPoiFile`: a hidden `.part` file beside the target, moved into place
once it is complete. A failed or cancelled import keeps the file saved earlier under that name, and "Refuges.info +
OSM" can read the Refuges.info file it is about to replace.

Add POI can also take a file from storage: a waypoint-only GPX (such as a
Refuges.info Garmin export), a GeoJSON or a Mapsforge `.poi`. A GPX imported this
way becomes a POI file named after it, with each waypoint filed under its
`<type>` (or Garmin `<sym>`) as its own category, so the file name never decides
an icon. `<cmt>` is read as the description when there is no `<desc>`, with the
type that Refuges.info glues to its start removed, and the waypoint's own type
decides its OSM tag before its free text. The `description` and
`refuges_info:description` tags keep one line of at most 420 characters, as the watch
reads them. When the text says more (line breaks or a longer text), the whole text, up
to 4,000 characters, also goes in `glancemap:description`, with line breaks stored as
U+2028 because POI tag data separates tags with line breaks
(`PoiFullDescriptionTag.kt`). The phone's POI card shows that tag and falls back to
the one-line description for files imported before it existed. The waypoint's
`<link>` is kept as `website`. Re-importing a file
replaces it, shows it and resets its switches, because its ids may have changed
(`fileImportedAgain`). The shared folders of an OpenAndroMaps file mean the same in every file, so
their switches stay. A newer OpenAndroMaps download over an installed one keeps all switches but
the POIs switched one by one: the new file numbers its places anew.

POI settings › POI sources can also link a storage folder, like the map and GPX
folders (`PhonePoiFolderSource`, `MapToolPoiFolderSettings.kt`). It is an import
source: opening the page, choosing the folder and Rescan pass each new or changed
`.poi` and `.geojson` file in it (direct children only) through the same file
import, then refresh the map's POI sources. A file is skipped while its size and
date match its last import and its POI file still exists. GPX files stay with the
GPX folder, whose waypoints already reach the POIs. A file removed from the folder
stays among the phone's POI files until deleted there, and clearing the folder
keeps the imported files. A folder that cannot be read stays linked and the page says so.

The POI import dialog (`refuges/RefugesImportDialog`) owns the form state: watch, source, area
method, bbox, file name and the selected types. Its parts live beside it:
`PoiImportSelectionChips.kt` (preset chips and type or category checkboxes),
`PoiImportProgressSection.kt` (status, progress and result), `RefugesTypePreset.kt`
(Refuges.info type presets) and `PoiImportFormRules.kt` (the import area, the
required selections and when the busy spinner shows).

The separate POI tools panel is no longer offered from the Library: its global
switch is the Layers POI setting, and file visibility, rename and delete live in
the Library.

## Map zoom bands and Show from far away

The map's POI query (`PhoneMapPoiRepository.queryViewport`, shared by the offline map, the online MapLibre
map and the 3D WorldWind view, none of which has its own POI zoom gate) works in three bands, set in
`PhoneMapPoiFarZoom.kt`:

- zoom 10 and closer: every shown POI, up to 180 markers, as before;
- zoom 7 to just under 10: only POIs in categories shown from far away plus POIs switched on one by one,
  at most 60 markers. Hidden files and categories, and POIs hidden one by one, stay hidden. The far
  categories that are on are matched in SQL (`AND EXISTS … poi_category_map … category IN (…)`), and a file with
  no far category and no POI switched on one by one is not opened;
- below zoom 7: none.

`PhoneMapPoiViewportRefresher` decides when that query runs. A map that follows the location moves up to ten
times a second, and starting over on every move used to cancel each query before it finished:

- a query starts once the map has been still for 200 ms, or after 1 s on a map that keeps moving;
- an edge move of at most 5% of the queried area starts none until the map rests for 1 s, so POIs can be
  missing in a strip that wide at the edge while following;
- a running query finishes and shows its markers, then the latest area is queried. It is cancelled when an edge
  moved by more than half of the queried area, or the zoom band changed;
- changed files, categories or one-by-one choices always start a new query.

POIs are only stored one by one when switched against their category (on inside a hidden category), so a
single POI of a shown category that is not far cannot be shown from far away on its own.

Each category row has a "Show from far away" toggle (the terrain icon) that covers the category and its
sub-categories. A category with no saved choice is far by default when its name, or a parent's, names a
hut, refuge, shelter or summit (`isDefaultFarPoiCategoryName`): the OpenStreetMap import's "Alpine Huts"
and "Peaks", Refuges.info's "cabane non gardée", "refuge gardé" and "sommet", Mapsforge tags such as
`wilderness_hut` and `peak`, and common translations such as "Rifugio", "Berghütte" or "Gipfel". Gîtes,
mountain buildings and water points are not. Of the shared folders of OpenAndroMaps files, Alpine huts,
Wilderness huts, Shelters and Peaks are far by default, by id rather than by name, as "Huts and camping" also holds
hotels and campsites. The choice is stored both ways, as `file#categoryId` entries in
`far_categories_on` and `far_categories_off` beside the hidden categories, so it follows renames and deletes
and Reset to defaults returns to the defaults by name. `PhoneMapPoiSource.farCategoryIds` holds the resolved
set; `PhoneMapPoiFarCategoryControl` saves a change and has the view model re-apply it and re-query.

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

`importBundleArea` is the offline bundle's entry point: it writes the chosen categories for a map's whole
area into a file the bundle names, without the preflight cap or area limit of the import dialog, and leaves
installing the file to the bundle's POI stage (see `phone-offline-map-data.md`, "POI source"). The file it
builds is an ordinary POI file in the POI folder, listed in the Library like the OpenAndroMaps file it
replaces.
