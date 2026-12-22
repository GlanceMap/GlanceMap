package com.glancemap.glancemapwearos.core.service.location.service

/*
 * Recording no-fix back-off: when a screen-off recording on watch GPS has had no accepted fix
 * for a while (indoors, in a bag, a tunnel), stop searching at the full recording rate and let
 * the chip check slowly instead. On the OnePlus OPWWE251 a REC at 1 s indoors drew about 35 mA
 * for 92 minutes without a single fix (2026-12-02), about the same as recording outdoors.
 */

/** How long a recording may go without any accepted fix before GPS checks slowly. */
internal const val RECORDING_NO_FIX_BACKOFF_AFTER_MS = 5 * 60_000L

/**
 * Requested interval while backed off. Above the OnePlus OPWWE251 awake limit (10 s), so the
 * chip sleeps between checks; a sleeping chip there wakes about every second interval (about
 * once a minute here).
 */
internal const val RECORDING_NO_FIX_BACKOFF_GPS_INTERVAL_MS = 30_000L

internal data class RecordingNoFixBackoffInput(
    val enabled: Boolean,
    /** Recording or recording auto-pause; guidance keeps its own timing. */
    val recordingWithoutGuidance: Boolean,
    val screenInteractive: Boolean,
    /** Watch GPS is the active source; phone location costs the watch little to keep. */
    val watchGpsSource: Boolean,
    val nowElapsedMs: Long,
    /** Recording start or the last accepted fix, whichever is later; 0 when unknown. */
    val noFixSinceElapsedMs: Long,
)

/**
 * Back-off applies only with the screen off: looking at the watch searches at the normal rate,
 * and any accepted fix restarts the clock, which ends the back-off.
 */
internal fun isRecordingNoFixBackoffActive(input: RecordingNoFixBackoffInput): Boolean =
    input.enabled &&
        input.recordingWithoutGuidance &&
        !input.screenInteractive &&
        input.watchGpsSource &&
        input.noFixSinceElapsedMs > 0L &&
        input.nowElapsedMs - input.noFixSinceElapsedMs >= RECORDING_NO_FIX_BACKOFF_AFTER_MS

/** The recording interval to request, slowed to the back-off interval when it applies. */
internal fun recordingIntervalWithNoFixBackoffMs(
    intervalMs: Long,
    backoffActive: Boolean,
): Long = if (backoffActive) maxOf(intervalMs, RECORDING_NO_FIX_BACKOFF_GPS_INTERVAL_MS) else intervalMs
