package com.glancemap.glancemapcompanionapp.map.layers

// The order of the Layers panel's shortcut and overlay tiles: saved-order upgrades and drag-and-drop geometry.

/** The saved order is also written when nothing was rearranged, so a new default order is applied to it once. */
internal fun List<PhoneLayerShortcut>.inDefaultOrder(): List<PhoneLayerShortcut> = sortedBy { it.ordinal }

/**
 * A saved tile order written at [savedVersion]: tiles added in a later version join it right after the nearest tile
 * that comes before them in the default order [entries] (first when none is shown). The user's own order and
 * hidden tiles stay as they were.
 */
internal fun <T> List<T>.withTilesAddedSince(
    savedVersion: Int,
    entries: List<T>,
    addedInVersion: (T) -> Int,
): List<T> =
    entries
        .filter { addedInVersion(it) > savedVersion && it !in this }
        .fold(this) { order, tile ->
            val before = entries.subList(0, entries.indexOf(tile)).lastOrNull { it in order }
            order.toMutableList().apply { add(if (before == null) 0 else order.indexOf(before) + 1, tile) }
        }

/** Shortcuts saved at [savedVersion], brought up to [SHORTCUT_ORDER_VERSION]. */
internal fun List<PhoneLayerShortcut>.upgradedShortcutOrder(savedVersion: Int): List<PhoneLayerShortcut> {
    // Version 1 applied the then new default order once.
    val ordered = if (savedVersion >= 1) this else inDefaultOrder()
    return ordered.withTilesAddedSince(savedVersion, PhoneLayerShortcut.entries) { it.addedInOrderVersion }
}

/** Overlays saved at [savedVersion], brought up to [OVERLAY_ORDER_VERSION]. */
internal fun List<PhoneLayerOverlay>.upgradedOverlayOrder(savedVersion: Int): List<PhoneLayerOverlay> {
    val entries = PhoneLayerOverlay.entries
    return withTilesAddedSince(savedVersion, entries) { it.addedInOrderVersion }
}

/**
 * Until [FEWER_TILES_ORDER_VERSION] every tile was shown by default, and that full list was saved along with any other
 * panel preference. Such a list was never edited, so it gives way to the shorter default.
 */
internal fun <T> List<T>.isUneditedFullOrder(
    savedVersion: Int,
    entries: List<T>,
): Boolean = savedVersion < FEWER_TILES_ORDER_VERSION && this == entries

/** The shortcut and overlay order version from which only some tiles show by default. */
private const val FEWER_TILES_ORDER_VERSION = 5

/** Raise when the default shortcut order changes or a shortcut is added, to apply it once to saved orders. */
internal const val SHORTCUT_ORDER_VERSION = 6

/** Raise when an overlay is added, with its [PhoneLayerOverlay.addedInOrderVersion], so saved orders gain it. */
internal const val OVERLAY_ORDER_VERSION = 5

/** Moves the tile at [fromIndex] to [toIndex] within the visible list. */
internal fun <T> List<T>.movedLayerTile(
    fromIndex: Int,
    toIndex: Int,
): List<T> {
    if (fromIndex !in indices || toIndex !in indices || fromIndex == toIndex) return this
    return toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}
