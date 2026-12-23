package com.glancemap.glancemapcompanionapp.map.recording

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.recording.RecordingPoint
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class PhoneRecordingDraftRecoveryTest {
    @get:Rule val folder = TemporaryFolder()

    private val index get() = File(folder.root, "phone-rec-draft-index.json")
    private val chunks get() = File(folder.root, "phone-rec-draft-points")
    private val kept get() = File(folder.root, "phone-rec-draft-unreadable")

    @Test
    fun readableDraftIsFoundAndLeftInPlace() {
        val saved = draft(pointCount = 2)
        PhoneRecordingDraftStore(folder.root).save(saved)

        assertEquals(PhoneRecordingSavedDraft.Found(saved), load(setAsideUnreadable = true))
        assertTrue(index.isFile)
        assertFalse(kept.exists())
    }

    @Test
    fun restoreReportsAnUnreadableDraftWithoutTouchingIt() {
        index.writeText("{broken")

        assertEquals(PhoneRecordingSavedDraft.Unreadable, load(setAsideUnreadable = false))
        assertEquals("{broken", index.readText())
        assertFalse(kept.exists())
    }

    @Test
    fun startingANewRecordingKeepsTheUnreadableDraftAsideAndCanSave() {
        val store = PhoneRecordingDraftStore(folder.root)
        store.save(draft(pointCount = 300))
        val chunkNames = chunks.list()!!.toSet()
        index.writeText("")
        val service = PhoneRecordingDraftStore(folder.root)

        assertEquals(PhoneRecordingSavedDraft.None, load(setAsideUnreadable = true, store = service))
        assertEquals(chunkNames, File(kept, chunks.name).list()!!.toSet())

        val next = draft(pointCount = 1)
        service.save(next)
        assertEquals(PhoneRecordingSavedDraft.Found(next), load(setAsideUnreadable = false))
        assertEquals(chunkNames, File(kept, chunks.name).list()!!.toSet())
    }

    @Test
    fun anOlderSingleFileDraftDoesNotComeBackAfterItsIndexIsSetAside() {
        File(folder.root, "phone-rec-draft.json").writeText("{}")
        index.writeText("{broken")

        assertEquals(PhoneRecordingSavedDraft.None, load(setAsideUnreadable = true))
        assertNull(PhoneRecordingDraftStore(folder.root).load())
    }

    @Test
    fun onlyTheLatestUnreadableDraftIsKept() {
        index.writeText("first")
        load(setAsideUnreadable = true)
        index.writeText("second")

        assertEquals(PhoneRecordingSavedDraft.None, load(setAsideUnreadable = true))
        assertEquals("second", File(kept, index.name).readText())
    }

    @Test
    fun draftWithoutPointsIsCleared() {
        PhoneRecordingDraftStore(folder.root).save(draft(pointCount = 0))

        assertEquals(PhoneRecordingSavedDraft.None, load(setAsideUnreadable = false))
        assertFalse(index.exists())
    }

    private fun load(
        setAsideUnreadable: Boolean,
        store: PhoneRecordingDraftStore = PhoneRecordingDraftStore(folder.root),
    ): PhoneRecordingSavedDraft {
        val recovery = PhoneRecordingDraftRecovery({ store }, Mutex(), log = {})
        return runBlocking { recovery.load(setAsideUnreadable) }
    }

    private fun draft(pointCount: Int) =
        PhoneRecordingDraft(
            startedAtMillis = 1L,
            pausedAtMillis = null,
            accumulatedPausedMillis = 0L,
            paused = false,
            autoPaused = false,
            points =
                (0 until pointCount).map { RecordingPoint(GeoPoint(0.0, 0.0), null, it.toLong(), null, null) },
            lastAcceptedElapsedRealtimeMillis = null,
            distanceMeters = 0.0,
            settings = PhoneRecordingSettings(),
        )
}
