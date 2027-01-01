package com.glancemap.glancemapcompanionapp.map.recording

import android.location.Location
import java.util.Locale

/** A fix rejected for arriving sooner after the last accepted point than the sample interval allows. */
internal data class PhoneRecordingEarlyFix(
    val sinceAcceptedMillis: Long,
    val accuracyMeters: Float?,
)

/** Fix counts for the recording service's periodic `fix_summary` diagnostics line. */
internal data class PhoneRecordingCounters(
    val accepted: Int = 0,
    val cadence: Int = 0,
    val invalid: Int = 0,
    val older: Int = 0,
    val movement: Int = 0,
    val quality: Int = 0,
    val obsolete: Int = 0,
    val earlyFixes: List<PhoneRecordingEarlyFix> = emptyList(),
    val gapsAfterEarlyMillis: List<Long> = emptyList(),
    val pendingEarlyFromElapsedMillis: Long? = null,
) {
    val total get() = accepted + cadence + invalid + older + movement + quality + obsolete

    /** Counts a fix rejected for [category] in its bucket; unknown categories are not counted. */
    fun rejected(category: String): PhoneRecordingCounters =
        when {
            category == "cadence" -> copy(cadence = cadence + 1)
            category == "invalid_timestamp" || category == "invalid_coordinates" ->
                copy(invalid = invalid + 1)
            category == "older_fix" || category == "stale_append" -> copy(older = older + 1)
            category.startsWith("movement_") -> copy(movement = movement + 1)
            category.startsWith("quality_") -> copy(quality = quality + 1)
            else -> this
        }

    /**
     * Counts a cadence rejection and remembers how early it came and how accurate it was, so the
     * gap to the next accepted point can show whether dropping it cost a sample.
     */
    fun early(
        previousAcceptedElapsedMillis: Long,
        elapsedMillis: Long,
        accuracyMeters: Float?,
    ): PhoneRecordingCounters =
        copy(
            cadence = cadence + 1,
            earlyFixes =
                (earlyFixes + PhoneRecordingEarlyFix(elapsedMillis - previousAcceptedElapsedMillis, accuracyMeters))
                    .takeLast(MAX_LOGGED_EARLY_FIXES),
            pendingEarlyFromElapsedMillis = pendingEarlyFromElapsedMillis ?: previousAcceptedElapsedMillis,
        )

    /** Counts an accepted point; after early fixes, records the gap since the point before them. */
    fun accepted(elapsedMillis: Long): PhoneRecordingCounters =
        copy(
            accepted = accepted + 1,
            gapsAfterEarlyMillis =
                pendingEarlyFromElapsedMillis
                    ?.let { (gapsAfterEarlyMillis + (elapsedMillis - it)).takeLast(MAX_LOGGED_EARLY_FIXES) }
                    ?: gapsAfterEarlyMillis,
            pendingEarlyFromElapsedMillis = null,
        )

    /** Empty counts for the next summary window, still waiting for the point after an early fix. */
    fun nextWindow() = PhoneRecordingCounters(pendingEarlyFromElapsedMillis = pendingEarlyFromElapsedMillis)

    fun fixSummary(): String =
        "fix_summary accepted=$accepted rejected_cadence=$cadence " +
            "rejected_invalid=$invalid rejected_older=$older " +
            "rejected_movement=$movement rejected_quality=$quality " +
            "obsolete_callbacks=$obsolete" +
            earlyFixSummary()

    private fun earlyFixSummary(): String {
        if (earlyFixes.isEmpty() && gapsAfterEarlyMillis.isEmpty()) return ""
        val early =
            earlyFixes.joinToString(",") { fix ->
                val accuracy = fix.accuracyMeters?.let { String.format(Locale.US, "%.1fm", it) } ?: "na"
                "${fix.sinceAcceptedMillis}ms/$accuracy"
            }
        val after = gapsAfterEarlyMillis.joinToString(",")
        return " early_fixes=${early.ifEmpty { "none" }} accepted_gap_after_early_ms=${after.ifEmpty { "none" }}"
    }
}

internal fun Location.reportedAccuracyMeters(): Float? = accuracy.takeIf { hasAccuracy() }

private const val MAX_LOGGED_EARLY_FIXES = 8
