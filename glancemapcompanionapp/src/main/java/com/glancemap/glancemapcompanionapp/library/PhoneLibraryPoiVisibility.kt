package com.glancemap.glancemapcompanionapp.library

import androidx.compose.ui.state.ToggleableState
import com.glancemap.glancemapcompanionapp.map.MapToolsPanelActions
import com.glancemap.glancemapcompanionapp.map.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.map.storedId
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
    val shown = if (isEnabled) (shownTotal - hiddenOneByOne).coerceAtLeast(0) else 0
    return PhoneLibraryFolderVisibilityCount(shown, total)
}

/** All, some or no POIs of the scope are shown; a hidden file shows none. */
internal fun PhoneMapPoiSource.visibilityState(categoryId: Int?): ToggleableState {
    val scope = categoryId?.let(::categoryTree) ?: categories.map(PoiSqliteCategory::id).toSet()
    val hidden = scope.count { it in disabledCategoryIds }
    val count = visibilityCount(categoryId)
    return when {
        !isEnabled || (scope.isNotEmpty() && hidden == scope.size) -> ToggleableState.Off
        hidden == 0 && count.shown == count.total -> ToggleableState.On
        hidden == 0 && count.shown == 0 -> ToggleableState.Off
        else -> ToggleableState.Indeterminate
    }
}

/** A listed POI is on the map unless its file or category is hidden, or it was hidden on its own. */
internal fun PhoneMapPoiSource.isPoiShown(
    poi: PhoneMapPoi,
    categoryId: Int?,
): Boolean = listedScopeShown(categoryId) && poi.storedId() !in hiddenPois

/** The listed scope's categories are on the map, so single POIs in it can be switched. */
internal fun PhoneMapPoiSource.listedScopeShown(categoryId: Int?): Boolean {
    val scope = categoryId?.let(::categoryTree) ?: categories.map(PoiSqliteCategory::id).toSet()
    return isEnabled && scope.none { it in disabledCategoryIds }
}

/** Showing a category also shows its file, so switching one on always puts it on the map. */
internal fun setPoiScopeVisible(
    source: PhoneMapPoiSource,
    categoryId: Int?,
    visible: Boolean,
    actions: PhoneLibraryActions,
    mapActions: MapToolsPanelActions,
) {
    val scope = categoryId?.let(source::categoryTree) ?: source.categories.map(PoiSqliteCategory::id).toSet()
    if (categoryId == null) mapActions.onPoiSourceVisibilityChanged(source.fileName, visible)
    if (visible && !source.isEnabled) mapActions.onPoiSourceVisibilityChanged(source.fileName, true)
    if (scope.isNotEmpty() && (categoryId != null || visible)) {
        actions.onPoiCategoriesVisible(source.fileName, scope, visible)
    }
}
