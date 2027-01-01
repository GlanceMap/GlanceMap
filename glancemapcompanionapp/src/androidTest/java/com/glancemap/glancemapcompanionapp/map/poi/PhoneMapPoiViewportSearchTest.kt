package com.glancemap.glancemapcompanionapp.map.poi

import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCategoryFilter
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteViewport
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqliteCategoryPoints
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqliteFiling
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqlitePoints
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqlitePointsByIds
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqliteViewport
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.file.Files
import kotlin.random.Random

/** The map's POI search and the Library's folder lists must return the POIs a plain query does, in the same order. */
@RunWith(AndroidJUnit4::class)
class PhoneMapPoiViewportSearchTest {
    private lateinit var directory: File
    private lateinit var file: File
    private val random = Random(SEED)
    private val places = List(PLACES) { coordinate(45.0) to coordinate(6.0) }

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        directory = Files.createTempDirectory(context.cacheDir.toPath(), "phone-poi-search").toFile()
        file = File(directory, "region.poi")
        writeFile()
    }

    @After
    fun tearDown() {
        directory.deleteRecursively()
    }

    @Test
    fun closeSearchesReturnWhatThePlainQueryReturned() {
        compareSearches { PoiSqliteCategoryFilter(excluded = someCategories()) }
    }

    @Test
    fun zoomedOutSearchesReturnWhatThePlainQueryReturned() {
        compareSearches {
            PoiSqliteCategoryFilter(someCategories(), required = someCategories() + random.nextInt(CATEGORIES))
        }
    }

    @Test
    fun folderListsReturnWhatThePlainQueryReturned() {
        val filedIds = checkNotNull(readPoiSqliteFiling(file).filedIds)
        repeat(SEARCHES) {
            val categories = someCategories()
            val limit = LIMITS.random(random)
            val clause = "EXISTS (SELECT 1 FROM poi_category_map m WHERE m.id = pi.id AND m.category IN (${categories.joinToString()}))"
            val expected = readPoiSqlitePoints(file, plainSql(clause, limit), emptyArray())

            assertEquals("$categories $limit", expected, readPoiSqliteCategoryPoints(file, categories, limit))
            val known = checkNotNull(filedIds.idsIn(categories))
            assertEquals("$categories $limit", expected, readPoiSqlitePointsByIds(file, known, limit))
        }
    }

    @Test
    fun onlySmallFoldersKeepTheirPois() {
        val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READWRITE)
        database.execSQL("INSERT INTO poi_categories VALUES (50, 'Benches', NULL), (51, 'Huts', NULL)")
        database.execSQL("DELETE FROM poi_category_map")
        database.execSQL("INSERT INTO poi_category_map SELECT id, 50 FROM poi_index WHERE id < 1001")
        database.execSQL("INSERT INTO poi_category_map SELECT id, 51 FROM poi_index WHERE id >= 2000")
        database.close()

        val filing = readPoiSqliteFiling(file)

        assertEquals(1001, filing.places.placesIn(setOf(50)))
        assertNull(filing.filedIds?.idsIn(setOf(50)))
        assertEquals((2000L until PLACES).toList(), filing.filedIds?.idsIn(setOf(51)))
    }

    private fun compareSearches(filter: () -> PoiSqliteCategoryFilter) {
        var found = 0
        var full = 0
        repeat(SEARCHES) {
            val viewport = someViewport()
            val categories = filter()
            val limit = LIMITS.random(random)
            val expected = plainSearch(viewport, limit, categories)

            assertEquals("$viewport $categories $limit", expected, readPoiSqliteViewport(file, viewport, limit, categories))
            if (expected.isNotEmpty()) found += 1
            if (expected.size == limit) full += 1
        }
        // The searches must cover both a map with room left and one where the limit decides which POIs show.
        assertTrue("found=$found full=$full", full > SEARCHES / 10 && found - full > SEARCHES / 10)
    }

    private fun plainSearch(
        viewport: PoiSqliteViewport,
        limit: Int,
        categories: PoiSqliteCategoryFilter,
    ): List<PoiSqlitePoint> {
        val clauses =
            buildList {
                if (categories.excluded.isNotEmpty()) {
                    add(
                        "AND (EXISTS (SELECT 1 FROM poi_category_map m WHERE m.id = pi.id " +
                            "AND m.category NOT IN (${categories.excluded.joinToString()})) " +
                            "OR NOT EXISTS (SELECT 1 FROM poi_category_map m WHERE m.id = pi.id))",
                    )
                }
                if (categories.required.isNotEmpty()) {
                    add(
                        "AND EXISTS (SELECT 1 FROM poi_category_map m WHERE m.id = pi.id " +
                            "AND m.category IN (${categories.required.joinToString()}))",
                    )
                }
            }
        val bounds = arrayOf(viewport.minLat, viewport.maxLat, viewport.minLon, viewport.maxLon)
        return readPoiSqlitePoints(
            file,
            plainSql("pi.lat BETWEEN ? AND ? AND pi.lon BETWEEN ? AND ? ${clauses.joinToString(" ")}", limit),
            bounds.map(Double::toString).toTypedArray(),
        )
    }

    private fun plainSql(
        where: String,
        limit: Int,
    ): String =
        "SELECT pi.id, pi.lat, pi.lon, pd.data, (SELECT pc.name FROM poi_category_map m " +
            "JOIN poi_categories pc ON pc.id = m.category WHERE m.id = pi.id ORDER BY pc.id LIMIT 1) AS category_name " +
            "FROM poi_index pi JOIN poi_data pd ON pd.id = pi.id WHERE $where ORDER BY pi.id LIMIT $limit"

    /** Often with edges exactly on a place, as those must count as inside. */
    private fun someViewport(): PoiSqliteViewport {
        val (lat, lon) = places.random(random)
        val (otherLat, otherLon) = if (random.nextBoolean()) places.random(random) else (lat + 0.05 to lon + 0.05)
        return PoiSqliteViewport(minOf(lat, otherLat), maxOf(lat, otherLat), minOf(lon, otherLon), maxOf(lon, otherLon))
    }

    private fun someCategories(): Set<Int> = List(listOf(0, 1, 4, CATEGORIES).random(random)) { random.nextInt(CATEGORIES) }.toSet()

    /** On a coarse grid, so several places share a latitude or longitude. */
    private fun coordinate(from: Double): Double = from + random.nextInt(GRID) / GRID.toDouble()

    private fun writeFile() {
        val database = SQLiteDatabase.openOrCreateDatabase(file, null)
        listOf(
            "CREATE TABLE poi_categories (id INTEGER, name TEXT, parent INTEGER, PRIMARY KEY (id))",
            "CREATE TABLE poi_data (id INTEGER, data TEXT, PRIMARY KEY (id))",
            "CREATE TABLE poi_category_map (id INTEGER, category INTEGER, PRIMARY KEY (id, category))",
            "CREATE TABLE poi_index (id INTEGER, lat REAL, lon REAL, PRIMARY KEY (id))",
            "CREATE INDEX poi_index_idx_lat ON poi_index (lat)",
            "CREATE INDEX poi_index_idx_lon ON poi_index (lon)",
        ).forEach(database::execSQL)
        database.beginTransaction()
        repeat(CATEGORIES) { database.execSQL("INSERT INTO poi_categories VALUES ($it, 'Category $it', NULL)") }
        places.forEachIndexed { id, (lat, lon) ->
            database.execSQL("INSERT INTO poi_index VALUES ($id, $lat, $lon)")
            database.execSQL("INSERT INTO poi_data VALUES ($id, 'name=Place $id')")
            // Up to three categories each, and none for a quarter of the places.
            List(random.nextInt(4)) { random.nextInt(CATEGORIES) }.distinct().forEach { category ->
                database.execSQL("INSERT INTO poi_category_map VALUES ($id, $category)")
            }
        }
        database.setTransactionSuccessful()
        database.endTransaction()
        database.close()
    }

    private companion object {
        const val SEED = 20261229
        const val PLACES = 3_000
        const val CATEGORIES = 12
        const val GRID = 400
        const val SEARCHES = 300
        val LIMITS = listOf(1, 20, 60, 180)
    }
}
