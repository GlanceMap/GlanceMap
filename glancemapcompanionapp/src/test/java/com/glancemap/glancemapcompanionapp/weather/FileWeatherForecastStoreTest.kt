package com.glancemap.glancemapcompanionapp.weather

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileWeatherForecastStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun historySurvivesStoreRecreationAndListsSnapshotsNewestFirst() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherForecastStore { directory }
            val first = forecast("First place", 48.0, 1_000L)
            val other = forecast("Other place", 49.0, 2_000L)
            val latest = first.copy(fetchedAtEpochMillis = 3_000L)
            store.record(first)
            store.record(latest)
            store.record(other)

            val reopened = FileWeatherForecastStore { directory }
            assertEquals(listOf(latest, other, first), reopened.history())
            assertEquals(listOf(latest, first), reopened.history(first.location))
        }

    @Test
    fun clearDeletesEveryLocationAndTheStoreKeepsWorking() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherForecastStore { directory }
            store.record(forecast("First place", 48.0, 1_000L))
            store.record(forecast("Other place", 49.0, 2_000L))

            File(directory, "snapshots-v2.json").writeText("""{"a":[]}""")
            File(directory, "map_1000.json").writeText("{}")
            store.clear()
            store.clear()

            assertEquals(emptyList<String>(), directory.listFiles().orEmpty().map(File::getName))

            assertEquals(emptyList<WeatherForecast>(), FileWeatherForecastStore { directory }.history())
            val next = forecast("Next place", 47.0, 3_000L)
            store.record(next)
            assertEquals(listOf(next), store.history())
        }

    @Test
    fun readsPreviousMinifiedSnapshotsAlongsideUnreadableEntries() =
        runBlocking {
            val directory = folder.newFolder()
            File(directory, "snapshots-v2.json").writeText(
                """
                {"a":[null,{},{"a":{"latitude":48.0,"longitude":2.0,"label":"Park"},"b":1000,"c":{"a":12.0},
                "d":{"a":60.0,"h":"2026-11-23T09:00"},"e":[{"h":"2026-11-23T09:00","i":10.0}],
                "f":[{"a":"2026-11-23","c":2.0}],"timeZoneId":"Europe/Paris"}]}
                """.trimIndent(),
            )

            val snapshot = FileWeatherForecastStore { directory }.history().single()
            assertEquals("Park", snapshot.location.label)
            assertEquals(1_000L, snapshot.fetchedAtEpochMillis)
            assertEquals(12.0, snapshot.current.temperatureCelsius)
            assertEquals(60.0, snapshot.nextHour?.precipitationProbabilityPercent)
            assertEquals(10.0, snapshot.hourly.single().temperatureCelsius)
            assertEquals("2026-11-23", snapshot.daily.single().date)
            assertEquals("Europe/Paris", snapshot.timeZoneId)
        }

    @Test
    fun aSnapshotFileRewrittenOutsideTheStoreIsReadAgain() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherForecastStore { directory }
            store.record(forecast("First place", 48.0, 1_000L))
            assertEquals(listOf("First place"), store.history().map { it.location.label })

            // Another copy of the file replaces it, for example after a storage move.
            val file = directory.listFiles().orEmpty().single()
            file.writeText(file.readText().replace("First place", "Moved in place"))

            assertEquals(listOf("Moved in place"), store.history().map { it.location.label })
        }

    @Test
    fun eachSnapshotIsItsOwnFileAndRecordingRewritesNoOtherFile() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherForecastStore { directory }
            store.record(forecast("First place", 48.0, 1_000L))
            val firstFile = directory.listFiles().orEmpty().single()
            firstFile.setLastModified(0L)

            store.record(forecast("Other place", -49.5, 2_000L))

            assertEquals(
                listOf("forecast_-49500_2000_n_2000.json", "forecast_48000_2000_n_1000.json"),
                directory
                    .listFiles()
                    .orEmpty()
                    .map(File::getName)
                    .sorted(),
            )
            assertEquals(0L, firstFile.lastModified())
        }

    @Test
    fun theSingleFileHistoryIsSplitIntoSnapshotFilesAndRemoved() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherForecastStore { directory }
            store.record(forecast("Recorded place", 47.0, 3_000L))
            File(directory, "snapshots-v2.json").writeText(
                """{"a":[{"a":{"latitude":46.0,"longitude":2.0,"label":"Moved in"},"b":5000,"c":{"a":3.0},""" +
                    """"e":[],"f":[]},{"a":{"latitude":46.0,"longitude":2.0,"label":"Moved in"},"b":4000,""" +
                    """"c":{"a":2.0},"e":[],"f":[]}]}""",
            )
            File(directory, "snapshots-v2.json.tmp").writeText("partial")

            assertEquals(listOf(5_000L, 4_000L, 3_000L), store.history().map { it.fetchedAtEpochMillis })
            assertEquals(
                listOf(
                    "forecast_46000_2000_n_4000.json",
                    "forecast_46000_2000_n_5000.json",
                    "forecast_47000_2000_n_3000.json",
                ),
                directory
                    .listFiles()
                    .orEmpty()
                    .map(File::getName)
                    .sorted(),
            )
        }

    @Test
    fun aDamagedSingleFileHistoryIsDropped() =
        runBlocking {
            val directory = folder.newFolder()
            File(directory, "snapshots-v2.json").writeText("{not json")

            val store = FileWeatherForecastStore { directory }
            assertEquals(emptyList<WeatherForecast>(), store.history())
            assertEquals(emptyList<String>(), directory.listFiles().orEmpty().map(File::getName))
        }

    @Test
    fun anUnreadableSnapshotFileIsSkippedAndOtherFilesAreIgnored() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherForecastStore { directory }
            val kept = forecast("First place", 48.0, 1_000L)
            store.record(kept)
            File(directory, "forecast_48000_2000_n_2000.json").writeText("{}")
            File(directory, "notes.txt").writeText("not a forecast")

            assertEquals(kept, store.latest(kept.location))
            assertEquals(listOf(kept), store.history())
        }

    @Test
    fun keepsTwelveSnapshotsPerPlaceAndNinetySixOverall() =
        runBlocking {
            val directory = folder.newFolder()
            val store = FileWeatherForecastStore { directory }
            (1..13).forEach { index -> store.record(forecast("Home", 48.0, index * 1_000L)) }
            assertEquals((13 downTo 2).map { it * 1_000L }, store.history().map { it.fetchedAtEpochMillis })

            (1..90).forEach { index -> store.record(forecast("Place $index", 10.0 + index * 0.5, 100_000L + index)) }

            val history = store.history()
            assertEquals(96, history.size)
            val home = history.filter { it.location.label == "Home" }
            assertEquals((13 downTo 8).map { it * 1_000L }, home.map { it.fetchedAtEpochMillis })
            assertEquals(96, directory.listFiles().orEmpty().size)
        }

    @Test
    fun aMovedWeatherDirectoryIsFollowed() =
        runBlocking {
            val first = folder.newFolder()
            val second = folder.newFolder()
            var directory = first
            val store = FileWeatherForecastStore { directory }
            store.record(forecast("First place", 48.0, 1_000L))

            directory = second
            assertEquals(emptyList<WeatherForecast>(), store.history())
            store.record(forecast("Second place", 49.0, 2_000L))

            assertEquals(listOf("Second place"), store.history().map { it.location.label })
            assertEquals(listOf("First place"), FileWeatherForecastStore { first }.history().map { it.location.label })
        }

    private fun forecast(
        label: String,
        latitude: Double,
        fetchedAtEpochMillis: Long,
    ) = WeatherForecast(
        location = WeatherForecastLocation(latitude, 2.0, null, label),
        fetchedAtEpochMillis = fetchedAtEpochMillis,
        current = WeatherCurrentConditions(12.0, null, null, null, null),
        nextHour = null,
    )
}
