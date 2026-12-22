package com.glancemap.glancemapcompanionapp.discovery

import kotlin.math.roundToInt

/** A filter's slider: [steps] steps of [unit]. Its two ends leave the range open, so the last step means "or more". */
internal data class TrailFilterScale(
    val unit: Double,
    val steps: Int,
) {
    fun step(value: Double): Int = (value / unit).roundToInt()

    fun thumbs(range: TrailRange): ClosedFloatingPointRange<Float> {
        val low = range.min?.let(::step)?.coerceIn(0, steps) ?: 0
        val high = range.max?.let(::step)?.coerceIn(low, steps) ?: steps
        return low.toFloat()..high.toFloat()
    }

    fun range(thumbs: ClosedFloatingPointRange<Float>): TrailRange {
        // Both thumbs on one step would leave next to no trail, so the range keeps at least one step.
        val low = thumbs.start.roundToInt().coerceIn(0, steps - 1)
        val high = thumbs.endInclusive.roundToInt().coerceIn(low + 1, steps)
        return TrailRange(
            min = (low * unit).takeIf { low > 0 },
            max = (high * unit).takeIf { high < steps },
        )
    }
}
