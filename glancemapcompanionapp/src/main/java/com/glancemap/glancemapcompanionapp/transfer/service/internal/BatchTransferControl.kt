package com.glancemap.glancemapcompanionapp.transfer.service.internal

import android.util.Log
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneTransferDiagnostics
import com.glancemap.glancemapcompanionapp.diagnostics.captureFileRef
import com.glancemap.glancemapcompanionapp.transfer.FileTransferHistoryItem
import com.glancemap.glancemapcompanionapp.transfer.FileTransferUiState
import com.glancemap.glancemapcompanionapp.transfer.files.TransferNotifications
import com.glancemap.glancemapcompanionapp.transfer.strategy.HttpTransferServer
import com.glancemap.glancemapcompanionapp.transfer.strategy.TransferStrategy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pause, resume and cancel state of the batch `BatchTransferRunner` runs, shared between the transfer coroutine and
 * the service's user actions: the flags the transfer polls, the attempt in flight, and the UI state and history each
 * user action or terminal outcome publishes.
 */
internal class BatchTransferControl(
    private val uiState: MutableStateFlow<FileTransferUiState>,
    private val notificationHelper: TransferNotifications,
    private val requestPauseOnWatch: (nodeId: String, transferId: String) -> Unit,
    private val addHistoryItems: (List<FileTransferHistoryItem>) -> Unit,
    private val nextHistoryId: () -> Long,
) {
    private val paused = AtomicBoolean(false)
    private val cancelRequested = AtomicBoolean(false)
    private val httpPauseRequested = AtomicBoolean(false)

    @Volatile private var activeStrategy: TransferStrategy? = null

    /** The batch's shared HTTP server, closed by [abortActiveTransfer]. */
    @Volatile var sharedHttpStrategyRef: HttpTransferServer? = null

    @Volatile private var currentTransferIdInternal: String? = null

    @Volatile private var currentTargetNodeIdInternal: String? = null

    @Volatile private var currentFileNameInternal: String? = null

    /** Clears the pause and cancel flags at the start and end of a batch. */
    fun resetFlags() {
        paused.set(false)
        cancelRequested.set(false)
        httpPauseRequested.set(false)
    }

    /** Records the attempt in flight, or clears it when [strategy] is null. */
    fun setActiveAttempt(
        strategy: TransferStrategy?,
        transferId: String?,
        targetNodeId: String?,
        fileName: String?,
    ) {
        activeStrategy = strategy
        currentTransferIdInternal = transferId
        currentTargetNodeIdInternal = targetNodeId
        currentFileNameInternal = fileName
    }

    fun throwIfCancellationRequested() {
        if (cancelRequested.get()) {
            throw CancellationException("Cancelled by user")
        }
    }

    suspend fun awaitIfPaused() {
        throwIfCancellationRequested()
        while (paused.get()) {
            throwIfCancellationRequested()
            delay(200L)
        }
        throwIfCancellationRequested()
    }

    fun requestCancel(): Boolean {
        val state = uiState.value
        if (!state.isTransferring && !state.isPaused) return false
        cancelRequested.set(true)
        paused.set(false)
        PhoneTransferDiagnostics.warn("Batch", "Cancel requested by user")
        uiState.update {
            it.copy(
                isPaused = false,
                canResume = false,
                pauseReason = "",
                statusMessage = "Cancelling…",
                progressText = "Stopping current transfer…",
            )
        }
        notificationHelper.updateProgress(
            (uiState.value.progress * 100f).toInt(),
            "Stopping current transfer…",
            false,
        )
        return true
    }

    fun abortActiveTransfer() {
        runCatching { sharedHttpStrategyRef?.close() }
        runCatching { (activeStrategy as? AutoCloseable)?.close() }
    }

    fun handleCancel(label: String?) {
        paused.set(false)
        cancelRequested.set(false)
        activeStrategy = null
        sharedHttpStrategyRef = null
        PhoneTransferDiagnostics.warn("Batch", "Cancelled label=${label ?: "Batch"}")
        uiState.update {
            it.copy(
                statusMessage = "Cancelled",
                isTransferring = false,
                isPaused = false,
                canResume = false,
                pauseReason = "",
                progressText = "",
            )
        }
        notificationHelper.cancelForeground()

        addHistoryItems(
            listOf(
                FileTransferHistoryItem(
                    nextHistoryId(),
                    label ?: "Transfer",
                    "Cancelled",
                    false,
                ),
            ),
        )
    }

    fun handleError(
        e: Exception,
        fileName: String?,
    ) {
        Log.e("BatchTransferRunner", "Transfer failed", e)
        PhoneTransferDiagnostics.error(
            "Batch",
            "Transfer failed file=${captureFileRef(fileName)}",
            e,
        )
        paused.set(false)
        cancelRequested.set(false)
        activeStrategy = null
        sharedHttpStrategyRef = null
        val errorMessage =
            e.localizedMessage?.trim().takeUnless { it.isNullOrEmpty() }
                ?: "Unknown transfer error"

        addHistoryItems(
            listOf(
                FileTransferHistoryItem(
                    nextHistoryId(),
                    fileName ?: "Batch",
                    "Failed: ${e.message}",
                    false,
                ),
            ),
        )

        uiState.update {
            it.copy(
                statusMessage = "Error: $errorMessage",
                isTransferring = false,
                isPaused = false,
                canResume = false,
                pauseReason = "",
                progressText = terminalTransferErrorProgressText(errorMessage),
            )
        }
        notificationHelper.showError(message = errorMessage)
    }

    /** An HTTP attempt is paused on the phone and on the watch so it can resume from the partial file. */
    fun pauseTransfer(): Boolean {
        val state = uiState.value
        if (!state.isTransferring || state.isPaused) return false

        val httpStrategy = activeStrategy as? HttpTransferServer
        val transferId = currentTransferIdInternal
        val nodeId = currentTargetNodeIdInternal
        val fileName = currentFileNameInternal
        val progressText =
            if (httpStrategy != null && !transferId.isNullOrBlank() && !nodeId.isNullOrBlank()) {
                paused.set(true)
                httpPauseRequested.set(true)
                PhoneTransferDiagnostics.warn(
                    "Batch",
                    "Manual HTTP pause requested file=${captureFileRef(fileName)} id=$transferId",
                )
                httpStrategy.requestPause(transferId)
                requestPauseOnWatch(nodeId, transferId)
                buildManualPauseProgressText(
                    filePrefix =
                        uiState.value.progressText
                            .lineSequence()
                            .firstOrNull { it.startsWith("File ", ignoreCase = true) }
                            ?: fileName?.let { "File: $it" }
                            ?: "",
                    existingText = uiState.value.progressText,
                )
            } else {
                paused.set(true)
                PhoneTransferDiagnostics.warn("Batch", "Paused by user")
                "Paused by user"
            }
        publishPausedByUser(uiState, notificationHelper, progressText)
        return true
    }

    fun resumeTransfer(): Boolean {
        val state = uiState.value
        if (!state.isPaused) return false

        paused.set(false)
        httpPauseRequested.set(false)
        PhoneTransferDiagnostics.log("Batch", "Resume requested by user")
        uiState.update {
            it.copy(
                isPaused = false,
                canResume = false,
                pauseReason = "",
                statusMessage = "Resuming…",
                progressText = "Resuming…",
            )
        }
        notificationHelper.updateProgress((uiState.value.progress * 100f).toInt(), "Resuming…", false)
        return true
    }
}

private fun publishPausedByUser(
    uiState: MutableStateFlow<FileTransferUiState>,
    notificationHelper: TransferNotifications,
    progressText: String,
) {
    uiState.update {
        it.copy(
            isPaused = true,
            canResume = true,
            pauseReason = "Paused by user",
            statusMessage = "Paused",
            progressText = progressText,
        )
    }
    notificationHelper.updateProgress(
        (uiState.value.progress * 100f).toInt(),
        progressText,
        true,
    )
}
