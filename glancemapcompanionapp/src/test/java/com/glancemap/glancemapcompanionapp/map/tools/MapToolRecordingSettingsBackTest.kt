package com.glancemap.glancemapcompanionapp.map.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Back from REC settings: the REC panel when its gear or the Record card opened them, else General settings. */
class MapToolRecordingSettingsBackTest {
    @Test
    fun recordingGearOpensRecSettingsAtThePanelHeightAndBackReturnsToRec() {
        val rec = PhoneMapUiState(toolPanel = MapToolPanelState().select(MapTool.REC).resize(0.61f))
        assertTrue(rec.toolPanel.showsRecordingPanel())
        assertFalse(rec.closeTool().toolPanel.showsRecordingPanel())

        val settings = rec.openRecordingSettingsAtCurrentSize()
        assertFalse(settings.toolPanel.showsRecordingPanel())
        assertEquals(MapTool.SETTINGS, settings.toolPanel.activeTool)
        assertEquals(MapToolContentMode.FEATURE_SETTINGS, settings.toolPanel.contentMode)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, settings.toolPanel.featureSettingsSection)
        assertEquals(MapToolPanelMode.SPLIT, settings.toolPanel.mode)
        assertEquals(0.61f, settings.toolPanel.splitFraction, 0f)

        // A REC settings sub-page goes back to REC settings first, then Back reopens the REC panel.
        val dashboard =
            settings.toolPanel.showFeatureSettingsSection(
                MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD,
            )
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, dashboard.back().featureSettingsSection)
        assertTrue(settings.toolPanel.showsGeneralSettingsShortcut(fullScreenPage = false))
        val back = settings.toolPanel.back()
        assertTrue(back.showsRecordingPanel())
        assertEquals(MapToolContentMode.MAIN, back.contentMode)
        assertEquals(MapToolPanelMode.SPLIT, back.mode)
        assertFalse(back.returnsToRecording)

        val full =
            rec
                .expandTool()
                .openRecordingSettingsAtCurrentSize()
                .toolPanel
                .back()
        assertTrue(full.showsRecordingPanel())
        assertEquals(MapToolPanelMode.EXPANDED, full.mode)
    }

    @Test
    fun recordCardSettingsKeepTheCardAndBackShowsTheRecPanel() {
        val card = PhoneMapUiState(recordingStartOpen = true)
        val settings = card.openRecordingSettingsAtCurrentSize()
        assertTrue(settings.recordingStartOpen)
        assertTrue(settings.toolPanel.returnsToRecording)
        assertEquals(MapTool.SETTINGS, settings.toolPanel.activeTool)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, settings.toolPanel.featureSettingsSection)

        // A REC settings sub-page goes back to REC settings first, then Back shows the REC panel under the card.
        val dashboard =
            settings.toolPanel.showFeatureSettingsSection(MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, dashboard.back().featureSettingsSection)
        assertTrue(settings.toolPanel.showsGeneralSettingsShortcut(fullScreenPage = false))
        val general = settings.openGeneralSettingsAtCurrentSize()
        assertEquals(MapTool.SETTINGS, general.toolPanel.activeTool)
        assertEquals(MapToolContentMode.MAIN, general.toolPanel.contentMode)
        assertFalse(general.toolPanel.returnsToRecording)

        val back = settings.onMapBack()
        assertTrue(back.toolPanel.showsRecordingPanel())
        assertEquals(MapToolContentMode.MAIN, back.toolPanel.contentMode)
        assertTrue(back.recordingStartOpen)
        assertFalse(back.toolPanel.returnsToRecording)
    }

    @Test
    fun recSettingsWithoutTheCardOrPanelStillGoBackToGeneralSettings() {
        val settings = PhoneMapUiState().openRecordingSettingsAtCurrentSize()
        assertFalse(settings.toolPanel.returnsToRecording)
        assertFalse(settings.toolPanel.showsGeneralSettingsShortcut(fullScreenPage = false))
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, settings.toolPanel.featureSettingsSection)

        val back = settings.toolPanel.back()
        assertEquals(MapTool.SETTINGS, back.activeTool)
        assertEquals(MapToolContentMode.MAIN, back.contentMode)
    }
}
