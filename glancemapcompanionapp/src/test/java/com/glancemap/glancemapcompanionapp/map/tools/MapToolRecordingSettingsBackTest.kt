package com.glancemap.glancemapcompanionapp.map.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Back from REC settings: the REC panel when its gear opened them, General settings from the Record card. */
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
    fun recordCardSettingsKeepTheCardAndBackReturnsToTheMap() {
        val card = PhoneMapUiState(recordingStartOpen = true)
        val settings = card.openRecordingSettingsAtCurrentSize()
        assertTrue(settings.recordingStartOpen)
        assertTrue(settings.toolPanel.returnsToRecordCard)
        assertFalse(settings.toolPanel.returnsToRecording)
        assertEquals(MapTool.SETTINGS, settings.toolPanel.activeTool)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, settings.toolPanel.featureSettingsSection)

        // A REC settings sub-page goes back to REC settings first, then Back closes the panel onto the card.
        val dashboard =
            settings.toolPanel.showFeatureSettingsSection(MapToolFeatureSettingsSection.GENERAL_RECORDING_DASHBOARD)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, dashboard.back().featureSettingsSection)
        val back = settings.onMapBack()
        assertEquals(MapToolPanelMode.CLOSED, back.toolPanel.mode)
        assertTrue(back.recordingStartOpen)
        assertFalse(back.toolPanel.returnsToRecordCard)
    }

    @Test
    fun recSettingsWithoutTheCardOrPanelStillGoBackToGeneralSettings() {
        val settings = PhoneMapUiState().openRecordingSettingsAtCurrentSize()
        assertFalse(settings.toolPanel.returnsToRecording)
        assertFalse(settings.toolPanel.returnsToRecordCard)
        assertEquals(MapToolFeatureSettingsSection.GENERAL_RECORDING, settings.toolPanel.featureSettingsSection)

        val back = settings.toolPanel.back()
        assertEquals(MapTool.SETTINGS, back.activeTool)
        assertEquals(MapToolContentMode.MAIN, back.contentMode)
    }
}
