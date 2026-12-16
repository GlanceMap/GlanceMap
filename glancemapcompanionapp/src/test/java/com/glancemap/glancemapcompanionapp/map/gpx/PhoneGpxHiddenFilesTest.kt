package com.glancemap.glancemapcompanionapp.map.gpx

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneGpxHiddenFilesTest {
    private var stored = emptySet<String>()
    private val hidden = PhoneGpxHiddenFiles(read = { stored }, write = { stored = it })
    private val lake = PhoneGpxFolderFile("folder:lake", "lake.gpx", "lake")
    private val ridge = PhoneGpxFolderFile("folder:ridge", "ridge.gpx", "ridge")
    private val scan = PhoneGpxFolderScanResult(files = listOf(lake, ridge), folderName = "GPX")

    @Test
    fun aHiddenFileLeavesEveryLaterScanUntilAllAreShown() {
        hidden.hide(lake)

        assertEquals(scan.copy(files = listOf(ridge), hiddenCount = 1), hidden.leaveOut(scan))
        assertEquals(scan.copy(files = listOf(ridge), hiddenCount = 1), hidden.leaveOut(scan))

        hidden.showAll()

        assertEquals(scan, hidden.leaveOut(scan))
    }

    @Test
    fun aHiddenFileNoLongerInTheFolderIsNotCounted() {
        hidden.hide(lake)

        assertEquals(0, hidden.leaveOut(scan.copy(files = listOf(ridge))).hiddenCount)
    }

    @Test
    fun aFailedScanKeepsItsError() {
        hidden.hide(lake)
        val failed = PhoneGpxFolderScanResult(error = PhoneGpxFolderError.PERMISSION_LOST)

        assertEquals(failed, hidden.leaveOut(failed))
    }
}
