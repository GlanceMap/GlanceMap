package com.glancemap.glancemapcompanionapp.refuges

import kotlin.math.roundToInt

/** A share of the 0–100 import progress bar, split further per tile and per overflow part. */
internal data class OsmOverpassProgressSegment(
    val start: Double,
    val end: Double,
) {
    fun percentAt(fraction: Double): Int {
        val clamped = fraction.coerceIn(0.0, 1.0)
        return (start + ((end - start) * clamped)).roundToInt().coerceIn(0, 100)
    }

    fun split(
        index: Int,
        count: Int,
    ): OsmOverpassProgressSegment {
        val safeCount = count.coerceAtLeast(1)
        val span = end - start
        val childStart = start + (span * index.toDouble() / safeCount.toDouble())
        val childEnd = start + (span * (index + 1).toDouble() / safeCount.toDouble())
        return OsmOverpassProgressSegment(start = childStart, end = childEnd)
    }
}
