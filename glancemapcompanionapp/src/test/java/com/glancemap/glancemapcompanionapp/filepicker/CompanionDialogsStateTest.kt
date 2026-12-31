package com.glancemap.glancemapcompanionapp.filepicker

import com.glancemap.glancemapcompanionapp.saveAndRestore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionDialogsStateTest {
    @Test
    fun anOpenDownloadComesBackAndKeepsItsProgress() {
        val state = CompanionDialogsState(null)
        state.openPoiDownload(forLibrary = true)
        assertTrue(state.takeClearOldProgress())
        assertFalse(state.takeClearOldProgress())

        val restored = restore(state)

        assertTrue(restored.showRefuges)
        assertTrue(restored.poiDownloadForLibrary)
        assertFalse(restored.showRouting)
        assertFalse(restored.takeClearOldProgress())
    }

    @Test
    fun openingADownloadAgainClearsItsOldProgress() {
        val state = restore(CompanionDialogsState(null).apply { openRoutingDownload() })
        state.closeDownloads()
        assertFalse(state.showRouting)

        state.openRoutingDownload()

        assertTrue(state.showRouting)
        assertTrue(state.takeClearOldProgress())
    }

    @Test
    fun anOpenGuideComesBackOnTheSameGuide() {
        val restored = restore(CompanionDialogsState(null).apply { openGuide(QuickGuideMode.MAP_LEGEND) })

        assertTrue(restored.showHowTo)
        assertEquals(QuickGuideMode.MAP_LEGEND, restored.quickGuideMode)
    }

    @Test
    fun whatsNewStillOpensWhenAnUpdateRestartsTheAppWithSavedState() {
        assertTrue(restore(CompanionDialogsState(null), CompanionLaunchDialog.WHATS_NEW).showWhatsNew)
        assertFalse(restore(CompanionDialogsState(null)).showWhatsNew)
        assertTrue(restore(CompanionDialogsState(CompanionLaunchDialog.WHATS_NEW)).showWhatsNew)
    }

    private fun restore(
        state: CompanionDialogsState,
        launch: CompanionLaunchDialog? = null,
    ): CompanionDialogsState = requireNotNull(CompanionDialogsState.saver(launch).saveAndRestore(state))
}
