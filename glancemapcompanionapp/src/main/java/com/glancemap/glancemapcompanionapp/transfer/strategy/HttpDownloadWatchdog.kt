package com.glancemap.glancemapcompanionapp.transfer.strategy

import android.os.SystemClock
import android.util.Log
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneTransferDiagnostics
import com.glancemap.glancemapcompanionapp.diagnostics.captureFileRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

private const val TAG = "HttpTransferServer"

private const val HTTP_STALL_TIMEOUT_MS = 30_000L
private const val HTTP_STALL_TIMEOUT_LARGE_FILE_MS = 45_000L
private const val HTTP_STALL_TIMEOUT_RESUMED_LARGE_FILE_MS = 60_000L
private const val HTTP_STALL_TIMEOUT_LATE_RESUMED_MS = 90_000L
private const val HTTP_STALL_TIMEOUT_TAIL_RESUMED_MS = 120_000L
private const val HTTP_STALL_TIMEOUT_LARGE_FILE_BYTES = 256L * 1024L * 1024L
private const val HTTP_STALL_TIMEOUT_LATE_RESUMED_BYTES = 384L * 1024L * 1024L
private const val HTTP_STALL_TIMEOUT_TAIL_BYTES = 64L * 1024L * 1024L
private const val HTTP_STALL_CHECK_MS = 1_000L
private const val HTTP_SLOW_PROGRESS_WINDOW_MS = 90_000L
private const val HTTP_SLOW_PROGRESS_MIN_BYTES = 12L * 1024L * 1024L
private const val HTTP_SLOW_PROGRESS_START_AFTER_BYTES = 128L * 1024L * 1024L
private const val HTTP_SLOW_PROGRESS_TAIL_BYTES = 8L * 1024L * 1024L

/**
 * How long a download may send nothing before the phone gives up on the request: longer for large map files, and
 * longer again when a resumed download is close to the end.
 */
internal fun computeHttpStallTimeoutMs(
    totalSize: Long,
    resumeOffset: Long,
    isMapFile: Boolean,
): Long {
    val normalizedTotalSize = totalSize.coerceAtLeast(0L)
    val normalizedResumeOffset = resumeOffset.coerceAtLeast(0L)
    val remainingBytes =
        if (normalizedTotalSize > 0L) {
            (normalizedTotalSize - normalizedResumeOffset).coerceAtLeast(0L)
        } else {
            Long.MAX_VALUE
        }

    var timeoutMs = HTTP_STALL_TIMEOUT_MS
    val isLargeTransfer = normalizedTotalSize >= HTTP_STALL_TIMEOUT_LARGE_FILE_BYTES
    if (isMapFile && isLargeTransfer) {
        timeoutMs = max(timeoutMs, HTTP_STALL_TIMEOUT_LARGE_FILE_MS)
    }
    if (normalizedResumeOffset > 0L && isLargeTransfer) {
        timeoutMs = max(timeoutMs, HTTP_STALL_TIMEOUT_RESUMED_LARGE_FILE_MS)
    }
    if (normalizedResumeOffset > 0L && remainingBytes in 1..HTTP_STALL_TIMEOUT_LATE_RESUMED_BYTES) {
        timeoutMs = max(timeoutMs, HTTP_STALL_TIMEOUT_LATE_RESUMED_MS)
    }
    if (normalizedResumeOffset > 0L && remainingBytes in 1..HTTP_STALL_TIMEOUT_TAIL_BYTES) {
        timeoutMs = max(timeoutMs, HTTP_STALL_TIMEOUT_TAIL_RESUMED_MS)
    }
    return timeoutMs
}

/**
 * The two watchdogs of one HTTP download response, checked every second. The stall watchdog ends the request when
 * nothing was sent for [stallTimeoutMs]; the slow-progress watchdog ends it when a large file sends less than 12 MiB in
 * 90 s, outside its first 128 MiB and last 8 MiB. Either one completes the download's interruption with a retryable
 * result, closes the response through [abort] and stops both. Time spent waiting for a user pause counts for neither.
 */
internal class HttpDownloadWatchdog(
    private val active: HttpTransferServer.ActiveDownload,
    private val startOffset: Long,
    private val stallTimeoutMs: Long,
    private val abort: (cancelMessage: String) -> Unit,
) {
    private val fileSize = active.metadata.totalSize
    private val displayFileName = active.metadata.displayFileName
    private val sentBytes = AtomicLong(startOffset)
    private val lastProgressAt = AtomicLong(SystemClock.elapsedRealtime())
    private val slowProgressStartBytes = AtomicLong(startOffset)
    private val slowProgressStartMs = AtomicLong(SystemClock.elapsedRealtime())
    private val stallReported = AtomicBoolean(false)
    private var stallJob: Job? = null
    private var slowProgressJob: Job? = null

    fun start(scope: CoroutineScope) {
        stallJob = scope.launch(Dispatchers.Default) { pollUntilStopped(::checkStall) }
        slowProgressJob = scope.launch(Dispatchers.Default) { pollUntilStopped(::checkSlowProgress) }
    }

    fun cancel() {
        stallJob?.cancel()
        slowProgressJob?.cancel()
    }

    /** Records [sent] bytes of the file as written, which also re-arms the stall watchdog. */
    fun onBytesSent(sent: Long) {
        sentBytes.set(sent)
        lastProgressAt.set(SystemClock.elapsedRealtime())
        stallReported.set(false)
    }

    private suspend fun pollUntilStopped(check: () -> Boolean) {
        var stopped = false
        while (!stopped && currentCoroutineContext().isActive) {
            delay(HTTP_STALL_CHECK_MS)
            stopped = check()
        }
    }

    /** Returns true once it has ended the request. */
    private fun checkStall(): Boolean {
        val now = SystemClock.elapsedRealtime()
        val currentSent = sentBytes.get()
        if (active.isAwaitingPause()) {
            restartSlowProgressWindow(currentSent, now)
            return false
        }

        val idleMs = now - lastProgressAt.get()
        val stalled = idleMs >= stallTimeoutMs && stallReported.compareAndSet(false, true)
        if (stalled) {
            Log.w(
                TAG,
                "HTTP stall detected file=$displayFileName idle=${idleMs}ms " +
                    "timeout=${stallTimeoutMs}ms sent=$currentSent",
            )
            PhoneTransferDiagnostics.warn(
                "Http",
                "Stall detected ${active.metadata.diagnosticContext()} file=${captureFileRef(displayFileName)} " +
                    "idle=${idleMs}ms timeoutMs=$stallTimeoutMs sent=$currentSent",
            )
            interrupt(
                currentSent = currentSent,
                resultMessage =
                    "${HttpTransferServer.RESULT_HTTP_STALLED_PREFIX} file=$displayFileName " +
                        "idleMs=$idleMs timeoutMs=$stallTimeoutMs sent=$currentSent",
                cancelNotice = "Cancelling blocked HTTP request file=$displayFileName after stall",
                cancelMessage = "HTTP stalled for ${idleMs}ms while sending $displayFileName",
            )
        }
        return stalled
    }

    /** Returns true once a watchdog has ended the request. */
    private fun checkSlowProgress(): Boolean {
        if (stallReported.get()) return true

        val now = SystemClock.elapsedRealtime()
        val currentSent = sentBytes.get()
        return when {
            active.isAwaitingPause() -> {
                restartSlowProgressWindow(currentSent, now)
                false
            }
            fileSize < HTTP_MILESTONE_LOG_MIN_FILE_BYTES -> false
            currentSent < HTTP_SLOW_PROGRESS_START_AFTER_BYTES ||
                (fileSize > 0L && (fileSize - currentSent) <= HTTP_SLOW_PROGRESS_TAIL_BYTES) -> {
                restartSlowProgressWindow(currentSent, now)
                false
            }
            else -> checkSlowProgressWindow(currentSent, now)
        }
    }

    private fun checkSlowProgressWindow(
        currentSent: Long,
        now: Long,
    ): Boolean {
        val windowStartBytes = slowProgressStartBytes.get()
        val progressBytes = (currentSent - windowStartBytes).coerceAtLeast(0L)
        val windowMs = now - slowProgressStartMs.get()

        return when {
            progressBytes >= HTTP_SLOW_PROGRESS_MIN_BYTES -> {
                restartSlowProgressWindow(currentSent, now)
                false
            }
            windowMs < HTTP_SLOW_PROGRESS_WINDOW_MS -> false
            !stallReported.compareAndSet(false, true) -> true
            else -> {
                Log.w(
                    TAG,
                    "HTTP slow-progress detected file=$displayFileName window=${windowMs}ms " +
                        "bytes=$progressBytes sent=$currentSent",
                )
                PhoneTransferDiagnostics.warn(
                    "Http",
                    "Slow progress detected file=${captureFileRef(displayFileName)} window=${windowMs}ms " +
                        "bytes=$progressBytes sent=$currentSent",
                )
                interrupt(
                    currentSent = currentSent,
                    resultMessage =
                        "${HttpTransferServer.RESULT_HTTP_SLOW_PREFIX} file=$displayFileName " +
                            "windowMs=$windowMs progressBytes=$progressBytes sent=$currentSent",
                    cancelNotice = "Cancelling slow HTTP request file=$displayFileName after low throughput",
                    cancelMessage = "HTTP slow progress for ${windowMs}ms while sending $displayFileName",
                )
                true
            }
        }
    }

    private fun restartSlowProgressWindow(
        currentSent: Long,
        now: Long,
    ) {
        slowProgressStartBytes.set(currentSent)
        slowProgressStartMs.set(now)
    }

    /** Shows the reconnect wait, completes the interruption with [resultMessage] and ends the request. */
    private fun interrupt(
        currentSent: Long,
        resultMessage: String,
        cancelNotice: String,
        cancelMessage: String,
    ) {
        val attemptBytes = (currentSent - startOffset).coerceAtLeast(0L)
        val currentCompletedBytes =
            calculateCumulativeHttpProgressBytes(
                resumeOffsetBytes = startOffset,
                bytesTransferredThisAttempt = attemptBytes,
                fullFileSizeBytes = fileSize,
            )
        val progress =
            calculateHttpProgressFraction(
                resumeOffsetBytes = startOffset,
                bytesTransferredThisAttempt = attemptBytes,
                fullFileSizeBytes = fileSize,
            )
        active.onProgress(progress, buildReconnectWaitText(currentCompletedBytes, fileSize))
        if (!active.interruptionDeferred.isCompleted) {
            active.interruptionDeferred.complete(
                TransferResult(success = false, message = resultMessage),
            )
        }
        PhoneTransferDiagnostics.warn("Http", cancelNotice)
        abort(cancelMessage)
    }
}
