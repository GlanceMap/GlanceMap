package com.glancemap.glancemapcompanionapp.map.comparison

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneMapComparisonSelectionTest {
    @Test
    fun offlineComparisonTemporarilyStopsDuringStorageMove() {
        val layer = PhoneMapComparisonLayer.Offline(PhoneOfflineMap(File("fixture.map"), "fixture"))

        val before = phoneMapComparisonSelection(layer, alpha = 0.5f, storageMoveActive = false)
        val during = phoneMapComparisonSelection(layer, alpha = 0.5f, storageMoveActive = true)
        val after = phoneMapComparisonSelection(layer, alpha = 0.5f, storageMoveActive = false)

        assertEquals(layer, before.offline)
        assertTrue(before.offlineActive)
        assertNull(during.offline)
        assertFalse(during.offlineActive)
        assertEquals(layer, after.offline)
        assertTrue(after.offlineActive)
    }

    @Test
    fun transparentOnlineComparisonKeepsItsProviderButDoesNotOwnTheMap() {
        val layer = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP)

        val transparent = phoneMapComparisonSelection(layer, alpha = 0f, storageMoveActive = false)
        val visible = phoneMapComparisonSelection(layer, alpha = 0.5f, storageMoveActive = false)

        assertEquals(layer, transparent.online)
        assertNotNull(transparent.onlineProvider)
        assertEquals(transparent.onlineProvider, transparent.onlineRendererProvider)
        assertFalse(transparent.onlineActive)
        assertTrue(visible.onlineActive)
    }

    @Test
    fun absentComparisonUsesDefaultRendererWithoutBecomingActive() {
        val selection = phoneMapComparisonSelection(null, alpha = 1f, storageMoveActive = false)

        assertNull(selection.offline)
        assertNull(selection.online)
        assertNull(selection.onlineProvider)
        assertEquals(PhoneMapRendererCatalog.mainOnlineRasterProvider, selection.onlineRendererProvider)
        assertFalse(selection.offlineActive)
        assertFalse(selection.onlineActive)
    }
}
