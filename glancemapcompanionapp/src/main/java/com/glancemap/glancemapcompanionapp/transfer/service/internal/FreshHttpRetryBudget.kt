package com.glancemap.glancemapcompanionapp.transfer.service.internal

import android.util.Log
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneTransferDiagnostics
import com.glancemap.glancemapcompanionapp.diagnostics.captureFileRef
import com.glancemap.glancemapcompanionapp.transfer.strategy.HttpTransferServer
import com.glancemap.glancemapcompanionapp.transfer.strategy.TransferResult
import com.glancemap.glancemapcompanionapp.transfer.strategy.TransferStrategy

private const val TAG = "BatchTransferRunner"
private const val MAX_FRESH_HTTP_RETRIES_PER_FILE = 3
private const val MAX_UNREACHABLE_HTTP_ENDPOINT_RETRIES_PER_FILE = 1

/** Failures a fresh HTTP endpoint cannot fix: the file, checksum or token is wrong, or the user paused or cancelled. */
private val NON_RETRYABLE_HTTP_FAILURE_MARKERS =
    listOf(
        "file_exists",
        "missing_checksum",
        "missing_http_token",
        "checksum_mismatch",
        "unauthorized",
        HttpTransferServer.RESULT_HTTP_PAUSED_PREFIX.lowercase(),
        HttpTransferServer.RESULT_HTTP_NO_FIRST_REQUEST_PREFIX.lowercase(),
        "cancelled",
    )

/** Connection failures a fresh HTTP endpoint may get past. */
private val RETRYABLE_HTTP_FAILURE_MARKERS =
    listOf(
        HttpTransferServer.RESULT_HTTP_STALLED_PREFIX.lowercase(),
        HttpTransferServer.RESULT_HTTP_SLOW_PREFIX.lowercase(),
        HttpTransferServer.RESULT_HTTP_RECONNECT_TIMEOUT_PREFIX.lowercase(),
        "cannot reach phone http server",
        "failed to connect to phone http server",
        "connection interrupted",
        "network lost",
        "no wi-fi network after",
        "transfer paused for more than",
        "transfer timed out",
        "timeout",
        "target node not connected",
    )

/** Whether a failed HTTP attempt's message, ignoring case, describes a failure worth a fresh endpoint. */
internal fun isFreshHttpRetryableFailureMessage(message: String): Boolean {
    val msg = message.lowercase()
    return NON_RETRYABLE_HTTP_FAILURE_MARKERS.none { msg.contains(it) } &&
        RETRYABLE_HTTP_FAILURE_MARKERS.any { msg.contains(it) }
}

/**
 * How many times each file of a batch may retry HTTP with a fresh endpoint. A file gets up to three retries, more
 * while each retry still moves the transfer forward, and only one when the phone's server was never reachable.
 */
internal class FreshHttpRetryBudget {
    private val retryCounts = mutableMapOf<String, Int>()
    private val bestSentBytes = mutableMapOf<String, Long>()

    fun clear() {
        retryCounts.clear()
        bestSentBytes.clear()
    }

    fun shouldRetry(
        strategy: TransferStrategy,
        item: FileItem,
        result: TransferResult,
    ): Boolean {
        if (strategy !is HttpTransferServer || !shouldConsiderFreshHttpRetry(result)) return false

        val retryKey = retryKey(item)
        val currentRetryCount = retryCounts[retryKey] ?: 0
        val currentSentBytes = extractTransferredBytesFromRetryMessage(result.message)
        val previousBestSentBytes = bestSentBytes[retryKey]
        val progressedMeaningfully =
            hasMeaningfulFreshHttpRetryProgress(
                previousSentBytes = previousBestSentBytes,
                currentSentBytes = currentSentBytes,
                totalSize = item.size,
            )
        if (currentSentBytes != null && currentSentBytes > (previousBestSentBytes ?: Long.MIN_VALUE)) {
            bestSentBytes[retryKey] = currentSentBytes
        }

        val withinBudget =
            when {
                stopsAfterUnreachableEndpoint(item, result.message, currentSentBytes, currentRetryCount) -> false
                currentRetryCount < MAX_FRESH_HTTP_RETRIES_PER_FILE -> true
                progressedMeaningfully -> {
                    extendBudget(item, retryKey, previousBestSentBytes, currentSentBytes)
                    true
                }
                else -> false
            }
        return withinBudget && isFreshHttpRetryableFailureMessage(result.message)
    }

    /** A file whose phone server was never reachable gets only one fresh endpoint. */
    private fun stopsAfterUnreachableEndpoint(
        item: FileItem,
        message: String,
        currentSentBytes: Long?,
        currentRetryCount: Int,
    ): Boolean {
        val stop =
            isExplicitPhoneHttpUnreachableFailure(message) &&
                currentSentBytes == null &&
                currentRetryCount >= MAX_UNREACHABLE_HTTP_ENDPOINT_RETRIES_PER_FILE
        if (stop) {
            PhoneTransferDiagnostics.warn(
                "Batch",
                "Stop fresh HTTP retries after repeated unreachable endpoint " +
                    "file=${captureFileRef(item.displayName)} retries=$currentRetryCount",
            )
        }
        return stop
    }

    /** Leaves one more retry to a file whose last attempt moved the transfer forward. */
    private fun extendBudget(
        item: FileItem,
        retryKey: String,
        previousBestSentBytes: Long?,
        currentSentBytes: Long?,
    ) {
        retryCounts[retryKey] = (MAX_FRESH_HTTP_RETRIES_PER_FILE - 1).coerceAtLeast(0)
        Log.d(
            TAG,
            "Extending HTTP retry budget for ${item.displayName} after forward progress " +
                "(previousSent=$previousBestSentBytes, sent=$currentSentBytes)",
        )
        PhoneTransferDiagnostics.log(
            "Batch",
            "Extend HTTP retry budget file=${captureFileRef(item.displayName)} " +
                "previousSent=${previousBestSentBytes ?: -1} sent=${currentSentBytes ?: -1}",
        )
    }

    fun recordRetry(item: FileItem) {
        val key = retryKey(item)
        retryCounts[key] = (retryCounts[key] ?: 0) + 1
    }

    fun clear(item: FileItem) {
        val key = retryKey(item)
        retryCounts.remove(key)
        bestSentBytes.remove(key)
    }

    private fun retryKey(item: FileItem): String = item.uri.toString()
}
