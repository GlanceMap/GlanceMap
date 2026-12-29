package com.glancemap.glancemapcompanionapp.diagnostics

import android.view.FrameMetrics
import kotlin.math.roundToLong

private const val NANOS_PER_MS = 1_000_000.0

/** Where one frame's time went, in ms. */
internal data class PhoneFrameStages(
    /** The main thread was busy with something else when the frame was due. */
    val waitMs: Double,
    /** Touch input and animation callbacks; Compose recomposes here. */
    val uiMs: Double,
    /** Measuring, layout and recording what to draw. */
    val layoutMs: Double,
    /** The render thread: uploading, issuing and swapping. */
    val renderMs: Double,
) {
    /** The part on the main thread, from the time the frame was due; the render thread works after it. */
    val mainThreadMs: Double
        get() = waitMs + uiMs + layoutMs

    /** The stage that took longest. */
    val longest: String
        get() = named().maxBy { it.second }.first

    fun describe(): String = named().joinToString(" ") { (name, ms) -> "${name}_ms=${ms.roundToLong()}" }

    private fun named() = listOf("wait" to waitMs, "ui" to uiMs, "layout" to layoutMs, "render" to renderMs)
}

internal fun phoneFrameStages(metrics: FrameMetrics): PhoneFrameStages {
    fun ms(vararg ids: Int) = ids.sumOf { metrics.getMetric(it).coerceAtLeast(0L) } / NANOS_PER_MS
    return PhoneFrameStages(
        waitMs = ms(FrameMetrics.UNKNOWN_DELAY_DURATION),
        uiMs = ms(FrameMetrics.INPUT_HANDLING_DURATION, FrameMetrics.ANIMATION_DURATION),
        layoutMs = ms(FrameMetrics.LAYOUT_MEASURE_DURATION, FrameMetrics.DRAW_DURATION),
        renderMs =
            ms(
                FrameMetrics.SYNC_DURATION,
                FrameMetrics.COMMAND_ISSUE_DURATION,
                FrameMetrics.SWAP_BUFFERS_DURATION,
            ),
    )
}
