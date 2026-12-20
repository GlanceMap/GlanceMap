package com.glancemap.glancemapcompanionapp.routes

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class StoredRecordingUpdatesTest {
    @After
    fun removeListener() = StoredRecordingUpdates.setListener(null)

    @Test
    fun aListenerThatFailsDoesNotReachTheSave() {
        StoredRecordingUpdates.notifyStored("no listener", fromWatch = false)
        val heard = mutableListOf<Pair<String, Boolean>>()
        StoredRecordingUpdates.setListener { id, fromWatch ->
            heard += id to fromWatch
            error("Health Connect is broken")
        }
        StoredRecordingUpdates.notifyStored("recording", fromWatch = true)
        assertEquals(listOf("recording" to true), heard)
    }
}
