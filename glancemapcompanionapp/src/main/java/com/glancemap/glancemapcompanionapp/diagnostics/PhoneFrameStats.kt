package com.glancemap.glancemapcompanionapp.diagnostics

import kotlin.math.ceil
import kotlin.math.roundToLong

/** A frame at least this long is frozen, as Android vitals counts it. */
internal const val PHONE_FROZEN_FRAME_MS = 700.0

/** A frame longer than this many frame budgets missed at least one screen refresh. */
private const val SLOW_FRAME_BUDGETS = 1.5

private const val P90 = 0.9

/**
 * Frame durations drawn in one summary window for one screen and map state. Durations are kept so the
 * window can report its 90th percentile; a 10 s window at 120 Hz holds at most about 1,200 of them.
 */
internal class PhoneFrameStats(
    private val budgetMs: Double,
) {
    private val durationsMs = ArrayList<Double>()
    private val slowByStage = LinkedHashMap<String, Int>()

    /** Frames, and slow frames among them, by what the app composed in them. */
    private val byBuild = LinkedHashMap<String, IntArray>()

    val frames: Int get() = durationsMs.size

    fun add(
        durationMs: Double,
        stages: PhoneFrameStages? = null,
        build: String? = null,
    ) {
        if (!durationMs.isFinite() || durationMs < 0.0) return
        durationsMs += durationMs
        val slow = isSlow(durationMs)
        if (stages != null && slow) slowByStage.merge(stages.longest, 1, Int::plus)
        if (build != null) {
            val counts = byBuild.getOrPut(build) { IntArray(2) }
            counts[0] += 1
            if (slow) counts[1] += 1
        }
    }

    private fun isSlow(durationMs: Double) = durationMs > budgetMs * SLOW_FRAME_BUDGETS

    /**
     * `frames=… slow=… frozen=… worst_ms=… p90_ms=… budget_ms=…`, then `slow_by=ui:4,wait:1` with the stage that
     * took longest in each slow frame, and `built=turn:40/38,none:70/4` with the frames and slow frames by what the
     * app composed in them ([PhoneFrameBuilds]); null when no frame was drawn.
     */
    fun describe(): String? {
        if (durationsMs.isEmpty()) return null
        val sorted = durationsMs.sorted()
        val slow = sorted.count(::isSlow)
        val frozen = sorted.count { it >= PHONE_FROZEN_FRAME_MS }
        val p90 = sorted[(ceil(sorted.size * P90).toInt() - 1).coerceIn(sorted.indices)]
        return "frames=${sorted.size} slow=$slow frozen=$frozen worst_ms=${sorted.last().roundToLong()} " +
            "p90_ms=${p90.roundToLong()} budget_ms=${budgetMs.roundToLong()}" +
            describeSlowStages() + describeBuilds()
    }

    private fun describeSlowStages(): String =
        if (slowByStage.isEmpty()) {
            ""
        } else {
            slowByStage.entries.joinToString(",", prefix = " slow_by=") { (stage, count) -> "$stage:$count" }
        }

    /** Left out when nothing was composed, as on a still map. */
    private fun describeBuilds(): String =
        if (byBuild.keys.all { it == "none" }) {
            ""
        } else {
            byBuild.entries.joinToString(",", prefix = " built=") { (build, n) -> "$build:${n[0]}/${n[1]}" }
        }
}

/**
 * The name a frame summary and a screen-open line use for the open panel: `map` with none, otherwise the
 * tool and its size (`library_split`, `hike_expanded`), with the settings page when settings are shown.
 */
internal fun phonePerformanceScreenName(
    tool: String?,
    mode: String,
    settingsPage: String?,
): String {
    if (tool == null || mode == "CLOSED") return "map"
    val base = "${tool.lowercase()}_${mode.lowercase()}"
    return if (settingsPage == null) base else "$base:settings_${settingsPage.lowercase()}"
}
