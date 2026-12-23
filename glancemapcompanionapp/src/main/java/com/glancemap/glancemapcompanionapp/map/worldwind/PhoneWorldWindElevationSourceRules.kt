package com.glancemap.glancemapcompanionapp.map.worldwind

/** Matches the four-tile online limit; a grid spanning more 1° HGT files leaves local elevation out. */
internal const val PHONE_WORLDWIND_MAX_LOCAL_DEM_TILES = 4

/** About 250 m: eight 1-arc-second HGT samples per grid cell, so a 64-cell grid spans about 16 km. */
internal const val PHONE_WORLDWIND_LOCAL_DEM_MAX_CELL_DEGREES = 8.0 / 3600.0

/**
 * Local HGT is read only where it can add detail. A grid spanning more than four 1° files would decode or
 * probe one full file per degree, so it never reads local files. With online elevation available, a grid
 * whose cells are wider than [PHONE_WORLDWIND_LOCAL_DEM_MAX_CELL_DEGREES] also uses online elevation: a
 * capture showed 25 files, 16.8 s of unpacking, for a fly-over at that scale. Offline maps have no other
 * source, so they keep reading local files at any scale up to the four-file limit.
 */
internal fun phoneWorldWindGridUsesLocalDem(
    bounds: PhoneWorldWindBounds,
    width: Int,
    localTileCount: Int,
    onlineAvailable: Boolean,
): Boolean =
    localTileCount <= PHONE_WORLDWIND_MAX_LOCAL_DEM_TILES &&
        (!onlineAvailable || phoneWorldWindGridReadsFine(bounds, width))

/**
 * Fine keeps its heights in about 200 small images per 1° tile, and a wide grid needs all of them for a few
 * thousand points: about 5 s per grid on a Galaxy S8 Active. A grid whose cells are wider than
 * [PHONE_WORLDWIND_LOCAL_DEM_MAX_CELL_DEGREES] cannot show that detail, so it reads the HGT file instead.
 */
internal fun phoneWorldWindGridReadsFine(
    bounds: PhoneWorldWindBounds,
    width: Int,
): Boolean = (bounds.east - bounds.west) / width <= PHONE_WORLDWIND_LOCAL_DEM_MAX_CELL_DEGREES
