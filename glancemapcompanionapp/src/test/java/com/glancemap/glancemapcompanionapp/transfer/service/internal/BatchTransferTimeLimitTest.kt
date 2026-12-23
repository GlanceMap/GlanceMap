package com.glancemap.glancemapcompanionapp.transfer.service.internal

import com.glancemap.glancemapcompanionapp.transfer.FileTransferUiState
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchTransferTimeLimitTest {
    private val uiState =
        MutableStateFlow(
            FileTransferUiState(
                selectedFileDisplayNames = listOf("Alps.map"),
                isTransferring = true,
                isPaused = true,
                canResume = true,
                pauseReason = "Paused by user",
            ),
        )
    private val shown = mutableListOf<String>()
    private val failures = mutableListOf<String>()
    private val timeLimit = BatchTransferTimeLimit(uiState, shown::add, failures::add)

    @Test
    fun `the time limit ends the batch and keeps the chosen files so they can be sent again`() {
        timeLimit.publish(MESSAGE)

        assertStopped()
        assertEquals(listOf(MESSAGE), shown)
        assertEquals(listOf(MESSAGE), failures)
    }

    @Test
    fun `the cancelled transfer cannot replace the outcome or report it twice`() {
        timeLimit.publish(MESSAGE)
        uiState.value = uiState.value.copy(isTransferring = true, progressText = "Late progress")

        assertTrue(timeLimit.keepOutcome())

        assertStopped()
        assertEquals(listOf(MESSAGE), shown)
        assertEquals(listOf(MESSAGE), failures)
    }

    @Test
    fun `a batch the user cancels keeps its own outcome`() {
        timeLimit.publish(MESSAGE)
        timeLimit.reset()

        assertFalse(timeLimit.keepOutcome())
    }

    private fun assertStopped() {
        val state = uiState.value
        assertEquals(listOf("Alps.map"), state.selectedFileDisplayNames)
        assertFalse(state.isTransferring)
        assertFalse(state.isPaused)
        assertFalse(state.canResume)
        assertEquals("", state.pauseReason)
        assertEquals("Error: $MESSAGE", state.statusMessage)
        assertEquals("Error: $MESSAGE", state.progressText)
    }

    private companion object {
        const val MESSAGE = "Android's time limit stopped the transfer."
    }
}
