package com.glancemap.glancemapcompanionapp.transfer.strategy

import java.util.Locale
import kotlin.math.max

/** Files this large log a diagnostics milestone every [HTTP_MILESTONE_LOG_STEP_BYTES] and get slow-progress checks. */
internal const val HTTP_MILESTONE_LOG_MIN_FILE_BYTES = 128L * 1024L * 1024L
internal const val HTTP_MILESTONE_LOG_STEP_BYTES = 32L * 1024L * 1024L

internal fun calculateCumulativeHttpProgressBytes(
    resumeOffsetBytes: Long,
    bytesTransferredThisAttempt: Long,
    fullFileSizeBytes: Long,
): Long {
    val resumeOffset = resumeOffsetBytes.coerceAtLeast(0L)
    val attemptBytes = bytesTransferredThisAttempt.coerceAtLeast(0L)
    val cumulativeBytes =
        if (attemptBytes > Long.MAX_VALUE - resumeOffset) {
            Long.MAX_VALUE
        } else {
            resumeOffset + attemptBytes
        }
    return cumulativeBytes.coerceIn(0L, fullFileSizeBytes.coerceAtLeast(0L))
}

internal fun calculateHttpProgressFraction(
    resumeOffsetBytes: Long,
    bytesTransferredThisAttempt: Long,
    fullFileSizeBytes: Long,
): Float {
    val totalBytes = fullFileSizeBytes.coerceAtLeast(0L)
    if (totalBytes == 0L) return 0f

    return (
        calculateCumulativeHttpProgressBytes(
            resumeOffsetBytes = resumeOffsetBytes,
            bytesTransferredThisAttempt = bytesTransferredThisAttempt,
            fullFileSizeBytes = totalBytes,
        ).toDouble() / totalBytes.toDouble()
    ).toFloat().coerceIn(0f, 1f)
}

internal fun buildReconnectWaitText(
    completedBytes: Long,
    totalSize: Long,
): String {
    val detail =
        if (totalSize > 0L) {
            "HTTP: ${formatBytes(completedBytes)} / ${formatBytes(totalSize)}"
        } else {
            "HTTP: ${formatBytes(completedBytes)}"
        }
    return "Waiting for watch reconnect…\n$detail"
}

internal fun buildMilestoneText(
    completedBytes: Long,
    totalSize: Long,
): String {
    val base =
        if (totalSize > 0L) {
            "${formatBytes(completedBytes)} / ${formatBytes(totalSize)}"
        } else {
            formatBytes(completedBytes)
        }
    val percent =
        if (totalSize > 0L) {
            val ratio = (completedBytes.toDouble() / totalSize.toDouble()).coerceIn(0.0, 1.0) * 100.0
            String.format(Locale.US, " (%.1f%%)", ratio)
        } else {
            ""
        }
    return base + percent
}

/** The first milestone strictly above [bytes]. */
internal fun nextMilestoneAfter(bytes: Long): Long {
    if (bytes <= 0L) return HTTP_MILESTONE_LOG_STEP_BYTES
    val steps = (bytes / HTTP_MILESTONE_LOG_STEP_BYTES) + 1L
    return steps * HTTP_MILESTONE_LOG_STEP_BYTES
}

internal fun formatBytes(bytes: Long): String {
    val b = max(bytes, 0L).toDouble()
    val kib = 1024.0
    val mib = kib * 1024.0
    val gib = mib * 1024.0
    return when {
        b >= gib -> String.format(Locale.US, "%.2f GiB", b / gib)
        b >= mib -> String.format(Locale.US, "%.2f MiB", b / mib)
        b >= kib -> String.format(Locale.US, "%.0f KiB", b / kib)
        else -> "$bytes B"
    }
}

internal fun formatProgressText(
    completedBytes: Long,
    totalSize: Long,
    speedMiBps: Double?,
    prefix: String = "",
): String {
    val base =
        if (totalSize > 0L) {
            "${formatBytes(completedBytes)} / ${formatBytes(totalSize)}"
        } else {
            formatBytes(completedBytes)
        }
    val speedSuffix =
        speedMiBps
            ?.let {
                " (${String.format(Locale.US, "%.2f", it)} MiB/s)"
            }.orEmpty()
    return "$prefix$base$speedSuffix"
}

internal fun formatActiveTransferText(
    completedBytes: Long,
    totalSize: Long,
    speedMiBps: Double?,
): String = formatProgressText(completedBytes, totalSize, speedMiBps, prefix = "HTTP: ")

/** The last progress text of a response, headed "Verifying…" when the download was resumed. */
internal fun formatFinalizationText(
    completedBytes: Long,
    totalSize: Long,
    resumeOffset: Long,
): String {
    val detail = formatProgressText(completedBytes, totalSize, speedMiBps = null, prefix = "HTTP: ")
    return if (resumeOffset > 0L) {
        "Verifying…\n$detail"
    } else {
        detail
    }
}
