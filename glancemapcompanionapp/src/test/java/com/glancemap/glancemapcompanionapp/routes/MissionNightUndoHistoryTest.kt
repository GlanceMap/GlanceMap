package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MissionNightUndoHistoryTest {
    @Test
    fun undoWalksBackThroughEveryMoveNewestFirst() {
        val history = MissionNightUndoHistory()
        history.record(MissionNightUndo("day-1", 10_000.0))
        history.record(MissionNightUndo("day-2", 25_000.0))
        history.record(MissionNightUndo("day-1", 12_000.0))

        assertEquals(12_000.0, history.pop()?.previousGpxEndMeters)
        assertEquals("day-2", history.pop()?.dayId)
        assertEquals(10_000.0, history.last?.previousGpxEndMeters)
        assertEquals(10_000.0, history.pop()?.previousGpxEndMeters)
        assertNull(history.last)
        assertNull(history.pop())
    }

    @Test
    fun theOldestMoveIsDroppedPastTheLimitAndClearEmptiesIt() {
        val history = MissionNightUndoHistory(limit = 2)
        history.record(MissionNightUndo("day-1", 1.0))
        history.record(MissionNightUndo("day-2", 2.0))
        history.record(MissionNightUndo("day-3", 3.0))

        assertEquals("day-3", history.pop()?.dayId)
        assertEquals("day-2", history.pop()?.dayId)
        assertNull(history.pop())

        history.record(MissionNightUndo("day-4", 4.0))
        history.clear()
        assertNull(history.last)
    }

    @Test
    fun theHistoryStaysForTheSameKeyAndClearsWhenItChanges() {
        val history = MissionNightUndoHistory()
        history.record(MissionNightUndo("day-1", 1.0))
        history.keepFor("trip" to 0)
        history.keepFor("trip" to 0)
        assertEquals("day-1", history.last?.dayId)

        history.keepFor("trip" to 1)
        assertNull(history.last)
    }
}
