package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxFolderSourceId
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSource
import com.glancemap.glancemapcompanionapp.saveAndRestore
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

    @Test
    fun onlyAGpxFolderFileIsTheUsersOwnFile() {
        val folderFile = gpx(phoneGpxFolderSourceId("content://provider/tree/gpx/document/trail.gpx"))

        assertSame(folderFile, folderFile.gpxFolderFileOrNull())
        assertNull(gpx("library-route").gpxFolderFileOrNull())
        assertNull(PhoneMapManagedContent.OfflineMap(PhoneOfflineMap(File("a.map"), "a")).gpxFolderFileOrNull())
        assertNull(PhoneMapManagedContent.Poi(PhoneMapPoiSource("places.poi", true)).gpxFolderFileOrNull())
    }

    @Test
    fun aRenameReopensWithTheTypedNameOnceItsFileIsListedAgain() {
        val map = PhoneOfflineMap(File("alps.map"), "a")
        val poi = PhoneMapPoiSource("alps.poi", isReadable = true)
        val track = gpx("alps")
        listOf(PhoneMapManagedContent.OfflineMap(map), PhoneMapManagedContent.Poi(poi), track).forEach { target ->
            val state = PhoneMapContentDialogState()
            state.openRename(target)
            state.name = "Typed name"

            val restored = requireNotNull(PhoneMapContentDialogState.Saver.saveAndRestore(state))
            restored.restoreRename(emptyList(), emptyList(), emptyList())
            assertNull(restored.renameTarget)
            restored.restoreRename(listOf(map), listOf(track.item), listOf(poi))

            assertEquals(target, restored.renameTarget)
            assertEquals("Typed name", restored.name)
        }
    }

    @Test
    fun nothingReopensWhenNoRenameWasOpen() {
        assertNull(PhoneMapContentDialogState.Saver.saveAndRestore(PhoneMapContentDialogState()))
    }

    private fun gpx(id: String): PhoneMapManagedContent.Gpx {
        val track = PhoneMapGpxTrack(id, emptyList())
        return PhoneMapManagedContent.Gpx(PhoneMapGpxItem(id, "Trail", track, enabled = false))
    }
}
