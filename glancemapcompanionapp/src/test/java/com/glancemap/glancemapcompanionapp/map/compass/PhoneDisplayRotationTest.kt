package com.glancemap.glancemapcompanionapp.map.compass

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneDisplayRotationTest {
    private var shown = 0
    private var reads = 0
    private var onChanged: (() -> Unit)? = null
    private val rotation =
        PhoneDisplayRotation(
            read = {
                reads += 1
                shown
            },
            setListening = { onChanged = it },
        )

    @Test
    fun manySamplesReadTheRotationOnce() {
        rotation.start()
        repeat(50) { assertEquals(0, rotation.current) }
        assertEquals(1, reads)
    }

    @Test
    fun aTurnedDisplayIsReadAgain() {
        rotation.start()
        assertEquals(0, rotation.current)
        shown = 3
        onChanged?.invoke()
        assertEquals(3, rotation.current)
        assertEquals(3, rotation.current)
        assertEquals(2, reads)
    }

    @Test
    fun aTurnWhileStoppedIsNotMissed() {
        rotation.start()
        assertEquals(0, rotation.current)
        rotation.stop()
        assertNull(onChanged)
        shown = 1
        assertEquals(1, rotation.current)
        shown = 2
        rotation.start()
        assertEquals(2, rotation.current)
    }
}
