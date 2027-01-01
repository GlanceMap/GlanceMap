package com.glancemap.glancemapwearos.core.service.diagnostics

/*
 * Pure rules for the GPS chip test: from what the chip did at one requested interval, decide
 * whether it stayed awake or duty-cycled (slept between fixes), pick the next interval to try,
 * and read whether fixes were batched. Nothing here changes how recording or guidance request GPS.
 */

/**
 * Intervals tried, in order of length. The test starts at [GPS_CHIP_TEST_START_INTERVAL_MS]. 12 s
 * sits just above the 10 s point where Android's GNSS layer may switch the chip off between fixes.
 */
internal val GPS_CHIP_TEST_INTERVAL_LADDER_MS = listOf(5_000L, 10_000L, 12_000L, 15_000L, 20_000L, 30_000L)
internal const val GPS_CHIP_TEST_START_INTERVAL_MS = 10_000L

/**
 * Four requested cycles (at least 30 s), enough to tell awake from asleep. A sleeping probe then
 * keeps watching ([GpsChipProbeResult.wantsMoreFixes]) up to [GPS_CHIP_SLEEP_PROBE_MAX_MS]: a
 * sleeping OnePlus OPWWE251 woke only every ~30 s, and indoors took up to 11 s to fix after waking.
 */
internal fun gpsChipProbeDurationMs(intervalMs: Long): Long = maxOf(intervalMs * PROBE_CYCLES, MIN_PROBE_DURATION_MS)

/** An awake chip reports satellite status about every second; a sleeping one goes quiet. */
internal const val GPS_CHIP_SLEEP_PROBE_MAX_MS = 100_000L

internal fun gpsChipSleepSilenceThresholdMs(intervalMs: Long): Long = maxOf(intervalMs / 2, MIN_SLEEP_SILENCE_MS)

internal data class GpsChipProbeObservation(
    val intervalMs: Long,
    val windowStartMs: Long,
    val windowEndMs: Long,
    /** Elapsed-realtime times of satellite status reports. */
    val statusAtMs: List<Long>,
    /** Satellites used in fix, one per status report. */
    val statusUsed: List<Int>,
    /** Elapsed-realtime times of the fixes themselves (not their delivery). */
    val fixAtMs: List<Long>,
    /** Time to first fix reported each time the chip woke up (none while it stays awake). */
    val firstFixTtffMs: List<Long> = emptyList(),
)

/** Status reports up to this long before a fix count towards that fix's satellites. */
internal const val GPS_CHIP_FIX_STATUS_WINDOW_MS = 3_000L

internal enum class GpsChipProbeVerdict(
    val telemetryValue: String,
) {
    AWAKE("awake"),
    ASLEEP("asleep"),
    UNKNOWN("unknown"),
}

internal data class GpsChipProbeResult(
    val intervalMs: Long,
    val verdict: GpsChipProbeVerdict,
    val maxStatusSilenceMs: Long?,
    val medianFixSpacingMs: Long?,
    /** Median of the most satellites used in the status reports just before each fix. */
    val medianUsedAtFix: Int?,
    val statusCount: Int,
    val fixCount: Int,
    /** Median time to fix after each wake; long when the sky is blocked. */
    val medianTtffMs: Long? = null,
) {
    /** A sleeping probe watches on until it has seen enough fixes to measure their spacing. */
    val wantsMoreFixes: Boolean
        get() = verdict == GpsChipProbeVerdict.ASLEEP && fixCount < SLEEP_PROBE_FIXES

    /**
     * Slow or thin fixes after waking: indoors the OnePlus OPWWE251 took 8-11 s with 8 satellites,
     * against 3-5 s with 14-15 by an open window, which also lengthens the delivered spacing.
     */
    val weakSignal: Boolean
        get() =
            (medianTtffMs ?: 0L) > WEAK_SIGNAL_TTFF_MS ||
                (medianUsedAtFix != null && medianUsedAtFix < WEAK_SIGNAL_USED_AT_FIX)
}

internal fun classifyGpsChipProbe(observation: GpsChipProbeObservation): GpsChipProbeResult {
    val statusTimes = observation.statusAtMs.sorted()
    val fixTimes = observation.fixAtMs.sorted()
    val maxSilenceMs =
        if (statusTimes.isEmpty()) {
            null
        } else {
            (listOf(observation.windowStartMs) + statusTimes + observation.windowEndMs)
                .zipWithNext { a, b -> b - a }
                .maxOrNull()
        }
    val medianSpacingMs = fixTimes.zipWithNext { a, b -> b - a }.medianOrNull()
    val interval = observation.intervalMs
    val silent = maxSilenceMs != null && maxSilenceMs >= gpsChipSleepSilenceThresholdMs(interval)
    val lateFixes = medianSpacingMs != null && medianSpacingMs * LATE_FIX_DIVISOR >= interval * LATE_FIX_FACTOR
    val enoughEvidence = statusTimes.size >= MIN_EVIDENCE_EVENTS || fixTimes.size >= MIN_EVIDENCE_EVENTS
    val verdict =
        when {
            !enoughEvidence -> GpsChipProbeVerdict.UNKNOWN
            silent || lateFixes -> GpsChipProbeVerdict.ASLEEP
            else -> GpsChipProbeVerdict.AWAKE
        }
    return GpsChipProbeResult(
        intervalMs = interval,
        verdict = verdict,
        maxStatusSilenceMs = maxSilenceMs,
        medianFixSpacingMs = medianSpacingMs,
        medianUsedAtFix =
            fixTimes
                .mapNotNull { fixAt ->
                    observation.statusAtMs.indices
                        .filter { observation.statusAtMs[it] in (fixAt - GPS_CHIP_FIX_STATUS_WINDOW_MS)..fixAt }
                        .maxOfOrNull { observation.statusUsed[it] }
                }.medianOrNull(),
        statusCount = statusTimes.size,
        fixCount = fixTimes.size,
        medianTtffMs = observation.firstFixTtffMs.medianOrNull(),
    )
}

/**
 * Bisects the ladder between the longest interval seen awake and the shortest seen asleep.
 * Returns null when the two are adjacent, an end of the ladder is reached, or a probe was
 * inconclusive.
 */
internal fun nextGpsChipProbeIntervalMs(results: List<GpsChipProbeResult>): Long? =
    when {
        results.isEmpty() -> GPS_CHIP_TEST_START_INTERVAL_MS
        results.any { it.verdict == GpsChipProbeVerdict.UNKNOWN } -> null
        else -> {
            val awakeMax = results.filter { it.verdict == GpsChipProbeVerdict.AWAKE }.maxOfOrNull { it.intervalMs }
            val asleepMin = results.filter { it.verdict == GpsChipProbeVerdict.ASLEEP }.minOfOrNull { it.intervalMs }
            val tested = results.map { it.intervalMs }.toSet()
            val candidates =
                GPS_CHIP_TEST_INTERVAL_LADDER_MS.filter { interval ->
                    interval !in tested &&
                        (awakeMax == null || interval > awakeMax) &&
                        (asleepMin == null || interval < asleepMin)
                }
            candidates.getOrNull((candidates.size - 1) / 2)
        }
    }

internal data class GpsChipSleepRange(
    /** Longest tested interval at which the chip stayed awake; null if it slept at every one. */
    val awakeUpToMs: Long?,
    /** Shortest tested interval at which the chip slept; null if it never slept. */
    val sleepsFromMs: Long?,
    /**
     * Delivered fix spacing at [sleepsFromMs]; a sleeping chip may deliver less often than asked.
     * Null with [weakSignal], because a blocked sky stretches it.
     */
    val sleepFixSpacingMs: Long? = null,
    /** The first sleeping probe saw slow or thin fixes; its spacing is not representative. */
    val weakSignal: Boolean = false,
)

internal fun gpsChipSleepRange(results: List<GpsChipProbeResult>): GpsChipSleepRange? {
    if (results.isEmpty() || results.any { it.verdict == GpsChipProbeVerdict.UNKNOWN }) return null
    val firstAsleep = results.filter { it.verdict == GpsChipProbeVerdict.ASLEEP }.minByOrNull { it.intervalMs }
    val weakSignal = firstAsleep?.weakSignal == true
    return GpsChipSleepRange(
        awakeUpToMs = results.filter { it.verdict == GpsChipProbeVerdict.AWAKE }.maxOfOrNull { it.intervalMs },
        sleepsFromMs = firstAsleep?.intervalMs,
        sleepFixSpacingMs = firstAsleep?.medianFixSpacingMs?.takeUnless { weakSignal },
        weakSignal = weakSignal,
    )
}

/** Good sky before probing: enough fixes and enough satellites in use at 1 s. */
internal fun gpsChipWarmupGood(
    fixCount: Int,
    statusUsed: List<Int>,
): Boolean =
    fixCount >= MIN_WARMUP_FIXES &&
        (statusUsed.takeLast(WARMUP_USED_WINDOW).medianOrNull() ?: 0) >= MIN_WARMUP_USED_SATELLITES

internal enum class GpsChipBatchingVerdict(
    val telemetryValue: String,
) {
    BATCHED("batched"),
    NOT_BATCHED("not_batched"),
    UNKNOWN("unknown"),
    UNSUPPORTED_API("unsupported_api"),
}

internal data class GpsChipBatchingResult(
    val verdict: GpsChipBatchingVerdict,
    val callbackCount: Int,
    val fixCount: Int,
    val maxBatchSize: Int,
)

/** Fixes requested every second with a 30 s delivery delay: several fixes per callback means batching. */
internal fun classifyGpsChipBatching(batchSizes: List<Int>): GpsChipBatchingResult {
    val fixCount = batchSizes.sum()
    val maxBatch = batchSizes.maxOrNull() ?: 0
    val verdict =
        when {
            maxBatch >= MIN_BATCH_SIZE -> GpsChipBatchingVerdict.BATCHED
            fixCount >= MIN_BATCHING_FIXES -> GpsChipBatchingVerdict.NOT_BATCHED
            else -> GpsChipBatchingVerdict.UNKNOWN
        }
    return GpsChipBatchingResult(
        verdict = verdict,
        callbackCount = batchSizes.size,
        fixCount = fixCount,
        maxBatchSize = maxBatch,
    )
}

internal fun gpsChipProbeLine(result: GpsChipProbeResult): String =
    "event=probe_result intervalMs=${result.intervalMs} verdict=${result.verdict.telemetryValue} " +
        "maxStatusSilenceMs=${result.maxStatusSilenceMs ?: "na"} " +
        "silenceThresholdMs=${gpsChipSleepSilenceThresholdMs(result.intervalMs)} " +
        "medianFixSpacingMs=${result.medianFixSpacingMs ?: "na"} " +
        "medianUsedAtFix=${result.medianUsedAtFix ?: "na"} " +
        "medianTtffMs=${result.medianTtffMs ?: "na"} weakSignal=${result.weakSignal} " +
        "statusCount=${result.statusCount} fixCount=${result.fixCount}"

internal fun gpsChipBatchingLine(result: GpsChipBatchingResult): String =
    "event=batching_result verdict=${result.verdict.telemetryValue} callbacks=${result.callbackCount} " +
        "fixes=${result.fixCount} maxBatchSize=${result.maxBatchSize}"

private fun <T : Comparable<T>> List<T>.medianOrNull(): T? = if (isEmpty()) null else sorted()[size / 2]

private const val PROBE_CYCLES = 4L
private const val MIN_PROBE_DURATION_MS = 30_000L
private const val MIN_SLEEP_SILENCE_MS = 5_000L
private const val LATE_FIX_FACTOR = 3L
private const val LATE_FIX_DIVISOR = 2L
private const val MIN_EVIDENCE_EVENTS = 2
private const val SLEEP_PROBE_FIXES = 3
private const val WEAK_SIGNAL_TTFF_MS = 6_000L
private const val WEAK_SIGNAL_USED_AT_FIX = 12
private const val MIN_WARMUP_FIXES = 5
private const val WARMUP_USED_WINDOW = 5
private const val MIN_WARMUP_USED_SATELLITES = 6
private const val MIN_BATCH_SIZE = 5
private const val MIN_BATCHING_FIXES = 10
