package com.glancemap.glancemapcompanionapp.map.poi

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneMapPoiFileNameLockTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun `a Library rename and delete wait while a trip holds the POI file names`() =
        runBlocking {
            val directory = temporaryFolder.newFolder("poi")
            File(directory, "Alps.poi").writeText("user")
            File(directory, "Old.poi").writeText("user")
            val repository = PhoneMapPoiRepository(directory)

            phoneMapPoiFileNameLock.lock()
            val rename = async(Dispatchers.Default) { repository.renameSource("Alps.poi", "Trip nights") }
            val delete = async(Dispatchers.Default) { repository.deleteSource("Old.poi") }
            delay(WAIT_MS)
            assertFalse(rename.isCompleted || delete.isCompleted)
            assertTrue(File(directory, "Alps.poi").isFile && File(directory, "Old.poi").isFile)
            phoneMapPoiFileNameLock.unlock()

            assertEquals("Trip nights.poi", rename.await())
            delete.await()
            assertTrue(File(directory, "Trip nights.poi").isFile)
            assertFalse(File(directory, "Old.poi").exists())
        }

    @Test
    fun `renaming to the same name keeps the file`() =
        runBlocking {
            val directory = temporaryFolder.newFolder("same")
            File(directory, "Alps.poi").writeText("user")

            assertEquals("Alps.poi", PhoneMapPoiRepository(directory).renameSource("Alps.poi", "Alps"))
            assertTrue(File(directory, "Alps.poi").isFile)
        }

    private companion object {
        const val WAIT_MS = 200L
    }
}
