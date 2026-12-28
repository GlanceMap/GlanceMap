package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * Heights to pixels for an elevation line [lineWidth] wide. The highest point sits on [top] and the lowest half a
 * line above [bottom], so the line rests on the graph's bottom edge and never crosses it. Draw it with
 * [elevationLineStroke], and place everything that sits on the line with the same scale.
 */
internal class ElevationLineScale(
    private val lowest: Double,
    highest: Double,
    private val top: Float,
    bottom: Float,
    lineWidth: Float,
) {
    private val span = (highest - lowest).takeIf { it > 0.0 } ?: 1.0
    private val height = bottom - lineWidth / 2f - top

    fun y(elevation: Double): Float = top + height * (1.0 - (elevation - lowest) / span).toFloat()
}

/** Round corners reach half a line past the point; the default pointed ones stick out up to four times as far. */
internal fun elevationLineStroke(width: Float) = Stroke(width, join = StrokeJoin.Round)
