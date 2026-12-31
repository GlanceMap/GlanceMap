package com.glancemap.glancemapcompanionapp.map.camera

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt

/**
 * Keeps map renderers at full height while a portrait panel is docked over the map, so resizing the
 * panel only moves the visible area instead of resizing (and redrawing) the renderer every frame.
 */
internal const val PHONE_MAP_FULL_HEIGHT_RENDERER_ENABLED = true

/**
 * How much of a full-height map renderer the docked tool panel covers at the bottom.
 *
 * The map overlays stay in the visible area; only the renderers extend underneath the panel. Every
 * renderer centres its camera, rotation pivot and screen-centre maths on the visible area instead of
 * its view centre, so the map looks exactly as if it had been resized to the visible area.
 */
@Stable
internal class PhoneMapVisibleArea {
    var bottomInsetPx by mutableIntStateOf(0)
        internal set

    /**
     * Width a wide window's half-screen panel covers at one side of the map. The renderers already fill the
     * window there, so only their centring moves; it is never combined with [bottomInsetPx].
     */
    var sideInsets by mutableStateOf(PhoneMapSideInsets.NONE)
        internal set

    /** Height of the window the insets were worked out for; 0 until it is known. */
    var windowHeightPx by mutableIntStateOf(0)
        internal set

    /** A portrait panel sits below the map, which leaves only a strip of map above it. */
    var panelBelow by mutableStateOf(false)
        internal set

    /** Height of the map comparison slider above the bottom map buttons; 0 while it is not shown. */
    var blendBarHeightPx by mutableIntStateOf(0)
        internal set

    /** Height of the weather time bar, which sits above the comparison slider; 0 while it is not shown. */
    var weatherBarHeightPx by mutableIntStateOf(0)
        internal set
}

/** Renderer pixels a panel covers at the left or the right edge (physical sides, whatever the layout direction). */
@Immutable
internal data class PhoneMapSideInsets(
    val leftPx: Int = 0,
    val rightPx: Int = 0,
) {
    companion object {
        val NONE = PhoneMapSideInsets()
    }
}

/** What tool panels cover of a renderer, read from [PhoneMapVisibleArea] as one value. */
@Immutable
internal data class PhoneMapPanelCover(
    val bottomInsetPx: Int = 0,
    val sideInsets: PhoneMapSideInsets = PhoneMapSideInsets.NONE,
    val windowHeightPx: Int = 0,
) {
    /**
     * Whether only a docked panel's height changed since [previous]. A turned, folded or resized window changes the
     * renderer itself, so there the map keeps its centre instead of its place on screen.
     */
    fun isPanelResizeOf(previous: PhoneMapPanelCover): Boolean =
        bottomInsetPx != previous.bottomInsetPx &&
            windowHeightPx > 0 &&
            this == previous.copy(bottomInsetPx = bottomInsetPx)
}

internal val PhoneMapVisibleArea.panelCover: PhoneMapPanelCover
    get() = PhoneMapPanelCover(bottomInsetPx, sideInsets, windowHeightPx)

internal val LocalPhoneMapVisibleArea = staticCompositionLocalOf { PhoneMapVisibleArea() }

/** Extends a renderer under the docked panel. Reads the inset at layout time, so it never recomposes. */
internal fun Modifier.phoneMapFullHeightRenderer(viewport: PhoneMapVisibleArea): Modifier =
    layout { measurable, constraints ->
        val inset = viewport.bottomInsetPx
        if (inset <= 0 || !constraints.hasBoundedHeight) {
            val placeable = measurable.measure(constraints)
            return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        }
        val fullHeight = constraints.maxHeight + inset
        val placeable =
            measurable.measure(
                Constraints(
                    minWidth = constraints.minWidth,
                    maxWidth = constraints.maxWidth,
                    minHeight = fullHeight,
                    maxHeight = fullHeight,
                ),
            )
        layout(placeable.width, constraints.maxHeight) { placeable.place(0, 0) }
    }

/**
 * Portrait split panel height below the map; the fraction includes the toolbar overlaying the map.
 * [closeOverscrollPx] is how far a closing drag has pulled the panel below its smallest size.
 */
internal fun mapToolPortraitPanelHeightPx(
    heightPx: Int,
    panelFraction: Float,
    launcherHeightPx: Int,
    closeOverscrollPx: Float = 0f,
): Int =
    (
        (heightPx * panelFraction).roundToInt() - launcherHeightPx.coerceAtMost(heightPx) -
            closeOverscrollPx.coerceAtLeast(0f).roundToInt()
    ).coerceAtLeast(0)

/** Height of the part of a renderer that is not under the docked panel. */
internal fun phoneMapVisibleHeightPx(
    rendererHeightPx: Int,
    bottomInsetPx: Int,
): Int = (rendererHeightPx - bottomInsetPx.coerceAtLeast(0)).coerceAtLeast(1)

/** Vertical centre of the visible area, in renderer pixels. */
internal fun phoneMapVisibleCenterYPx(
    rendererHeightPx: Int,
    bottomInsetPx: Int,
): Float = phoneMapVisibleHeightPx(rendererHeightPx, bottomInsetPx) / 2f

/**
 * Converts a centre position expressed as a fraction of the visible area into a fraction of the
 * whole renderer, for renderers (Mapsforge) that place their camera centre by view fraction.
 */
internal fun phoneMapRendererCenterFraction(
    visibleFraction: Float,
    rendererHeightPx: Int,
    bottomInsetPx: Int,
): Float =
    if (rendererHeightPx <= 0) {
        visibleFraction
    } else {
        visibleFraction * phoneMapVisibleHeightPx(rendererHeightPx, bottomInsetPx) / rendererHeightPx
    }

/** Horizontal centre of the part of a renderer that [sideInsets] leaves visible, in renderer pixels. */
internal fun phoneMapVisibleCenterXPx(
    rendererWidthPx: Int,
    sideInsets: PhoneMapSideInsets,
): Float {
    val left = sideInsets.leftPx.coerceAtLeast(0)
    val covered = left + sideInsets.rightPx.coerceAtLeast(0)
    return left + (rendererWidthPx - covered).coerceAtLeast(1) / 2f
}
