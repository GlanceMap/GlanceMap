package com.glancemap.glancemapwearos.data.repository

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiSubfolder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

/** Reads a small file laid out as OpenAndroMaps does, with the same places repeated under several activities. */
@RunWith(AndroidJUnit4::class)
class PoiRepositoryFolderQueryTest {
    private lateinit var directory: File
    private lateinit var path: String
    private lateinit var repository: PoiRepositoryImpl
    private val viewport = PoiViewport(minLat = 45.0, maxLat = 46.0, minLon = 6.0, maxLon = 7.0)

    @Before
    fun setUp() {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        directory = Files.createTempDirectory(target.cacheDir.toPath(), "poi-folders").toFile()
        val file = File(directory, "region.osm.poi")
        writeOamFile(file)
        path = file.absolutePath
        repository = PoiRepositoryImpl(OwnFolders(target, directory))
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun shownIds(vararg folders: Int): List<Long> {
        val points = runBlocking { repository.queryPoiPoints(path, viewport, folders.toSet(), limit = 100) }
        return points.map { it.id }
    }

    @Test
    fun theFileListsTheSharedFoldersWithoutRepeats() {
        val categories = runBlocking { repository.readCategories(path) }

        assertEquals(listOf(PoiFolder.WATER.id, WATER, SPRINGS, PoiFolder.HUTS.id, HUTS), categories.map { it.id })
        assertEquals(2, runBlocking { repository.countPoiPoints(path, setOf(WATER)) })
        assertEquals(3, runBlocking { repository.countPoiPoints(path, setOf(WATER, SPRINGS)) })
    }

    @Test
    fun oneFolderShowsAllItsPlacesAndNothingElseOfItsGroup() {
        assertEquals(listOf(1L, 2L), shownIds(PoiFolder.WATER.id, WATER))
        assertEquals(listOf(2L, 3L), shownIds(PoiFolder.WATER.id, SPRINGS))
        assertEquals(listOf(1L, 2L, 3L, 4L), shownIds(WATER, SPRINGS, HUTS))
        assertEquals(emptyList<Long>(), shownIds(PoiFolder.WATER.id))
    }

    @Test
    fun theLimitTakesTheFirstPlacesThatAreShown() {
        val first = runBlocking { repository.queryPoiPoints(path, viewport, setOf(SPRINGS, HUTS), limit = 2) }

        assertEquals(listOf(2L, 3L), first.map { it.id })
        assertEquals("Place 2", first.first().name)
    }

    @Test
    fun listsAndSearchFollowTheSameFolders() {
        val listed = runBlocking { repository.queryPoiPointsByCategories(path, setOf(WATER), limit = 10) }
        val found = runBlocking { repository.searchPoiPoints(path, "Place", setOf(SPRINGS), limit = 10) }

        assertEquals(listOf(1L, 2L), listed.map { it.id })
        assertEquals(listOf(2L, 3L), found.map { it.id })
    }

    private fun writeOamFile(file: File) {
        val database = SQLiteDatabase.openOrCreateDatabase(file, null)
        listOf(
            "CREATE TABLE poi_categories (id INTEGER, name TEXT, parent INTEGER, PRIMARY KEY (id))",
            "CREATE TABLE poi_data (id INTEGER, data TEXT, PRIMARY KEY (id))",
            "CREATE TABLE poi_category_map (id INTEGER, category INTEGER, PRIMARY KEY (id, category))",
            "CREATE TABLE poi_index (id INTEGER, lat REAL, lon REAL, PRIMARY KEY (id))",
            "CREATE TABLE metadata (name TEXT, value TEXT)",
            "INSERT INTO poi_categories VALUES (1, '010: Cycling / Radfahren', 20), " +
                "(2, 'Drinking water / Trinkwasser', 1), (3, '020: Hiking / Wandern', 20), " +
                "(4, 'Drinking water / Trinkwasser', 3), (5, 'Springs / Quellen', 3), " +
                "(6, 'Alpine Huts / Alpenhütten', 3), (8, '300: MappersInformation / MappersInformation', 20), " +
                "(9, 'noexit yes / noexit yes', 8), (20, 'root', NULL)",
            // Place 6 is a note for map editors; place 5 is filed under nothing.
            "INSERT INTO poi_category_map VALUES (1, 2), (1, 4), (2, 2), (2, 4), (2, 5), (3, 5), (4, 6), (6, 9)",
        ).forEach(database::execSQL)
        (1..6).forEach { id ->
            database.execSQL("INSERT INTO poi_index VALUES ($id, ${45.0 + id * 0.1}, 6.5)")
            database.execSQL("INSERT INTO poi_data VALUES ($id, 'name=Place $id')")
        }
        database.close()
    }

    /** Keeps the app's own POI files and their cache out of the test. */
    private class OwnFolders(
        base: Context,
        private val root: File,
    ) : ContextWrapper(base) {
        override fun getDir(
            name: String,
            mode: Int,
        ): File = File(root, name).apply { mkdirs() }

        override fun getCacheDir(): File = File(root, "cache").apply { mkdirs() }
    }

    private companion object {
        val WATER = PoiSubfolder.DRINKING_WATER.id
        val SPRINGS = PoiSubfolder.SPRINGS.id
        val HUTS = PoiSubfolder.ALPINE_HUTS.id
    }
}
