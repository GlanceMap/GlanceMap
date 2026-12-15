package com.glancemap.glancemapcompanionapp.map.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneSourceFolderPathTest {
    private fun path(documentId: String) = phoneFolderDisplayPath(documentId, "Internal storage", "SD card")

    @Test
    fun internalStorageFolderShowsFullPath() {
        assertEquals("Internal storage/Download/Hikes/GPX", path("primary:Download/Hikes/GPX"))
        assertEquals("Internal storage", path("primary:"))
    }

    @Test
    fun documentsAndSdCardFoldersShowTheirVolume() {
        assertEquals("Internal storage/Documents/GPX", path("home:GPX"))
        assertEquals("SD card/Maps/Alps", path("1A2B-3C4D:Maps/Alps"))
    }

    @Test
    fun rawPathsAreShownAsFileSystemPaths() {
        assertEquals("/storage/emulated/0/GPX", path("raw:/storage/emulated/0/GPX"))
    }

    @Test
    fun otherProvidersFallBackToTheFolderName() {
        assertNull(path("msf:1234"))
        assertNull(path("acc=1;doc=encoded"))
    }
}
