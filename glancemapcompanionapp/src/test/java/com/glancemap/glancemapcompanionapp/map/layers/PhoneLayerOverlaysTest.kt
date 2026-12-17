package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneLayerOverlaysTest {
    private val stored = InMemorySharedPreferences()
    private val preference = PhoneSeamarkPreference(stored)

    @Test
    fun the3dViewIsExplainedBeforeTheMissingConnection() {
        assertNull(layerOverlayBlock(terrain3d = false, online = true))
        assertEquals(LayerOverlayBlock.NO_INTERNET, layerOverlayBlock(terrain3d = false, online = false))
        assertEquals(LayerOverlayBlock.TERRAIN_3D, layerOverlayBlock(terrain3d = true, online = true))
        assertEquals(LayerOverlayBlock.TERRAIN_3D, layerOverlayBlock(terrain3d = true, online = false))
    }

    @Test
    fun unavailableOverlayKeepsTheSavedChoiceButIsNotActive() {
        preference.update(true)

        val blocked = seamarkOverlaySpec(preference, LayerOverlayBlock.NO_INTERNET)
        assertTrue(blocked.chosen)
        assertFalse(blocked.active)
        assertTrue(seamarkOverlaySpec(preference, block = null).active)
        assertTrue(PhoneSeamarkPreference(stored).enabled)
    }

    @Test
    fun choiceSurvivesANewPreferenceInstance() {
        assertFalse(preference.enabled)
        seamarkOverlaySpec(preference, block = null).onChange(true)
        assertTrue(PhoneSeamarkPreference(stored).enabled)
        seamarkOverlaySpec(preference, block = null).onChange(false)
        assertFalse(PhoneSeamarkPreference(stored).enabled)
    }

    @Test
    fun messageGivesTheReasonAfterATapAndTheWarningWhileShown() {
        preference.update(true)
        val shown = seamarkOverlaySpec(preference, block = null)
        val blocked = seamarkOverlaySpec(preference, LayerOverlayBlock.TERRAIN_3D)

        assertEquals(listOf(R.string.map_layer_overlay_seamarks_note), layerOverlayMessages(listOf(shown), null))
        assertEquals(emptyList<Int>(), layerOverlayMessages(listOf(blocked), null))
        val reason = listOf(R.string.map_layer_overlay_unavailable_3d)
        assertEquals(reason, layerOverlayMessages(listOf(blocked), blocked.id))
        // Once the overlay can be shown again, the old reason gives way to its note.
        assertEquals(listOf(shown.note), layerOverlayMessages(listOf(shown), shown.id))
    }
}
