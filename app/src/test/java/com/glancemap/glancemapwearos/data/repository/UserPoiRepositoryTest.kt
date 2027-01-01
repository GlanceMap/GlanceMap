package com.glancemap.glancemapwearos.data.repository

import android.content.ContextWrapper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class UserPoiRepositoryTest {
    private lateinit var root: File
    private lateinit var storeDir: File
    private lateinit var repository: UserPoiRepository

    private val storeFile get() = File(storeDir, "mycreation.json")
    private val tempFile get() = File(storeDir, "mycreation.json.tmp")

    @Before
    fun setUp() {
        root = Files.createTempDirectory("user-poi-repository").toFile()
        storeDir = File(root, "app_user_poi").apply { mkdirs() }
        repository = UserPoiRepository(TestContext(root))
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    @Test
    fun missingStoreRecoversFromCompletedTempFile() =
        runBlocking {
            tempFile.writeText(storeJson("Summit"))

            val state = repository.readSourceState()

            assertEquals(listOf("Summit"), state.points.map { it.name })
            assertTrue(state.fileEnabled)
            assertTrue(storeFile.isFile)
            assertFalse(tempFile.exists())
        }

    @Test
    fun corruptTempWithoutStoreReadsAsEmpty() =
        runBlocking {
            tempFile.writeText("{corrupt")

            val state = repository.readSourceState()

            assertTrue(state.points.isEmpty())
            assertFalse(state.fileEnabled)
            assertFalse(storeFile.exists())
        }

    @Test
    fun validStoreWinsOverStaleOrCorruptTemp() =
        runBlocking {
            storeFile.writeText(storeJson("Newer"))
            tempFile.writeText(storeJson("Stale"))

            assertEquals(listOf("Newer"), repository.readSourceState().points.map { it.name })

            tempFile.writeText("{corrupt")
            assertEquals(listOf("Newer"), repository.readSourceState().points.map { it.name })
        }

    @Test
    fun writeReplacingExistingStoreKeepsExactlyOneValidStore() =
        runBlocking {
            storeFile.writeText(storeJson("Before"))

            repository.renamePoi(id = POI_ID, newName = "After")

            assertEquals(listOf("mycreation.json"), storeDir.list()?.sorted())
            assertEquals(listOf("After"), repository.readSourceState().points.map { it.name })
        }

    @Test
    fun changesMadeAtTheSameTimeAreAllKept() {
        val ids = (1L..SIMULTANEOUS_CHANGES).toList()
        storeFile.writeText(storeJson("Before", ids))

        runBlocking {
            ids.forEach { id -> launch(Dispatchers.IO) { repository.renamePoi(id = id, newName = "Place $id") } }
        }

        val names = runBlocking { repository.readSourceState() }.points.associate { it.id to it.name }
        assertEquals(ids.associateWith { "Place $it" }, names)
    }

    private fun storeJson(
        name: String,
        ids: List<Long> = listOf(POI_ID),
    ): String =
        JSONObject()
            .put("fileEnabled", true)
            .put("categoryEnabled", true)
            .put(
                "points",
                JSONArray(
                    ids.map { id ->
                        JSONObject()
                            .put("id", id)
                            .put("name", name)
                            .put("lat", 45.1)
                            .put("lon", 6.6)
                            .put("createdAtEpochMs", id)
                    },
                ),
            ).toString()

    private class TestContext(
        private val root: File,
    ) : ContextWrapper(null) {
        override fun getDir(
            name: String,
            mode: Int,
        ): File = File(root, "app_$name").apply { mkdirs() }
    }

    private companion object {
        const val POI_ID = 1_700_000_000_000L
        const val SIMULTANEOUS_CHANGES = 24L
    }
}
