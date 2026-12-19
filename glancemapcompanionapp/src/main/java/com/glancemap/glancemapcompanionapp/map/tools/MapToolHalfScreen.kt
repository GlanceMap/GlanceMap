package com.glancemap.glancemapcompanionapp.map.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.layout.CompanionWidthClass
import com.glancemap.glancemapcompanionapp.layout.LocalCompanionLayoutContext
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapSideInsets

// Wide windows (an unfolded foldable, a tablet, a phone in landscape) keep the portrait bar and panel, in the end
// half of the window: the bar sits at the bottom of that half and a panel rises above it exactly as in portrait.
// The map fills the whole window behind them, except beside a full panel, where it takes only the start half.

/** Whether the bar and its panels take only the end half of the window. */
@Composable
internal fun mapToolsUseHalfScreen(): Boolean {
    val widthClass = LocalCompanionLayoutContext.current.widthClass
    return widthClass != CompanionWidthClass.COMPACT
}

/** Width the bar and its panels take in a window [windowWidth] wide: half of it, or all of it. */
internal fun mapToolColumnWidth(
    windowWidth: Int,
    halfScreen: Boolean,
): Int = if (halfScreen) windowWidth / 2 else windowWidth

/**
 * How much of the map's end edge an open panel covers, so map buttons stay beside it. Only a half-screen panel
 * covers it; in portrait the map ends above the panel instead.
 */
internal val LocalMapToolPanelEndInset = staticCompositionLocalOf { 0.dp }

/**
 * What an open half-screen panel does to the map. A split panel lies over the map that fills the window:
 * [endInset] keeps the map buttons beside it, and [rendererSides] moves the renderers' centre into the half it
 * leaves (see `PhoneMapVisibleArea`). A full panel takes its whole half, so the map, with every overlay on it,
 * stops at its edge instead ([mapBesidePanel]). With either open, the bar no longer lies over the map's bottom
 * ([barBesideMap]).
 */
@Immutable
internal data class MapToolHalfScreenCover(
    val endInset: Dp = 0.dp,
    val rendererSides: PhoneMapSideInsets = PhoneMapSideInsets.NONE,
    val mapBesidePanel: Boolean = false,
    val barBesideMap: Boolean = false,
)

/**
 * The cover of a panel open in [panelMode] in the end half of a window [windowWidthPx] wide; none outside the
 * [halfScreen] layout or when [panelMode] is null (no panel open).
 */
@Composable
internal fun mapToolHalfScreenCover(
    halfScreen: Boolean,
    panelMode: MapToolPanelMode?,
    windowWidthPx: Int,
): MapToolHalfScreenCover {
    val coveredPx = mapToolColumnWidth(windowWidthPx, halfScreen = true)
    val endIsRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    val coveredDp = with(LocalDensity.current) { coveredPx.toDp() }
    return when {
        !halfScreen || panelMode == null || panelMode == MapToolPanelMode.CLOSED -> MapToolHalfScreenCover()
        panelMode == MapToolPanelMode.EXPANDED -> MapToolHalfScreenCover(mapBesidePanel = true, barBesideMap = true)
        else ->
            MapToolHalfScreenCover(
                endInset = coveredDp,
                rendererSides =
                    if (endIsRight) PhoneMapSideInsets(rightPx = coveredPx) else PhoneMapSideInsets(leftPx = coveredPx),
                barBesideMap = true,
            )
    }
}

/** Width of the map in a window [windowWidth] wide: all of it, or what is left beside a [columnWidth] full panel. */
internal fun mapToolMapWidth(
    windowWidth: Int,
    columnWidth: Int,
    cover: MapToolHalfScreenCover,
): Int = if (cover.mapBesidePanel) windowWidth - columnWidth else windowWidth

/** Height the bottom bar covers under the centre of the map; a half-screen bar sits beside the centre. */
@Composable
internal fun mapToolbarCoverHeight(toolbarVisible: Boolean): Dp {
    val coversMap = toolbarVisible && !mapToolsUseHalfScreen()
    return if (coversMap) LocalMapToolbarHeight.current else 0.dp
}
