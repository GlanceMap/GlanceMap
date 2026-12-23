package com.glancemap.glancemapcompanionapp.diagnostics

import java.util.Locale
import kotlin.math.roundToInt

/** Satellite status arrives about once a second while the chip works; a longer silence means it slept. */
internal const val PHONE_GNSS_SLEEP_AFTER_MS = 5_000L

/**
 * Counts how often the phone's GNSS chip wakes and how long it works, from its status reports. The engine's
 * own start and stop events are counted too, but some chips sleep between sparse fixes without a stop event, so
 * wakes and active time come from the gaps between reports.
 */
internal class PhoneGnssActivityCounter(
    private val startedAtMs: Long,
) {
    private val total = Tally()
    private var window = Tally()
    private var windowStartedAtMs = startedAtMs
    private var lastStatusAtMs: Long? = null

    @Synchronized
    fun onEngineStarted() = both { engineStarts += 1 }

    @Synchronized
    fun onEngineStopped() = both { engineStops += 1 }

    @Synchronized
    fun onStatus(
        nowMs: Long,
        satellitesUsed: Int,
    ) {
        val previousMs = lastStatusAtMs
        val gapMs = nowMs - (previousMs ?: startedAtMs)
        val woke = previousMs == null || gapMs >= PHONE_GNSS_SLEEP_AFTER_MS
        // Active time before this window was already counted there.
        val windowGapMs = nowMs - maxOf(previousMs ?: startedAtMs, windowStartedAtMs)
        total.addStatus(woke, gapMs, gapMs, satellitesUsed)
        window.addStatus(woke, gapMs, windowGapMs, satellitesUsed)
        lastStatusAtMs = nowMs
    }

    /** The log line for the time since the previous call; starts the next window. */
    @Synchronized
    fun takeWindowLine(nowMs: Long): String {
        // An awake chip's last second is counted when its next report comes, in the next window.
        val line = "event=gnss_activity ${window.describe(nowMs - windowStartedAtMs, silenceMs(nowMs))}"
        window = Tally()
        windowStartedAtMs = nowMs
        return line
    }

    @Synchronized
    fun report(nowMs: Long): String {
        val durationMs = nowMs - startedAtMs
        val hours = durationMs / MS_PER_HOUR
        val wakesPerHour = if (hours > 0.0) String.format(Locale.ROOT, "%.1f", total.wakes / hours) else "na"
        return buildString {
            appendLine("Phone GPS chip")
            appendLine("DurationMin: ${(durationMs / MS_PER_MINUTE).roundToInt()}")
            appendLine("Wakes: ${total.wakes} ($wakesPerHour per hour)")
            appendLine("EngineStarts: ${total.engineStarts}")
            appendLine("ActiveMin: ${String.format(Locale.ROOT, "%.1f", total.activeMs / MS_PER_MINUTE)}")
            appendLine("ActivePct: ${percent(total.activeMs, durationMs)}")
            append("LongestSleepSec: ${maxOf(total.longestSleepMs, silenceMs(nowMs)) / MS_PER_SECOND}")
        }
    }

    /** How long the chip has been quiet at [nowMs]; 0 while it counts as awake. */
    private fun silenceMs(nowMs: Long): Long {
        val quietMs = nowMs - (lastStatusAtMs ?: startedAtMs)
        return if (quietMs >= PHONE_GNSS_SLEEP_AFTER_MS) quietMs else 0L
    }

    private inline fun both(change: Tally.() -> Unit) {
        total.change()
        window.change()
    }

    private class Tally {
        var statuses = 0
        var wakes = 0
        var engineStarts = 0
        var engineStops = 0
        var activeMs = 0L
        var longestSleepMs = 0L
        private var satellitesUsedSum = 0L

        fun addStatus(
            woke: Boolean,
            gapMs: Long,
            activeGapMs: Long,
            satellitesUsed: Int,
        ) {
            statuses += 1
            satellitesUsedSum += satellitesUsed
            if (woke) wakes += 1
            if (gapMs >= PHONE_GNSS_SLEEP_AFTER_MS) {
                longestSleepMs = maxOf(longestSleepMs, gapMs)
            } else if (!woke) {
                activeMs += activeGapMs
            }
        }

        fun describe(
            durationMs: Long,
            silenceMs: Long,
        ): String {
            val satellites =
                if (statuses > 0) String.format(Locale.ROOT, "%.1f", satellitesUsedSum.toDouble() / statuses) else "na"
            return "window_s=${durationMs / MS_PER_SECOND} wakes=$wakes engine_starts=$engineStarts " +
                "engine_stops=$engineStops active_s=${activeMs / MS_PER_SECOND} " +
                "active_pct=${percent(activeMs, durationMs)} " +
                "longest_sleep_s=${maxOf(longestSleepMs, silenceMs) / MS_PER_SECOND} " +
                "statuses=$statuses used_avg=$satellites"
        }
    }

    private companion object {
        const val MS_PER_SECOND = 1_000L
        const val MS_PER_MINUTE = 60_000.0
        const val MS_PER_HOUR = 3_600_000.0
        const val FULL_PERCENT = 100.0

        fun percent(
            partMs: Long,
            wholeMs: Long,
        ): String = if (wholeMs > 0L) (partMs * FULL_PERCENT / wholeMs).roundToInt().toString() else "na"
    }
}
