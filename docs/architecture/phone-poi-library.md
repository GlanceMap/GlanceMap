# Phone POI library

The Library's POIs tab follows the watch: files are grouped as My creation
(`my-places.poi`), GPX waypoints (`*__waypoints.poi`) and POI files, and a file
opens like a folder onto its category tree, read from the Mapsforge
`poi_categories` table. A single `root` category, as GlanceMap and Mapsforge
writers add, is dropped so its children become the top level. A category with
no sub-categories, or a file with only one category, lists its POIs; tapping a
POI centres the map on it, and places in My creation can be renamed or deleted.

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
A POI's switch is locked while its file or category is hidden, and showing a
category again brings back the POIs hidden inside it. A leaf category's switch
shows the category's own on/off, not its partly-shown state, so hiding one POI
leaves it on and its next tap hides the category rather than undoing the hide.
A category's POIs (at most 300) are loaded above the Library's lazy list and
each one is its own lazy row, so opening a large category only composes the
rows on screen; a POI's switch flips at once and settles on the saved state.

My creation is always listed at the top of the tab, with an empty row that
opens Add POI, unless a search, a folder or a section chip narrows the list.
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

The separate POI tools panel is no longer offered from the Library: its global
switch is the Layers POI setting, and file visibility, rename and delete live in
the Library.
