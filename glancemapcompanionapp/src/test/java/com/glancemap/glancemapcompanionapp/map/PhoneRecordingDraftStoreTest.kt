package com.glancemap.glancemapcompanionapp.map

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.recording.RecordingPoint
import com.glancemap.trailcore.recording.RecordingPointSmoothingOptions
import com.glancemap.trailcore.recording.RecordingSettings
import com.glancemap.trailcore.recording.appendCanonicalRecordingPoint
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneRecordingDraftStoreTest {
    @get:Rule val folder = TemporaryFolder()

    @Test
    fun changedTailRestoresWithoutRewritingCompletedPointChunks() {
        val directory = folder.newFolder()
        val store = PhoneRecordingDraftStore(directory)
        val points = (0 until 600).map { RecordingPoint(GeoPoint(0.0, 0.0), null, it.toLong(), null, null) }
        val first = draft(points)
        store.save(first)
        val chunks = File(directory, "phone-rec-draft-points")
        assertEquals(3, chunks.listFiles()!!.size)
        val next = first.copy(points = points + RecordingPoint(GeoPoint(0.0, 0.0), null, 600L, null, null))
        store.save(next)
        assertEquals(next, PhoneRecordingDraftStore(directory).load())
        assertEquals(4, chunks.listFiles()!!.size)
    }

    @Test
    fun restoresLegacyDraftAndIgnoresUncommittedChunk() {
        val directory = folder.newFolder()
        val original = draft(listOf(RecordingPoint(GeoPoint(1.0, 2.0), null, 1L, null, null)))
        File(directory, "phone-rec-draft.json").writeText(Gson().toJson(original))
        val store = PhoneRecordingDraftStore(directory)
        assertEquals(original, store.load())
        store.save(original)
        File(directory, "phone-rec-draft-points").resolve("interrupted.tmp").writeText("incomplete")
        assertEquals(original, PhoneRecordingDraftStore(directory).load())
        store.clear()
        assertNull(PhoneRecordingDraftStore(directory).load())
    }

    @Test
    fun corruptCommittedIndexIsNotOverwritten() {
        val directory = folder.newFolder()
        val index = File(directory, "phone-rec-draft-index.json")
        index.writeText("{broken")
        val result = runCatching { PhoneRecordingDraftStore(directory).save(draft(emptyList())) }
        assertEquals(true, result.isFailure)
        assertEquals("{broken", index.readText())
    }

    @Test
    fun failedIndexReplacementLeavesPreviousDraftRecoverable() {
        val directory = folder.newFolder()
        val store = PhoneRecordingDraftStore(directory)
        val original = draft(listOf(RecordingPoint(GeoPoint(1.0, 2.0), null, 1L, null, null)))
        store.save(original)
        val index = File(directory, "phone-rec-draft-index.json")
        val oldIndex = index.readBytes()
        check(index.delete())
        check(index.mkdir())
        val changed = original.copy(points = original.points + original.points.single().copy(timeMillis = 2L))
        assertEquals(true, runCatching { store.save(changed) }.isFailure)
        check(index.delete())
        index.writeBytes(oldIndex)
        assertEquals(original, PhoneRecordingDraftStore(directory).load())
    }

    @Test
    fun missingCommittedChunkDoesNotReplaceTheIndex() {
        val directory = folder.newFolder()
        val store = PhoneRecordingDraftStore(directory)
        store.save(draft(listOf(RecordingPoint(GeoPoint(1.0, 2.0), null, 1L, null, null))))
        val index = File(directory, "phone-rec-draft-index.json")
        val before = index.readText()
        File(directory, "phone-rec-draft-points").listFiles()!!.single().delete()
        assertEquals(true, runCatching { PhoneRecordingDraftStore(directory).load() }.isFailure)
        assertEquals(before, index.readText())
    }

    @Test
    fun truncatedButValidChunkIsRejected() {
        val directory = folder.newFolder()
        val store = PhoneRecordingDraftStore(directory)
        store.save(draft(listOf(RecordingPoint(GeoPoint(1.0, 2.0), null, 1L, null, null))))
        File(directory, "phone-rec-draft-points").listFiles()!!.single().writeText("[]")
        assertEquals(true, runCatching { PhoneRecordingDraftStore(directory).load() }.isFailure)
    }

    @Test
    fun restoresTheSharedImmutablePointRepresentation() {
        val options =
            RecordingPointSmoothingOptions(
                mode = RecordingSettings.RECORDING_TRACK_SMOOTHING_OFF,
                activityProfile = RecordingSettings.ACTIVITY_PROFILE_HIKE,
                sampleIntervalSeconds = 3,
            )
        val point = RecordingPoint(GeoPoint(1.0, 2.0), null, 1L, null, null)
        val points = appendCanonicalRecordingPoint(emptyList(), point, options).points
        val directory = folder.newFolder()
        PhoneRecordingDraftStore(directory).save(draft(points))
        assertEquals(points, PhoneRecordingDraftStore(directory).load()!!.points)
    }

    private fun draft(points: List<RecordingPoint>) =
        PhoneRecordingDraft(
            startedAtMillis = 1L,
            pausedAtMillis = null,
            accumulatedPausedMillis = 0L,
            paused = false,
            autoPaused = false,
            points = points,
            lastAcceptedElapsedRealtimeMillis = null,
            distanceMeters = 100.0,
            settings = PhoneRecordingSettings(),
        )
}
