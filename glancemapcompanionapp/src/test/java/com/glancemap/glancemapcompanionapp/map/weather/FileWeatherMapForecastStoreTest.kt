package com.glancemap.glancemapcompanionapp.map.weather

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileWeatherMapForecastStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val area = WeatherMapArea(47.02, 11.02, 47.04, 11.04)

    @Test
    fun aSavedForecastComesBackUnchanged() =
        runBlocking {
            val directory = folder.newFolder()
            val saved = testForecast { frame, row, column -> if (row > frame) rain(column + 0.25) else snow(1.5) }
            FileWeatherMapForecastStore { directory }.save(saved)

            val read = requireNotNull(FileWeatherMapForecastStore { directory }.newest(area, START, END))

            assertEquals(saved.identity, read.identity)
            repeat(saved.frameCount) { frame ->
                repeat(saved.grid.size) { index ->
                    assertEquals(saved.rate(frame, index), read.rate(frame, index), 0.005f)
                    assertEquals(saved.kind(frame, index), read.kind(frame, index))
                }
            }
        }

    @Test
    fun theNewestForecastThatCoversTheWholeTimeWinsOverAPartialOne() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherMapForecastStore { directory }
            store.save(dry(fetchedAt = 1L, frames = 4))
            store.save(dry(fetchedAt = 2L, frames = 4))
            store.save(dry(fetchedAt = 3L, frames = 2))

            assertEquals(2L, store.newest(area, START, END)?.fetchedAtEpochMillis)
            assertEquals(3L, store.newest(area, START, END + 10_000)?.fetchedAtEpochMillis)
            assertNull(store.newest(area.copy(north = 49.0), START, END))
            assertNull(store.newest(area, END, END + 900))
        }

    @Test
    fun aDamagedFileIsSkippedAndOldOnesAreDeleted() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherMapForecastStore { directory }
            repeat(15) { store.save(dry(fetchedAt = it + 1L, frames = 4)) }
            File(directory, "map_99.json").writeText("""{"format":1""")
            File(directory, "forecast_1_2_n_3.json").writeText("{}")

            assertEquals(15L, store.newest(area, START, END)?.fetchedAtEpochMillis)
            assertEquals(14, directory.listFiles().orEmpty().size)
        }

    private fun dry(
        fetchedAt: Long,
        frames: Int,
    ) = testForecast(frames = frames, fetchedAtEpochMillis = fetchedAt) { _, _, _ -> WeatherMapCondition.DRY }

    private companion object {
        const val START = TEST_START_SECONDS
        const val END = TEST_START_SECONDS + 3_600
    }
}
