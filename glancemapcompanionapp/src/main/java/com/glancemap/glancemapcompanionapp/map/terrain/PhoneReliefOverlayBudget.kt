package com.glancemap.glancemapcompanionapp.map.terrain

import kotlin.math.ceil

/**
 * Slopes show from zoom 11, about 4 km across a phone screen. Below that a screen pixel is coarser than the
 * DEM, so the bands would be noise. The watch keeps its own zoom-13 limit.
 */
internal const val PHONE_RELIEF_MIN_ZOOM = 11

/**
 * The frame buffer squares the view diagonal, so a 720x1336 view needs at most 16 tiles of 512 px at any
 * zoom and in any rotation (`phoneMapsforgeTilesPerScreen`). The tile count does not grow when zooming out.
 */
internal const val PHONE_RELIEF_MAX_VISIBLE_TILES = 20

/** One screen of tiles plus a few for a pan. Tiles with no slope band are kept without a bitmap. */
internal const val PHONE_RELIEF_CACHE_ENTRIES = 24

internal const val PHONE_RELIEF_MAX_PENDING_JOBS = 32

private const val PHONE_RELIEF_FINE_ZOOM = 17
private const val PHONE_RELIEF_MEDIUM_ZOOM = 15
private const val PHONE_RELIEF_FINE_STEP_PX = 2
private const val PHONE_RELIEF_MEDIUM_STEP_PX = 4
private const val PHONE_RELIEF_COARSE_STEP_PX = 8

internal fun phoneReliefVisibleAtZoom(zoom: Int): Boolean = zoom >= PHONE_RELIEF_MIN_ZOOM

/**
 * Pixels between two DEM samples in a relief tile. Zooms 11 and 12 keep the zoom-13 step rather than
 * a finer one, so a tile there costs what a zoom-13 tile does. A screen holds the same number of
 * tiles at every zoom, so a screen of slopes at zoom 11 costs what one at zoom 13 does.
 */
internal fun phoneReliefSampleStepPx(zoom: Int): Int =
    when {
        zoom >= PHONE_RELIEF_FINE_ZOOM -> PHONE_RELIEF_FINE_STEP_PX
        zoom >= PHONE_RELIEF_MEDIUM_ZOOM -> PHONE_RELIEF_MEDIUM_STEP_PX
        else -> PHONE_RELIEF_COARSE_STEP_PX
    }

/** Slope samples computed for one tile, each reading four DEM heights; 0 where slopes are off. */
internal fun phoneReliefSamplesPerTile(
    zoom: Int,
    tileSizePx: Int,
): Int {
    if (!phoneReliefVisibleAtZoom(zoom) || tileSizePx <= 0) return 0
    val perSide = ceil(tileSizePx.toDouble() / phoneReliefSampleStepPx(zoom)).toInt()
    return perSide * perSide
}
