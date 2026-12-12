package com.glancemap.glancemapcompanionapp.library

import androidx.compose.ui.state.ToggleableState
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.poi.storedId
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategory

/** POIs shown on the map out of the POIs in the scope; `null` means the whole file. */
internal fun PhoneMapPoiSource.visibilityCount(categoryId: Int?): PhoneLibraryFolderVisibilityCount {
    if (categories.isEmpty()) {
        val total = poiCount ?: 0
        val shown = if (isEnabled) (total - hiddenPois.size).coerceAtLeast(0) else 0
        return PhoneLibraryFolderVisibilityCount(shown, total)
    }
    val scope = categoryId?.let(::categoryTree) ?: categories.map(PoiSqliteCategory::id).toSet()
    val inScope = categories.filter { it.id in scope }
    val total = inScope.sumOf(PoiSqliteCategory::directCount)
    val shownIds = inScope.map(PoiSqliteCategory::id).filterNot { it in disabledCategoryIds }.toSet()
    val shownTotal = inScope.filter { it.id in shownIds }.sumOf(PoiSqliteCategory::directCount)
    val hiddenOneByOne = hiddenPois.values.sumOf { filed -> filed.count { it in shownIds } }
    val hiddenIds = inScope.map(PoiSqliteCategory::id).filter { it in disabledCategoryIds }.toSet()
    val shownOneByOne = shownPois.values.sumOf { filed -> filed.count { it in hiddenIds } }
    val shown = if (isEnabled) (shownTotal - hiddenOneByOne + shownOneByOne).coerceIn(0, total) else 0
    return PhoneLibraryFolderVisibilityCount(shown, total)
}

/** All, some or no POIs of the scope are shown; a hidden file shows none. */
internal fun PhoneMapPoiSource.visibilityState(categoryId: Int?): ToggleableState {
    val scope = categoryId?.let(::categoryTree) ?: categories.map(PoiSqliteCategory::id).toSet()
    val hidden = scope.count { it in disabledCategoryIds }
    val count = visibilityCount(categoryId)
    return when {
        !isEnabled -> ToggleableState.Off
        hidden == 0 && count.shown == count.total -> ToggleableState.On
        count.shown == 0 -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }
}

/**
 * A listed POI follows its category unless it was switched on its own: hidden inside a shown
 * category, or shown inside a hidden one. A hidden file shows none.
 */
internal fun PhoneMapPoiSource.isPoiShown(
    poi: PhoneMapPoi,
    categoryId: Int?,
): Boolean {
    val id = poi.storedId()
    return when {
        !isEnabled -> false
        listedScopeShown(categoryId) -> id !in hiddenPois
        else -> id in shownPois
    }
}

/** The listed scope's categories are on the map, so single POIs in it can be switched. */
internal fun PhoneMapPoiSource.listedScopeShown(categoryId: Int?): Boolean {
    val scope = categoryId?.let(::categoryTree) ?: categories.map(PoiSqliteCategory::id).toSet()
    return isEnabled && scope.none { it in disabledCategoryIds }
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

/** Applies [scopeChange]: the other categories first, then the file, then the scope. */
internal fun setPoiScopeVisible(
    source: PhoneMapPoiSource,
    categoryId: Int?,
    visible: Boolean,
    actions: PhoneLibraryActions,
    mapActions: MapToolsPanelActions,
) {
    val change = source.scopeChange(categoryId, visible)
    if (change.othersHidden.isNotEmpty()) actions.onPoiCategoriesVisible(source.fileName, change.othersHidden, false)
    change.fileVisible?.let { mapActions.onPoiSourceVisibilityChanged(source.fileName, it) }
    if (change.categories.isNotEmpty()) {
        actions.onPoiCategoriesVisible(source.fileName, change.categories, change.visible)
    }
}
