package com.glancemap.glancemapcompanionapp.map.poi

import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteCodec
import com.glancemap.glancemapcompanionapp.refuges.PoiSqlitePoint
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteViewport
import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteWriteOptions
import com.glancemap.glancemapcompanionapp.refuges.readPoiSqliteViewport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class PhoneMapPoiRepositoryTest {
    @Test
    fun corruptSourcesAreReportedAndHealthyResultsRemainVisible() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val directory = Files.createTempDirectory(context.cacheDir.toPath(), "phone-poi-errors").toFile()
            try {
                directory.resolve("a-broken.poi").writeText("not a SQLite database")
                val viewport = PhoneMapViewport(45.0, 46.0, 6.0, 7.0, 14.0)
                val repository = PhoneMapPoiRepository(directory)

                val failed = repository.queryViewport(viewport, limit = 180)
                assertTrue(failed.pois.isEmpty())
                assertEquals(1, failed.queriedSources)
                assertEquals(1, failed.failedSources)
                assertEquals(PhoneMapPoiQueryDiagnosticOutcome.FAILED, phoneMapPoiQueryOutcome(failed, true))

                val healthy = directory.resolve("b-healthy.poi")
                PoiSqliteCodec.write(
                    healthy,
                    listOf(
                        PoiSqlitePoint(
                            sourceId = 1L,
                            lat = 45.5,
                            lon = 6.5,
                            categoryName = "Water",
                            tags = mapOf("name" to "Spring", "amenity" to "drinking_water"),
                        ),
                    ),
                    PoiSqliteWriteOptions(comment = "fixture", writer = "test"),
                )
                val partial = repository.queryViewport(viewport, limit = 180)
                assertEquals("Spring", partial.pois.single().label)
                assertEquals(2, partial.queriedSources)
                assertEquals(1, partial.failedSources)
                assertEquals(PhoneMapPoiQueryDiagnosticOutcome.PARTIAL, phoneMapPoiQueryOutcome(partial, true))

                val enabledOnly = repository.queryViewport(viewport, 180, PhoneMapPoiViewportFilter(setOf(healthy.name)))
                assertEquals(1, enabledOnly.pois.size)
                assertEquals(0, enabledOnly.failedSources)
                assertEquals(PhoneMapPoiQueryDiagnosticOutcome.COMPLETED, phoneMapPoiQueryOutcome(enabledOnly, true))

                val empty =
                    repository.queryViewport(
                        viewport.copy(minLat = 47.0, maxLat = 48.0),
                        180,
                        PhoneMapPoiViewportFilter(setOf(healthy.name)),
                    )
                assertTrue(empty.pois.isEmpty())
                assertEquals(0, empty.failedSources)
                assertEquals(PhoneMapPoiQueryDiagnosticOutcome.COMPLETED, phoneMapPoiQueryOutcome(empty, true))
            } finally {
                directory.deleteRecursively()
            }
        }

    @Test
    fun aSecondFullReadReusesUnchangedFilesAndRereadsAChangedOne() =
        runBlocking {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val directory = Files.createTempDirectory(context.cacheDir.toPath(), "phone-poi-reuse").toFile()
            try {
                repeat(FILES) { index -> writeRegion(directory.resolve("region-$index.poi"), index, CATEGORIES) }
                val repository = PhoneMapPoiRepository({ directory }, PhoneMapPoiFileContentsCache())
                val hidden = mapOf("region-0.poi" to setOf(1))

                val firstStarted = System.nanoTime()
                val first = repository.sources(setOf("region-1.poi"), hidden)
                val firstMs = phoneMapPoiElapsedMs(firstStarted)
                val secondStarted = System.nanoTime()
                val second = repository.sources(setOf("region-1.poi"), hidden)
                val secondMs = phoneMapPoiElapsedMs(secondStarted)
                Log.i(TAG, "files=$FILES first_read_ms=$firstMs second_read_ms=$secondMs")

                assertEquals(first, second)
                assertEquals(CATEGORIES, second.first().categories.size)
                assertEquals(setOf(1), second.first().disabledCategoryIds)
                assertEquals(false, second[1].isEnabled)
                assertTrue("second read $secondMs ms, first $firstMs ms", secondMs < firstMs)

                // Choices still apply to reused files, and a changed file is read again.
                val shown = repository.sources(emptySet(), emptyMap())
                assertEquals(true, shown[1].isEnabled)
                assertEquals(emptySet<Int>(), shown.first().disabledCategoryIds)
                writeRegion(directory.resolve("region-2.poi"), 2, CATEGORIES + 1)
                val changed = repository.sources(emptySet(), emptyMap())
                assertNotEquals(second[2].categories, changed[2].categories)
                assertEquals(CATEGORIES + 1, changed[2].categories.size)
                assertEquals(second[3].categories, changed[3].categories)
            } finally {
                directory.deleteRecursively()
            }
        }

    @Test
    fun aCancelledSignalStopsTheViewportRead() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = Files.createTempDirectory(context.cacheDir.toPath(), "phone-poi-cancel").toFile()
        try {
            val file = directory.resolve("region-0.poi")
            writeRegion(file, 0, CATEGORIES)
            val viewport = PoiSqliteViewport(minLat = 44.0, maxLat = 46.0, minLon = 5.0, maxLon = 7.0)
            assertEquals(20, readPoiSqliteViewport(file, viewport, limit = 20).size)

            val cancellation = CancellationSignal().apply { cancel() }
            val read = runCatching { readPoiSqliteViewport(file, viewport, 20, cancellation = cancellation) }
            assertTrue(read.exceptionOrNull() is OperationCanceledException)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun cancellingTheQueryCoroutineCancelsItsSqliteSignal() =
        runBlocking {
            val started = CountDownLatch(1)
            val query =
                launch(Dispatchers.IO) {
                    withSqliteCancellation { cancellation ->
                        started.countDown()
                        // Stands in for a long SQLite read, which the signal interrupts the same way.
                        while (!cancellation.isCanceled) Thread.sleep(POLL_MS)
                        cancellation.throwIfCanceled()
                    }
                }
            assertTrue(started.await(WAIT_SECONDS, TimeUnit.SECONDS))
            query.cancel()
            withTimeout(STOP_TIMEOUT_MS) { query.join() }
            assertTrue(query.isCancelled)
        }

    private fun writeRegion(
        file: java.io.File,
        region: Int,
        categories: Int,
    ) {
        val points =
            (0 until POINTS).map { index ->
                PoiSqlitePoint(
                    sourceId = index.toLong() + 1,
                    lat = 45.0 + region * 0.1 + index * 0.0001,
                    lon = 6.0 + index * 0.0001,
                    categoryName = "Category ${index % categories}",
                    tags = mapOf("name" to "Point $index"),
                )
            }
        PoiSqliteCodec.write(file, points, PoiSqliteWriteOptions(comment = "fixture", writer = "test"))
    }

    private companion object {
        const val TAG = "PhoneMapPoiReuse"
        const val FILES = 10
        const val CATEGORIES = 40
        const val POINTS = 2_000
        const val POLL_MS = 5L
        const val WAIT_SECONDS = 5L
        const val STOP_TIMEOUT_MS = 2_000L
    }
}
