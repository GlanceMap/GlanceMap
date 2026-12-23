package com.glancemap.glancemapcompanionapp.transfer.service.internal

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneTransferDiagnostics
import com.glancemap.glancemapcompanionapp.transfer.FileTransferUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * The outcome of a batch that Android's time limit for the foreground service ended, so that the cancelled transfer
 * coroutine does not report it as cancelled by the user.
 */
internal class BatchTransferTimeLimit(
    private val uiState: MutableStateFlow<FileTransferUiState>,
    private val showError: (message: String) -> Unit,
    private val addFailure: (message: String) -> Unit,
) {
    @Volatile private var message: String? = null

    /** Forgets how the previous batch ended. */
    fun reset() {
        message = null
    }

    /**
     * Publishes the outcome at once: Android allows only a few seconds, which is less than the transfer coroutine
     * may need to stop.
     */
    fun publish(message: String) {
        this.message = message
        PhoneTransferDiagnostics.warn("Batch", "Foreground service time limit reached; stopping the batch")
        addFailure(message)
        uiState.update { it.stoppedByError(message) }
        showError(message)
    }

    /** True when the time limit ended the batch: the outcome is already shown, only late progress is replaced. */
    fun keepOutcome(): Boolean {
        val shown = message ?: return false
        uiState.update { it.stoppedByError(shown) }
        return true
    }
}
