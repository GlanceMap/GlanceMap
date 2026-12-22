package com.glancemap.glancemapwearos.core.service.diagnostics

/*
 * Pure rules for the screen-off GPS batching check: from the location callbacks received while the
 * screen was off, decide whether watch GPS fixes were measured every second but handed over
 * together, delivered one by one, or not measured at all. Nothing here changes how recording or
 * guidance request GPS.
 */

/** One location callback: when it arrived and when each fix in it was measured (elapsed realtime). */
internal data class GpsBatchingDelivery(
    val deliveredAtMs: Long,
    val fixAtMs: List<Long>,
)

internal enum class GpsScreenOffBatchingVerdict(
    val telemetryValue: String,
) {
    /** Fixes kept being measured but arrived several at a time. */
    BATCHED("batched"),

    /** Fixes kept being measured and arrived one by one. */
    NOT_BATCHED("not_batched"),

    /** Fixes stopped being measured for a long stretch while the screen was off. */
    GPS_PAUSED("gps_paused"),
    UNKNOWN("unknown"),
}

internal data class GpsScreenOffBatchingResult(
    val verdict: GpsScreenOffBatchingVerdict,
    val screenOffMs: Long,
    val callbackCount: Int,
    val fixCount: Int,
    val maxBatchSize: Int,
    /** Longest wait between callbacks, window edges included: long when the watch batches. */
    val maxDeliveryGapMs: Long,
    /** Longest gap between measured fixes, window edges included: long when GPS stopped. */
    val maxFixGapMs: Long,
)

internal fun classifyScreenOffBatching(
    screenOffAtMs: Long,
    endAtMs: Long,
    deliveries: List<GpsBatchingDelivery>,
): GpsScreenOffBatchingResult {
    val fixTimes = deliveries.flatMap { it.fixAtMs }.filter { it >= screenOffAtMs }.sorted()
    val deliveryTimes = deliveries.map { it.deliveredAtMs }.sorted()
    val maxBatch = deliveries.maxOfOrNull { it.fixAtMs.size } ?: 0
    val maxFixGapMs = maxGapMs(screenOffAtMs, fixTimes, endAtMs)
    val verdict =
        when {
            maxBatch >= MIN_BATCH_SIZE -> GpsScreenOffBatchingVerdict.BATCHED
            maxFixGapMs >= GPS_PAUSED_GAP_MS -> GpsScreenOffBatchingVerdict.GPS_PAUSED
            fixTimes.size >= MIN_SINGLE_FIXES -> GpsScreenOffBatchingVerdict.NOT_BATCHED
            else -> GpsScreenOffBatchingVerdict.UNKNOWN
        }
    return GpsScreenOffBatchingResult(
        verdict = verdict,
        screenOffMs = endAtMs - screenOffAtMs,
        callbackCount = deliveries.size,
        fixCount = fixTimes.size,
        maxBatchSize = maxBatch,
        maxDeliveryGapMs = maxGapMs(screenOffAtMs, deliveryTimes, endAtMs),
        maxFixGapMs = maxFixGapMs,
    )
}

/** Good enough to start: a few 1 s fixes within the warm-up limit. */
internal fun gpsBatchingWarmupGood(fixCount: Int): Boolean = fixCount >= MIN_WARMUP_FIXES

internal fun gpsScreenOffBatchingLine(result: GpsScreenOffBatchingResult): String =
    "event=screen_off_result verdict=${result.verdict.telemetryValue} screenOffMs=${result.screenOffMs} " +
        "callbacks=${result.callbackCount} fixes=${result.fixCount} maxBatchSize=${result.maxBatchSize} " +
        "maxDeliveryGapMs=${result.maxDeliveryGapMs} maxFixGapMs=${result.maxFixGapMs}"

private fun maxGapMs(
    startMs: Long,
    times: List<Long>,
    endMs: Long,
): Long = (listOf(startMs) + times.filter { it in startMs..endMs } + endMs).zipWithNext { a, b -> b - a }.max()

private const val MIN_BATCH_SIZE = 5
private const val MIN_SINGLE_FIXES = 10
private const val GPS_PAUSED_GAP_MS = 30_000L
private const val MIN_WARMUP_FIXES = 5
