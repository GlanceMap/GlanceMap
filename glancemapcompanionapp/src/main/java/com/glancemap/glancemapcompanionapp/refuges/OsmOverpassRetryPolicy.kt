package com.glancemap.glancemapcompanionapp.refuges

import java.io.IOException
import java.net.SocketTimeoutException

internal const val OSM_OVERPASS_MAX_REQUEST_ATTEMPTS = 3
private const val RETRY_BACKOFF_BASE_MS = 1_500L
private const val MAX_STATUS_RETRY_WAIT_SECONDS = 15
private const val MAX_STATUS_WAIT_BEFORE_SPLIT_SECONDS = 12

internal class OverpassHttpException(
    message: String,
    val statusCode: Int,
) : IOException(message)

internal class OverpassHeaderWaitTimeoutException(
    message: String,
    cause: Throwable,
) : SocketTimeoutException(message) {
    init {
        initCause(cause)
    }
}

internal fun shouldRetryRequest(error: Throwable): Boolean =
    when (error) {
        is OverpassHttpException -> isRetriableOsmOverpassStatus(error.statusCode)
        is SocketTimeoutException -> true
        is IOException -> true
        else -> false
    }

internal fun shouldInspectOverpassStatus(error: Throwable): Boolean =
    when (error) {
        is OverpassHeaderWaitTimeoutException -> true
        is OverpassHttpException -> error.statusCode == 429 || error.statusCode == 504
        else -> false
    }

/** Whether a failed tile should be split into smaller requests instead of retried as is. */
internal fun shouldPreferAdaptiveSplit(
    tile: BBox,
    error: Throwable,
    attempt: Int,
    busyStatus: OverpassStatusSummary?,
): Boolean {
    if (splitBboxForOverpassOverflow(tile).size <= 1) {
        return false
    }
    val nextSlotSeconds = busyStatus?.nextSlotSeconds
    return when (error) {
        is OverpassHeaderWaitTimeoutException -> true
        is OverpassHttpException ->
            when {
                error.statusCode == 504 -> true
                error.statusCode == 429 &&
                    nextSlotSeconds != null &&
                    nextSlotSeconds > MAX_STATUS_WAIT_BEFORE_SPLIT_SECONDS -> true
                error.statusCode in 500..599 && attempt >= 2 -> true
                else -> false
            }
        is SocketTimeoutException -> attempt >= 2
        else -> false
    }
}

/** Linear backoff, or the server's announced free-slot wait (capped) when that is longer. */
internal fun resolveRetryDelayMs(
    attempt: Int,
    busyStatus: OverpassStatusSummary?,
): Long {
    val backoffMs = RETRY_BACKOFF_BASE_MS * attempt.toLong()
    val suggestedWaitMs =
        busyStatus
            ?.nextSlotSeconds
            ?.coerceIn(1, MAX_STATUS_RETRY_WAIT_SECONDS)
            ?.times(1000L)
            ?.plus(500L)
            ?: 0L
    return maxOf(backoffMs, suggestedWaitMs)
}

internal fun buildTileRetryStatus(
    tileLabel: String,
    attempt: Int,
): String = "Retrying $tileLabel ($attempt/$OSM_OVERPASS_MAX_REQUEST_ATTEMPTS)…"

internal fun buildTileBusyRetryStatus(
    tileLabel: String,
    attempt: Int,
    busyStatus: OverpassStatusSummary?,
): String {
    val detail =
        when {
            busyStatus?.nextSlotSeconds != null ->
                "waiting about ${busyStatus.nextSlotSeconds}s for a free slot"
            busyStatus?.slotsAvailable != null && busyStatus.slotsAvailable > 0 ->
                "retrying while a slot is available"
            !busyStatus?.message.isNullOrBlank() ->
                "server busy (${busyStatus.message})"
            else -> "server busy"
        }
    return "OpenStreetMap $detail for $tileLabel ($attempt/$OSM_OVERPASS_MAX_REQUEST_ATTEMPTS)…"
}

internal fun buildAdaptiveSplitFailureMessage(areaSuffix: String): String =
    "OSM Overpass area is still too large or timing out after smaller requests. " +
        "Please try again later, use a smaller area, or select fewer POI categories.$areaSuffix"

internal fun summarizeThrowable(error: Throwable): String =
    error.localizedMessage
        ?.trim()
        .orEmpty()
        .ifBlank { error::class.java.simpleName }
