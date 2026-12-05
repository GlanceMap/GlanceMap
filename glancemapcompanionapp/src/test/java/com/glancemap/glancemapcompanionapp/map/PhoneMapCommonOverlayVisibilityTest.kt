package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.overlays.phoneMapGpxPreviewVisible
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapCommonOverlayVisibilityTest {
    @Test
    fun previewIsHiddenForSearchAndForPlaceCardsOnTheTwoDimensionalMap() {
        assertTrue(phoneMapGpxPreviewVisible(false, false, false, false, terrain = false))
        assertFalse(phoneMapGpxPreviewVisible(true, false, false, false, terrain = false))
        assertFalse(phoneMapGpxPreviewVisible(false, true, false, false, terrain = false))
        assertFalse(phoneMapGpxPreviewVisible(false, false, true, false, terrain = false))
        assertFalse(phoneMapGpxPreviewVisible(false, false, false, true, terrain = false))
    }

    @Test
    fun terrainPreviewOnlyCompetesWithSearch() {
        assertTrue(phoneMapGpxPreviewVisible(false, false, true, true, terrain = true))
        assertFalse(phoneMapGpxPreviewVisible(true, false, true, true, terrain = true))
        assertFalse(phoneMapGpxPreviewVisible(false, true, true, true, terrain = true))
    }
}
