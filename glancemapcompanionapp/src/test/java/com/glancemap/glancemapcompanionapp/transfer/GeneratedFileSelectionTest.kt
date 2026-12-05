package com.glancemap.glancemapcompanionapp.transfer

import com.glancemap.glancemapcompanionapp.FileTransferUiState
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GeneratedFileSelectionTest {
    private val alreadyRunning = R.string.phone_files_poi_import_already_running
    private val transferRunning = R.string.phone_files_transfer_in_progress_please_wait_or_cancel

    @Test
    fun `a running job of the same kind blocks first`() {
        assertEquals(
            alreadyRunning,
            generatedFileJobBlockedMessageRes(true, FileTransferUiState(isTransferring = true), alreadyRunning),
        )
    }

    @Test
    fun `a running or paused transfer blocks`() {
        assertEquals(
            transferRunning,
            generatedFileJobBlockedMessageRes(false, FileTransferUiState(isTransferring = true), alreadyRunning),
        )
        assertEquals(
            transferRunning,
            generatedFileJobBlockedMessageRes(false, FileTransferUiState(isPaused = true), alreadyRunning),
        )
    }

    @Test
    fun `idle state allows the job`() {
        assertNull(generatedFileJobBlockedMessageRes(false, FileTransferUiState(), alreadyRunning))
    }
}
