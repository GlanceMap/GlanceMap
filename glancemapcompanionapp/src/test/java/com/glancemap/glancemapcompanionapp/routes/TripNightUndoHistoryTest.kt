package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TripNightUndoHistoryTest {
    @Test
    fun undoWalksBackThroughEveryMoveNewestFirst() {
        val history = TripNightUndoHistory()
        history.record(TripNightUndo("day-1", 10_000.0))
        history.record(TripNightUndo("day-2", 25_000.0))
        history.record(TripNightUndo("day-1", 12_000.0))

        assertEquals(12_000.0, history.pop()?.previousGpxEndMeters)
        assertEquals("day-2", history.pop()?.dayId)
        assertEquals(10_000.0, history.last?.previousGpxEndMeters)
        assertEquals(10_000.0, history.pop()?.previousGpxEndMeters)
        assertNull(history.last)
        assertNull(history.pop())
    }

    @Test
    fun theOldestMoveIsDroppedPastTheLimitAndClearEmptiesIt() {
        val history = TripNightUndoHistory(limit = 2)
        history.record(TripNightUndo("day-1", 1.0))
        history.record(TripNightUndo("day-2", 2.0))
        history.record(TripNightUndo("day-3", 3.0))

        assertEquals("day-3", history.pop()?.dayId)
        assertEquals("day-2", history.pop()?.dayId)
        assertNull(history.pop())

        history.record(TripNightUndo("day-4", 4.0))
        history.clear()
        assertNull(history.last)
    }

    @Test
    fun theHistoryStaysForTheSameKeyAndClearsWhenItChanges() {
        val history = TripNightUndoHistory()
        history.record(TripNightUndo("day-1", 1.0))
        history.keepFor("trip" to 0)
        history.keepFor("trip" to 0)
        assertEquals("day-1", history.last?.dayId)

        history.keepFor("trip" to 1)
        assertNull(history.last)
    }
}
