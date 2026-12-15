package com.glancemap.glancemapcompanionapp.livetracking

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class LiveTrackingPositionJournalTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun migratesLegacyRecordsAndPreservesMalformedEntriesAcrossAcknowledgements() {
        val legacy =
            JsonArray()
                .apply {
                    add(JsonObject().apply { addProperty("unrecognized", "placeholder") })
                    add(point(2).toStoredJson())
                    add(point(1).toStoredJson())
                }.toString()
        val file = File(folder.root, "queue")
        val queue = LiveTrackingPositionJournal(file) { legacy }
        assertEquals(listOf(point(1), point(2)), queue.load())
        queue.acknowledge(point(1))
        val restored = LiveTrackingPositionJournal(file) { "[]" }
        assertEquals(listOf(point(2)), restored.load())
        assertEquals(3, restored.enqueue(point(3)))
        assertEquals(2, restored.acknowledge(point(2)))
    }

    @Test
    fun replacesSameFixAndIgnoresIncompleteFinalWrite() {
        val file = File(folder.root, "queue")
        val first = point(1).copy(pointId = "old")
        val replacement = first.copy(pointId = "new")
        LiveTrackingPositionJournal(file) { "[]" }.apply {
            enqueue(first)
            enqueue(replacement)
        }
        file.appendText("{incomplete")
        val restored = LiveTrackingPositionJournal(file) { "[]" }
        assertEquals(listOf(replacement), restored.load())
        restored.acknowledge(first)
        assertTrue(LiveTrackingPositionJournal(file) { "[]" }.load().isEmpty())
    }

    @Test
    fun unreadableLegacyQueueIsNeverReplaced() {
        val file = File(folder.root, "queue")
        val queue = LiveTrackingPositionJournal(file) { "invalid json" }
        assertTrue(runCatching { queue.enqueue(point(1)) }.isFailure)
        assertTrue(!file.exists())
    }

    @Test
    fun unreadableJournalHeaderIsPreserved() {
        val file = File(folder.root, "queue").apply { writeText("{incomplete") }
        assertTrue(runCatching { LiveTrackingPositionJournal(file) { "[]" }.load() }.isFailure)
        assertEquals("{incomplete", file.readText())
    }

    @Test
    fun invalidNewRecordIsRetainedWithoutBlockingPreviouslyValidPositions() {
        val file = File(folder.root, "queue")
        val queue = LiveTrackingPositionJournal(file) { "[]" }
        queue.enqueue(point(1))
        queue.enqueue(point(2).copy(epochMilliseconds = 0L))
        val restored = LiveTrackingPositionJournal(file) { "[]" }
        assertEquals(listOf(point(1)), restored.load())
        assertEquals(2, restored.acknowledge(point(9)))
    }

    @Test
    fun invalidReplacementStillReplacesItsPreviousCycleOnRecovery() {
        val file = File(folder.root, "queue")
        val queue = LiveTrackingPositionJournal(file) { "[]" }
        queue.enqueue(point(1).copy(pointId = "cycle"))
        queue.enqueue(point(2).copy(pointId = "cycle", epochMilliseconds = 0L))
        val restored = LiveTrackingPositionJournal(file) { "[]" }
        assertTrue(restored.load().isEmpty())
        assertEquals(1, restored.acknowledge(point(9)))
    }

    @Test
    fun replaySelectionSkipsActiveCyclesInChronologicalOrder() {
        val queue = LiveTrackingPositionJournal(File(folder.root, "queue")) { "[]" }
        queue.enqueue(point(3))
        queue.enqueue(point(1).copy(pointId = "active"))
        queue.enqueue(point(2))
        assertEquals(point(2), queue.firstMatching { it.pointId != "active" })
        assertEquals(3, queue.validCount())
    }

    @Test
    fun completedOnlineUpdatesDoNotLeaveAnEverGrowingJournal() {
        val file = File(folder.root, "queue")
        val queue = LiveTrackingPositionJournal(file) { "[]" }
        repeat(300) { index ->
            val update = point(index.toLong())
            queue.enqueue(update)
            queue.acknowledge(update)
        }
        assertTrue(file.length() < 50_000L)
        assertTrue(LiveTrackingPositionJournal(file) { "[]" }.load().isEmpty())
    }

    @Test
    fun journalMatchesLegacyQueueForOutOfOrderDuplicatesAndFailures() {
        val malformed = JsonObject().apply { addProperty("unrecognized", "placeholder") }
        var legacy =
            JsonArray()
                .apply {
                    add(malformed)
                    add(point(5).toStoredJson())
                }.toString()
        val initial = legacy
        val reference =
            LiveTrackingQueuePersistence("position_queue", read = { legacy }, write = {
                legacy = it
                true
            })
        val file = File(folder.root, "queue")
        var journal = LiveTrackingPositionJournal(file) { initial }
        val operations = listOf(point(3), point(1).copy(pointId = "cycle"), point(2), point(1).copy(pointId = "next"))
        operations.forEachIndexed { index, update ->
            assertEquals(reference.enqueue(update), journal.enqueue(update))
            assertEquals(reference.load(), journal.load())
            if (index == 1) journal = LiveTrackingPositionJournal(file) { initial }
        }
        reference.markTransmissionFailed(point(3))
        journal.markTransmissionFailed(point(3))
        assertEquals(reference.load(), journal.load())
        val originalCycle = point(1).copy(pointId = "cycle")
        assertEquals(reference.acknowledge(originalCycle), journal.acknowledge(originalCycle))
        assertEquals(reference.load(), LiveTrackingPositionJournal(file) { initial }.load())
    }

    private fun point(offset: Long) =
        ArkluzLocationUpdate(
            trackingUrl = "https://example.invalid/trk",
            latitude = 1.0,
            longitude = 2.0,
            altitudeMeters = null,
            speedMetersPerSecond = null,
            accuracyMeters = 10f,
            epochMilliseconds = 1_790_000_000_000L + offset,
            batteryPercent = 80,
            gsmSignalPercent = 100,
            group = "placeholder",
            participantPassword = "placeholder",
            userName = "placeholder",
            notificationEmails = "",
            alertEmails = "",
            stuckAlarmMinutes = "",
            start = false,
            stop = false,
        )
}
