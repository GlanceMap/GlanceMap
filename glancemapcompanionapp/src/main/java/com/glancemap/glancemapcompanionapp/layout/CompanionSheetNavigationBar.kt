package com.glancemap.glancemapcompanionapp.layout

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity

/**
 * Keeps the content of a bottom sheet that can open at half height from showing behind the navigation bar.
 *
 * A half-open sheet is laid out at its full height and moved down, so its own navigation bar padding is below
 * the screen and the content reaches the system buttons. This only stops drawing there: the sheet's size, its
 * half height and its scrolling stay the same, and a fully open sheet is not affected. Put it before
 * `verticalScroll`.
 */
@Composable
internal fun Modifier.clipSheetContentAboveNavigationBar(): Modifier {
    val navigationBarPx = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    var roomBelowTopPx by remember { mutableFloatStateOf(Float.POSITIVE_INFINITY) }
    return onGloballyPositioned { coordinates ->
        val windowHeightPx = coordinates.findRootCoordinates().size.height
        roomBelowTopPx = windowHeightPx - coordinates.localToRoot(Offset.Zero).y
    }.drawWithContent {
        clipRect(bottom = sheetContentVisibleHeightPx(size.height, roomBelowTopPx, navigationBarPx)) {
            this@drawWithContent.drawContent()
        }
    }
}

/** How much of the content shows when [roomBelowTopPx] of window, navigation bar included, is below its top. */
internal fun sheetContentVisibleHeightPx(
    contentHeightPx: Float,
    roomBelowTopPx: Float,
    navigationBarPx: Int,
): Float = (roomBelowTopPx - navigationBarPx).coerceAtMost(contentHeightPx).coerceAtLeast(0f)
