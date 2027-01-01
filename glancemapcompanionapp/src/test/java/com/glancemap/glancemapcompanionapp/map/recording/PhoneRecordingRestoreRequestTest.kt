package com.glancemap.glancemapcompanionapp.map.recording

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneRecordingRestoreRequestTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun nothingSavedStartsNoService() {
        assertFalse(phoneRecordingRestorePending(hasRecordingDraft = { false }, hasActiveGuidance = { false }))
    }

    @Test
    fun aSavedDraftOrAnActiveGuidanceRouteIsRestored() {
        assertTrue(phoneRecordingRestorePending(hasRecordingDraft = { true }, hasActiveGuidance = { false }))
        assertTrue(phoneRecordingRestorePending(hasRecordingDraft = { false }, hasActiveGuidance = { true }))
    }

    @Test
    fun aDraftThatCannotBeCheckedIsLeftToTheService() {
        assertTrue(
            phoneRecordingRestorePending(
                hasRecordingDraft = { throw SecurityException("no access") },
                hasActiveGuidance = { false },
            ),
        )
    }

    @Test
    fun theDraftStoreSeesADraftOnlyOnceOneIsSavedAndUntilItIsCleared() {
        val directory = File(folder.root, "recording")
        val store = PhoneRecordingDraftStore(directory)
        assertFalse(store.hasSavedDraft())

        File(directory, "phone-rec-draft.json").apply {
            parentFile!!.mkdirs()
            writeText("{}")
        }
        val saved = PhoneRecordingDraftStore(directory)
        assertTrue(saved.hasSavedDraft())

        saved.clear()
        assertFalse(saved.hasSavedDraft())
    }
}
