package com.glancemap.glancemapcompanionapp.routes

import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageFile
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorageLocation
import com.glancemap.glancemapcompanionapp.map.storage.reconcilePhoneOfflineMutableData
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.io.path.createTempDirectory

class TripStorageTest {
    @Test
    fun `storage migration preserves draft trips without any GPX`() {
        withFiles { source, target ->
            val trip = Trip("trip", "Draft trip")
            val day = TripPlanDay("day", 1, tripId = trip.id, isRestDay = true)
            val sourceIndex =
                TripPlanRepository.TripPlanIndex(
                    days = listOf(day),
                    trips = listOf(trip),
                    selectedTripId = trip.id,
                )
            val sourceRecord = record(source, sourceIndex)
            val targetRecord = record(target, TripPlanRepository.TripPlanIndex())
            val result =
                reconcilePhoneOfflineMutableData(
                    listOf(sourceRecord),
                    listOf(targetRecord),
                    PhoneOfflineStorageLocation.INTERNAL,
                    PhoneOfflineStorageLocation.EXTERNAL,
                    "test",
                )
            assertTrue(result.tripActiveSourceChosen)
            val active = result.files.first { it.relativePath == "trip-plan/trip-plan.json" }
            assertEquals(sourceRecord.file, active.source?.file)
        }
    }

    @Test
    fun `different inactive trips are retained as migration conflicts`() {
        withFiles { source, target ->
            val first = Trip("first", "Active")
            val second = Trip("second", "Source inactive notes", notes = "Keep source")
            val index =
                TripPlanRepository.TripPlanIndex(
                    trips = listOf(first, second),
                    selectedTripId = first.id,
                )
            val sourceRecord = record(source, index)
            val targetRecord =
                record(
                    target,
                    index.copy(trips = listOf(first, second.copy(notes = "Keep target"))),
                )
            val result =
                reconcilePhoneOfflineMutableData(
                    listOf(sourceRecord),
                    listOf(targetRecord),
                    PhoneOfflineStorageLocation.INTERNAL,
                    PhoneOfflineStorageLocation.EXTERNAL,
                    "test",
                )
            assertFalse(result.tripIdentical)
            assertTrue(result.tripConflictPreserved)
            assertTrue(
                result.files.any {
                    it.relativePath.contains("migration-conflicts/trip-plan/") &&
                        it.source?.file == targetRecord.file
                },
            )
        }
    }

    private fun record(
        directory: File,
        index: TripPlanRepository.TripPlanIndex,
    ): PhoneOfflineStorageFile {
        val file = File(directory, "trip-plan.json")
        file.writeText(Gson().toJson(index))
        return PhoneOfflineStorageFile(
            "trip-plan/trip-plan.json",
            file,
            file.length(),
            file.readText().hashCode().toString(),
        )
    }

    private fun withFiles(block: (File, File) -> Unit) {
        val root = createTempDirectory("trip-storage").toFile()
        try {
            val source = File(root, "source").apply { mkdirs() }
            val target = File(root, "target").apply { mkdirs() }
            block(source, target)
        } finally {
            root.deleteRecursively()
        }
    }
}
