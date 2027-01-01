package com.glancemap.glancemapcompanionapp.library

import androidx.compose.ui.state.ToggleableState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.poi.showsAnyOf
import com.glancemap.glancemapcompanionapp.map.poi.storedId
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory

/**
 * POIs shown on the map out of the POIs in the scope; `null` means the whole file. A POI filed under several
 * categories counts once. Only categories switched on in this scope count, so a hidden folder reads 0 even when
 * some of its POIs show through another folder.
 */
internal fun PhoneMapPoiSource.visibilityCount(categoryId: Int?): PhoneLibraryFolderVisibilityCount {
    if (categories.isEmpty()) {
        val total = poiCount ?: 0
        val shown = if (isEnabled) (total - hiddenPois.size).coerceAtLeast(0) else 0
        return PhoneLibraryFolderVisibilityCount(shown, total)
    }
    val scope = scopeOf(categoryId)
    val total = places.placesIn(scope)
    val shownIds = scope - disabledCategoryIds
    val hiddenOneByOne = hiddenPois.values.count { filed -> filed.any(shownIds::contains) }
    val shownOneByOne = shownPois.values.count { filed -> filed.any(scope::contains) && filed.none(shownIds::contains) }
    val shown = places.placesIn(shownIds) - hiddenOneByOne + shownOneByOne
    return PhoneLibraryFolderVisibilityCount(if (isEnabled) shown.coerceIn(0, total) else 0, total)
}

private fun PhoneMapPoiSource.scopeOf(categoryId: Int?): Set<Int> {
    if (categoryId != null) return categoryTree(categoryId)
    return categories.mapTo(mutableSetOf(), PoiSqliteCategory::id)
}

/**
 * The categories of the scope that hold POIs themselves. The others only group them, so whether they were switched
 * says nothing: a folder whose sub-folders are all on again is on.
 */
internal fun PhoneMapPoiSource.placeCategories(categoryId: Int?): Set<Int> {
    val scope = scopeOf(categoryId)
    val holdPlaces = categories.filter { it.id in scope && it.directCount > 0 }.map(PoiSqliteCategory::id)
    return holdPlaces.toSet().ifEmpty { scope }
}

/** All, some or no POIs of the scope are shown; a hidden file shows none. */
internal fun PhoneMapPoiSource.visibilityState(categoryId: Int?): ToggleableState {
    val hidden = placeCategories(categoryId).count { it in disabledCategoryIds }
    val count = visibilityCount(categoryId)
    return when {
        !isEnabled -> ToggleableState.Off
        hidden == 0 && count.shown == count.total -> ToggleableState.On
        count.shown == 0 -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }
}

/**
 * A listed POI follows its categories unless it was switched on its own: hidden inside a shown
 * category, or shown inside a hidden one. One that is also in another category that is on shows, although
 * the listed category is off. A hidden file shows none.
 */
internal fun PhoneMapPoiSource.isPoiShown(
    poi: PhoneMapPoi,
    categoryId: Int?,
): Boolean {
    val id = poi.storedId()
    return when {
        !isEnabled || id in hiddenPois -> false
        id in shownPois -> true
        else -> poi.categoryIds?.let(::showsAnyOf) ?: listedScopeShown(categoryId)
    }
}

/** The listed scope's categories are on the map, so single POIs in it can be switched. */
internal fun PhoneMapPoiSource.listedScopeShown(categoryId: Int?): Boolean {
    if (!isEnabled) return false
    return placeCategories(categoryId).none { it in disabledCategoryIds }
}

/** What switching a scope on or off changes, worked out before any of it is applied. */
internal data class PhoneLibraryPoiScopeChange(
    /** The file's new switch, or `null` to leave it. */
    val fileVisible: Boolean?,
    /** Other categories to hide first, so revealing one category of a hidden file shows only it. */
    val othersHidden: Set<Int>,
    /** The scope's categories to switch, to [visible]. */
    val categories: Set<Int>,
    val visible: Boolean,
)

/**
 * The file's switch covers the whole file. A category switched on in a hidden file turns the file on
 * with its other categories off, so only that category appears rather than every sibling with it.
 */
internal fun PhoneMapPoiSource.scopeChange(
    categoryId: Int?,
    visible: Boolean,
): PhoneLibraryPoiScopeChange {
    val all = categories.map(PoiSqliteCategory::id).toSet()
    val revealing = categoryId != null && visible && !isEnabled
    val scope = categoryId?.let(::categoryTree)
    return when {
        // The file switch: switching the file on also shows all of its categories.
        scope == null -> PhoneLibraryPoiScopeChange(visible, emptySet(), if (visible) all else emptySet(), true)
        revealing -> PhoneLibraryPoiScopeChange(true, all - scope, scope, true)
        else -> PhoneLibraryPoiScopeChange(null, emptySet(), scope, visible)
    }
}

/**
 * Applies [scopeChange]: the other categories first, then the scope, then the file. The file comes last because
 * switching on a file with every folder off shows them all.
 */
internal fun setPoiScopeVisible(
    source: PhoneMapPoiSource,
    categoryId: Int?,
    visible: Boolean,
    actions: PhoneLibraryActions,
    mapActions: MapToolsPanelActions,
) {
    val change = source.scopeChange(categoryId, visible)
    if (change.othersHidden.isNotEmpty()) actions.onPoiCategoriesVisible(source.fileName, change.othersHidden, false)
    if (change.categories.isNotEmpty()) {
        actions.onPoiCategoriesVisible(source.fileName, change.categories, change.visible)
    }
    change.fileVisible?.let { mapActions.onPoiSourceVisibilityChanged(source.fileName, it) }
}
