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
// The map fills the whole window behind them.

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
 * What an open half-screen panel covers of the map that fills the window: [endInset] keeps the map buttons beside
 * it, and [rendererSides] moves the renderers' centre into the half it leaves (see `PhoneMapVisibleArea`).
 */
@Immutable
internal data class MapToolHalfScreenCover(
    val endInset: Dp = 0.dp,
    val rendererSides: PhoneMapSideInsets = PhoneMapSideInsets.NONE,
)

/** The cover of a panel open in the end half of a window [windowWidthPx] wide, or none when [panelOpen] is false. */
@Composable
internal fun mapToolHalfScreenCover(
    panelOpen: Boolean,
    windowWidthPx: Int,
): MapToolHalfScreenCover {
    if (!panelOpen) return MapToolHalfScreenCover()
    val coveredPx = mapToolColumnWidth(windowWidthPx, halfScreen = true)
    val endIsRight = LocalLayoutDirection.current == LayoutDirection.Ltr
    return MapToolHalfScreenCover(
        endInset = with(LocalDensity.current) { coveredPx.toDp() },
        rendererSides =
            if (endIsRight) PhoneMapSideInsets(rightPx = coveredPx) else PhoneMapSideInsets(leftPx = coveredPx),
    )
}

/** Height the bottom bar covers under the centre of the map; a half-screen bar sits beside the centre. */
@Composable
internal fun mapToolbarCoverHeight(toolbarVisible: Boolean): Dp {
    val coversMap = toolbarVisible && !mapToolsUseHalfScreen()
    return if (coversMap) LocalMapToolbarHeight.current else 0.dp
}
