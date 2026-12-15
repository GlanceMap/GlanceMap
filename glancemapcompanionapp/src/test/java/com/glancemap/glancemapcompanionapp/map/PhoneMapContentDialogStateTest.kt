package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.io.File

class PhoneMapContentDialogStateTest {
    @Test
    fun renameStartsWithMapNameWithoutExtensionAndClearsPreviousError() {
        val state = PhoneMapContentDialogState()
        val target = PhoneMapManagedContent.OfflineMap(PhoneOfflineMap(File("trail.MAP"), "fixture"))
        state.error = "earlier failure"

        state.openRename(target)

        assertSame(target, state.renameTarget)
        assertEquals("trail", state.name)
        assertNull(state.error)
    }

    @Test
    fun deleteKeepsFullDisplayNameAndClearsPreviousError() {
        val state = PhoneMapContentDialogState()
        val target = PhoneMapManagedContent.Poi(PhoneMapPoiSource(fileName = "places.poi", isReadable = true))
        state.error = "earlier failure"

        state.openDelete(target)

        assertSame(target, state.deleteTarget)
        assertEquals("places.poi", state.deleteTarget?.displayName)
        assertNull(state.error)
    }
}
