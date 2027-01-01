package com.glancemap.glancemapcompanionapp.map.poi

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.trailcore.poi.PoiFolder
import com.glancemap.trailcore.poi.PoiSubfolder
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files

/** Reads a small file laid out as OpenAndroMaps does, with the same places repeated under several activities. */
@RunWith(AndroidJUnit4::class)
class PhoneMapPoiFolderQueryTest {
    private lateinit var directory: File
    private lateinit var repository: PhoneMapPoiRepository
    private val near = PhoneMapViewport(45.0, 46.0, 6.0, 7.0, zoom = 14.0)
    private val far = near.copy(zoom = 8.0)

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        directory = Files.createTempDirectory(context.cacheDir.toPath(), "phone-poi-folders").toFile()
        writeOamFile(File(directory, FILE))
        repository = PhoneMapPoiRepository({ directory }, PhoneMapPoiFileContentsCache())
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    private fun source() = runBlocking { repository.sources().single() }

    private fun shownIds(
        source: PhoneMapPoiSource,
        viewport: PhoneMapViewport = near,
        farFolders: Set<Int> = emptySet(),
    ): List<Long> =
        runBlocking {
            repository
                .queryViewport(
                    viewport,
                    limit = 180,
                    PhoneMapPoiViewportFilter(
                        disabledCategoryIds = mapOf(FILE to source.hiddenFileCategoryIds),
                        oneByOne =
                            PhoneMapPoiOneByOne(
                                hidden = mapOf(FILE to source.hiddenPois.keys),
                                shown = mapOf(FILE to source.shownPois.keys),
                            ),
                        farCategoryIds = mapOf(FILE to source.fileCategoryIds(farFolders)),
                    ),
                ).pois
                .mapNotNull { it.storedId() }
                .sorted()
        }

    @Test
    fun theFileListsTheSharedFoldersWithoutRepeats() {
        val source = source()

        assertEquals(
            listOf(PoiFolder.WATER.id, WATER, SPRINGS, PoiFolder.HUTS.id, HUTS),
            source.categories.map { it.id },
        )
        assertEquals(5, source.poiCount)
        assertEquals(2, source.places.placesIn(setOf(WATER)))
        assertEquals(3, source.places.placesIn(setOf(WATER, SPRINGS)))
    }

    @Test
    fun onlyTheNotesAreLeftOutWhenEverythingIsOn() {
        // Place 6 is a note for map editors; place 5 is filed under nothing.
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), shownIds(source()))
    }

    @Test
    fun oneFolderOnShowsAllItsPlacesAlsoThoseInAHiddenOne() {
        val source = source()
        val all = source.categories.map { it.id }.toSet()

        assertEquals(listOf(1L, 2L, 5L), shownIds(source.copy(disabledCategoryIds = all - WATER)))
        assertEquals(listOf(2L, 3L, 5L), shownIds(source.copy(disabledCategoryIds = all - SPRINGS)))
        assertEquals(listOf(2L, 3L, 4L, 5L), shownIds(source.copy(disabledCategoryIds = setOf(WATER))))
    }

    @Test
    fun placesSwitchedOneByOneStillGoAgainstTheirFolder() {
        val source = source()

        val hidden = source.copy(hiddenPois = mapOf(2L to setOf(WATER, SPRINGS)))
        assertEquals(listOf(1L, 3L, 4L, 5L), shownIds(hidden))
        val shown = source.copy(disabledCategoryIds = setOf(HUTS), shownPois = mapOf(4L to setOf(HUTS)))
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), shownIds(shown))
    }

    @Test
    fun farZoomShowsOnlyFarFoldersThatAreOn() {
        val source = source()

        assertEquals(listOf(4L), shownIds(source, far, setOf(HUTS)))
        // Place 2 is also a spring, which is off, but its far folder is on.
        val springsOff = source.copy(disabledCategoryIds = setOf(SPRINGS))
        assertEquals(listOf(1L, 2L, 4L), shownIds(springsOff, far, setOf(HUTS, WATER, SPRINGS)))
        assertEquals(emptyList<Long>(), shownIds(source.copy(disabledCategoryIds = setOf(HUTS)), far, setOf(HUTS)))
    }

    @Test
    fun aListedPlaceKnowsEveryFolderItIsIn() {
        val source = source()

        val listed = runBlocking { repository.categoryPois(FILE, source.fileCategoryIds(setOf(WATER)), limit = 300) }

        assertEquals(listOf(1L, 2L), listed.map { it.storedId() })
        assertEquals(setOf(WATER, SPRINGS), source.categories.listedIdsOf(listed.last().categoryIds.orEmpty()))
        assertNull(runBlocking { repository.queryViewport(near, 180) }.pois.first().categoryIds)
    }

    private fun writeOamFile(file: File) {
        val database = SQLiteDatabase.openOrCreateDatabase(file, null)
        listOf(
            "CREATE TABLE poi_categories (id INTEGER, name TEXT, parent INTEGER, PRIMARY KEY (id))",
            "CREATE TABLE poi_data (id INTEGER, data TEXT, PRIMARY KEY (id))",
            "CREATE TABLE poi_category_map (id INTEGER, category INTEGER, PRIMARY KEY (id, category))",
            "CREATE TABLE poi_index (id INTEGER, lat REAL, lon REAL, PRIMARY KEY (id))",
            "CREATE TABLE metadata (name TEXT, value TEXT)",
            "INSERT INTO poi_categories VALUES (1, '010: Cycling / Radfahren', 20), (2, 'Drinking water / Trinkwasser', 1), " +
                "(3, '020: Hiking / Wandern', 20), (4, 'Drinking water / Trinkwasser', 3), (5, 'Springs / Quellen', 3), " +
                "(6, 'Alpine Huts / Alpenhütten', 3), (7, 'Caves / Höhlen', 3), " +
                "(8, '300: MappersInformation / MappersInformation', 20), (9, 'noexit yes / noexit yes', 8), " +
                "(20, 'root', NULL)",
            "INSERT INTO poi_category_map VALUES (1, 2), (1, 4), (2, 2), (2, 4), (2, 5), (3, 5), (4, 6), (6, 9)",
        ).forEach(database::execSQL)
        (1..6).forEach { id ->
            database.execSQL("INSERT INTO poi_index VALUES ($id, ${45.0 + id * 0.1}, 6.5)")
            database.execSQL("INSERT INTO poi_data VALUES ($id, 'name=Place $id')")
        }
        database.close()
    }

    private companion object {
        const val FILE = "region.osm.poi"
        val WATER = PoiSubfolder.DRINKING_WATER.id
        val SPRINGS = PoiSubfolder.SPRINGS.id
        val HUTS = PoiSubfolder.ALPINE_HUTS.id
    }
}
