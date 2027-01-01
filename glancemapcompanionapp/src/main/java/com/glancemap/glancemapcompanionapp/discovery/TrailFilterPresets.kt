package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.R
import kotlin.math.abs

/**
 * A filter's ready-made ranges: [limits], in [unit], cut everything into pieces, the last one open. Pieces side by side
 * can be combined.
 */
internal data class TrailFilterPresets(
    val unit: Double,
    val limits: List<Int>,
) {
    fun range(pieces: IntRange): TrailRange =
        if (pieces.isEmpty()) {
            TrailRange()
        } else {
            TrailRange(limits.getOrNull(pieces.first - 1)?.times(unit), limits.getOrNull(pieces.last)?.times(unit))
        }

    /** The pieces that make up [range]; none when it is off, null when the hiker wrote other numbers. */
    fun pieces(range: TrailRange): IntRange? {
        if (!range.isActive) return IntRange.EMPTY
        val first = range.min?.let { min -> indexOf(min) + 1 } ?: 0
        val last = range.max?.let(::indexOf) ?: limits.size
        val written = range.min != null && first == 0 || last < 0
        return (first..last).takeUnless { written || it.isEmpty() }
    }

    /** Stored values are less exact than the limits. */
    private fun indexOf(value: Double): Int = limits.indexOfFirst { abs(it * unit - value) < unit * LIMIT_MATCH }
}

/** Taps piece [index]: a neighbour is added, a selected end is taken off, anything else starts over with it. */
internal fun IntRange.toggled(index: Int): IntRange =
    when {
        isEmpty() -> index..index
        index == first -> first + 1..last
        index == last -> first..last - 1
        index == first - 1 -> index..last
        index == last + 1 -> first..index
        else -> index..index
    }

private const val LIMIT_MATCH = 0.001

internal fun TrailFilterKind.presets(isMetric: Boolean): TrailFilterPresets =
    when (this) {
        TrailFilterKind.TIME -> TrailFilterPresets(unit = 3_600.0, limits = listOf(2, 4, 6))
        TrailFilterKind.CLIMB ->
            if (isMetric) {
                TrailFilterPresets(unit = 1.0, limits = listOf(300, 600, 1_000))
            } else {
                TrailFilterPresets(unit = 0.3048, limits = listOf(1_000, 2_000, 3_000))
            }
        else ->
            if (isMetric) {
                TrailFilterPresets(unit = 1_000.0, limits = listOf(5, 10, 20))
            } else {
                TrailFilterPresets(unit = 1_609.344, limits = listOf(3, 6, 12))
            }
    }

internal fun TrailFilterKind.unitLabel(isMetric: Boolean): Int =
    when (this) {
        TrailFilterKind.TIME -> R.string.trails_filter_unit_hours
        TrailFilterKind.CLIMB -> if (isMetric) R.string.trails_filter_unit_m else R.string.trails_filter_unit_ft
        else -> if (isMetric) R.string.trails_filter_unit_km else R.string.trails_filter_unit_mi
    }
