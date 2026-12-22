package com.glancemap.glancemapcompanionapp.map.settings

import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.render.countryCode

/** Off until the user turns them on: every national map, and the sea map. */
internal val DEFAULT_HIDDEN_ONLINE_MAP_SOURCES: Set<PhoneOnlineMapSource> =
    PhoneOnlineMapSource.entries
        .filter { it.countryCode != null || it == PhoneOnlineMapSource.OPEN_WATERS_SEAMAP }
        .toSet()

/** National maps that were first added switched on for every install that already had saved settings. */
internal val NATIONAL_SOURCES_ADDED_SWITCHED_ON: Set<PhoneOnlineMapSource> =
    setOf(
        PhoneOnlineMapSource.BASEMAP_AT,
        PhoneOnlineMapSource.BASEMAP_AT_ORTHOPHOTO,
        PhoneOnlineMapSource.CUZK_TOPO,
        PhoneOnlineMapSource.CUZK_ORTHOPHOTO,
        PhoneOnlineMapSource.BAYERN_TOPO,
        PhoneOnlineMapSource.BAYERN_ORTHOPHOTO,
        PhoneOnlineMapSource.GSI_TOPO,
        PhoneOnlineMapSource.GSI_ORTHOPHOTO,
        PhoneOnlineMapSource.KARTVERKET_TOPO,
        PhoneOnlineMapSource.IGN_SPAIN_TOPO,
        PhoneOnlineMapSource.IGN_SPAIN_ORTHOPHOTO,
        PhoneOnlineMapSource.ICGC_TOPO,
        PhoneOnlineMapSource.SWISS_TOPO_WINTER,
    )

/**
 * The hidden maps from their [saved] names, or the defaults when none were saved. The maps that were added
 * switched on are hidden once, unless [nationalMapsOffApplied] or [seaMapOffApplied] says that was done;
 * every other choice is kept.
 */
internal fun parsePhoneHiddenOnlineSources(
    saved: Set<String>?,
    nationalMapsOffApplied: Boolean,
    seaMapOffApplied: Boolean,
): Set<PhoneOnlineMapSource> {
    if (saved == null) return DEFAULT_HIDDEN_ONLINE_MAP_SOURCES
    return buildSet {
        PhoneOnlineMapSource.entries.filterTo(this) { it.name in saved }
        if (!nationalMapsOffApplied) addAll(NATIONAL_SOURCES_ADDED_SWITCHED_ON)
        if (!seaMapOffApplied) add(PhoneOnlineMapSource.OPEN_WATERS_SEAMAP)
    }
}

/**
 * Default picker orders of earlier versions. Loading always saves the normalized order, so a saved list equal
 * to one of these was never rearranged by the user and moves to the current default order; any other saved
 * order is kept, with new maps appended.
 */
internal val LEGACY_DEFAULT_ONLINE_SOURCE_ORDER =
    listOf(
        "OPEN_TOPO",
        "OPEN_STREET_MAP",
        "OPEN_FREE_MAP",
        "CYCLOSM",
        "ESRI_WORLD_IMAGERY",
        "BKG_TOPPLUS_OPEN",
        "PLAN_IGN_V2",
        "TRACESTRACK_TOPO",
        "SATELLITE",
        "IGN_ORTHOPHOTO",
        "SWISS_TOPO",
        "SWISS_IMAGE",
        "USGS_TOPO",
        "USGS_IMAGERY",
        "OPEN_WATERS_SEAMAP",
    )

/** Grouped by country but not alphabetical inside a group; compared without the winter map, see [isUntouched]. */
internal val LEGACY_GROUPED_ONLINE_SOURCE_ORDER =
    listOf(
        "OPEN_TOPO",
        "OPEN_STREET_MAP",
        "OPEN_FREE_MAP",
        "CYCLOSM",
        "ESRI_WORLD_IMAGERY",
        "TRACESTRACK_TOPO",
        "SATELLITE",
        "OPEN_WATERS_SEAMAP",
        "BASEMAP_AT",
        "BASEMAP_AT_ORTHOPHOTO",
        "CUZK_TOPO",
        "CUZK_ORTHOPHOTO",
        "PLAN_IGN_V2",
        "IGN_ORTHOPHOTO",
        "BKG_TOPPLUS_OPEN",
        "BAYERN_TOPO",
        "BAYERN_ORTHOPHOTO",
        "GSI_TOPO",
        "GSI_ORTHOPHOTO",
        "KARTVERKET_TOPO",
        "IGN_SPAIN_TOPO",
        "IGN_SPAIN_ORTHOPHOTO",
        "ICGC_TOPO",
        "SWISS_TOPO",
        "SWISS_IMAGE",
        "USGS_TOPO",
        "USGS_IMAGERY",
    )

/** Alphabetical inside every group, with TopPlusOpen under Germany; worldwide maps have their old order again. */
internal val LEGACY_ALPHABETICAL_ONLINE_SOURCE_ORDER =
    listOf(
        "CYCLOSM",
        "ESRI_WORLD_IMAGERY",
        "OPEN_WATERS_SEAMAP",
        "OPEN_FREE_MAP",
        "OPEN_STREET_MAP",
        "OPEN_TOPO",
        "SATELLITE",
        "TRACESTRACK_TOPO",
        "BASEMAP_AT",
        "BASEMAP_AT_ORTHOPHOTO",
        "CUZK_ORTHOPHOTO",
        "CUZK_TOPO",
        "IGN_ORTHOPHOTO",
        "PLAN_IGN_V2",
        "BAYERN_ORTHOPHOTO",
        "BAYERN_TOPO",
        "BKG_TOPPLUS_OPEN",
        "GSI_ORTHOPHOTO",
        "GSI_TOPO",
        "KARTVERKET_TOPO",
        "ICGC_TOPO",
        "IGN_SPAIN_TOPO",
        "IGN_SPAIN_ORTHOPHOTO",
        "SWISS_IMAGE",
        "SWISS_TOPO",
        "SWISS_TOPO_WINTER",
        "USGS_IMAGERY",
        "USGS_TOPO",
    )

/** The winter map came a little after the other national maps, so it was saved either in its place or at the end. */
private fun isUntouched(saved: List<String>): Boolean =
    saved == LEGACY_DEFAULT_ONLINE_SOURCE_ORDER ||
        saved == LEGACY_ALPHABETICAL_ONLINE_SOURCE_ORDER ||
        saved.filterNot { it == PhoneOnlineMapSource.SWISS_TOPO_WINTER.name } == LEGACY_GROUPED_ONLINE_SOURCE_ORDER

/** The saved picker order before normalization; an untouched legacy default yields the current default. */
internal fun parsePhoneOnlineSourceOrder(saved: String?): List<PhoneOnlineMapSource> =
    saved
        ?.split(',')
        ?.takeUnless(::isUntouched)
        ?.mapNotNull { sourceName -> PhoneOnlineMapSource.entries.firstOrNull { it.name == sourceName } }
        .orEmpty()

internal fun normalizePhoneOnlineSourceOrder(order: List<PhoneOnlineMapSource>): List<PhoneOnlineMapSource> =
    (
        order +
            PhoneOnlineMapSource.entries
    ).distinct()

internal fun reorderPhoneOnlineSourceOrder(
    order: List<PhoneOnlineMapSource>,
    visibleSources: List<PhoneOnlineMapSource>,
    source: PhoneOnlineMapSource,
    targetIndex: Int,
): List<PhoneOnlineMapSource> {
    val normalizedOrder = normalizePhoneOnlineSourceOrder(order)
    val visible = visibleSources.toSet()
    val visibleOrder = normalizedOrder.filter { it in visible }
    val currentIndex = visibleOrder.indexOf(source)
    if (currentIndex < 0) return normalizedOrder

    val reorderedVisible = visibleOrder.toMutableList()
    reorderedVisible.add(targetIndex.coerceIn(visibleOrder.indices), reorderedVisible.removeAt(currentIndex))
    var nextVisibleIndex = 0
    return normalizedOrder.map { item ->
        if (item in visible) reorderedVisible[nextVisibleIndex++] else item
    }
}
