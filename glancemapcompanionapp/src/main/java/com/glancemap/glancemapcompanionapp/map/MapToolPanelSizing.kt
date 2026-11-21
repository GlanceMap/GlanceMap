package com.glancemap.glancemapcompanionapp.map

internal const val DEFAULT_MAP_TOOL_PANEL_FRACTION = 0.4f
private const val MIN_MAP_TOOL_PANEL_FRACTION = 0.05f
private const val MAX_MAP_TOOL_PANEL_FRACTION = 1f

/** Where a tap on the grip takes the panel: full height, or back to its split size. */
internal enum class MapToolPanelSizeTarget {
    FULL,
    SPLIT,
}

internal val MapToolPanelState.nextSizeTarget: MapToolPanelSizeTarget
    get() = if (mode == MapToolPanelMode.EXPANDED) MapToolPanelSizeTarget.SPLIT else MapToolPanelSizeTarget.FULL

/** Whether [cycleSize] makes the panel taller (a split panel goes full). */
internal fun MapToolPanelState.nextSizeGrows(): Boolean = nextSizeTarget == MapToolPanelSizeTarget.FULL

/** Grip dot rows for a panel size: one row below the default, two from the default up, three for full. */
internal fun mapToolPanelSizeDotRows(
    splitFraction: Float,
    full: Boolean = false,
): Int =
    when {
        full -> 3
        splitFraction < DEFAULT_MAP_TOOL_PANEL_FRACTION -> 1
        else -> 2
    }

/** Dot rows for the size a tap on the grip moves to. */
internal fun MapToolPanelState.nextSizeDotRows(): Int {
    val toFull = nextSizeTarget == MapToolPanelSizeTarget.FULL
    return mapToolPanelSizeDotRows(splitFraction, full = toFull)
}

/** Toggles between full and the split size; the split size is the last one the user dragged to. */
internal fun MapToolPanelState.cycleSize(): MapToolPanelState {
    if (mode == MapToolPanelMode.CLOSED) return this
    return when (nextSizeTarget) {
        MapToolPanelSizeTarget.FULL -> expand()
        MapToolPanelSizeTarget.SPLIT -> copy(mode = MapToolPanelMode.SPLIT)
    }
}

/** A drag sets the split size, which every panel then keeps (40% until the first drag). */
internal fun MapToolPanelState.resize(fraction: Float): MapToolPanelState {
    if (mode == MapToolPanelMode.CLOSED || !fraction.isFinite()) return this
    return copy(mode = MapToolPanelMode.SPLIT, splitFraction = normalizedMapToolPanelFraction(fraction))
}

internal fun MapToolPanelState.normalizedSizing(): MapToolPanelState {
    val normalized = normalizedMapToolPanelFraction(splitFraction)
    return copy(splitFraction = normalized)
}

private fun normalizedMapToolPanelFraction(fraction: Float): Float =
    if (fraction.isFinite()) {
        fraction.coerceIn(MIN_MAP_TOOL_PANEL_FRACTION, MAX_MAP_TOOL_PANEL_FRACTION)
    } else {
        DEFAULT_MAP_TOOL_PANEL_FRACTION
    }

/** Keep the header reachable, including when the window cannot also fit the requested map minimum. */
internal fun mapToolPanelFractionRange(
    axisSizePx: Int,
    minPanelSizePx: Int,
    minMapSizePx: Int,
): ClosedFloatingPointRange<Float> {
    if (axisSizePx <= 0) return DEFAULT_MAP_TOOL_PANEL_FRACTION..DEFAULT_MAP_TOOL_PANEL_FRACTION
    val half = axisSizePx / 2f
    val maximum = 1f - minOf(minMapSizePx.coerceAtLeast(0).toFloat(), half) / axisSizePx
    val minimum = minOf(minPanelSizePx.coerceAtLeast(0).toFloat() / axisSizePx, maximum)
    return minimum.coerceAtLeast(MIN_MAP_TOOL_PANEL_FRACTION)..maximum.coerceAtMost(MAX_MAP_TOOL_PANEL_FRACTION)
}

/** The axis a panel resizes along: horizontal beside a wide map, vertical under a portrait one. */
internal data class MapToolPanelResizeAxis(
    val isWide: Boolean,
    val axisSizePx: Int,
    val fractionRange: ClosedFloatingPointRange<Float>,
    /** Toolbar height inside the panel fraction (portrait), so a closed panel can grow from zero. */
    val launcherPx: Int = 0,
) {
    /** The drag position where a panel opened from a closed bar has no visible body yet. */
    fun closedStartFraction(): Float = launcherPx.toFloat() / axisSizePx.coerceAtLeast(1)

    /** How far (px) a drag at [rawFraction] has pulled the panel below its smallest size. */
    fun closeOverscrollPx(rawFraction: Float): Float {
        val belowSmallest = (fractionRange.start - rawFraction).coerceAtLeast(0f)
        return belowSmallest * axisSizePx
    }
}
