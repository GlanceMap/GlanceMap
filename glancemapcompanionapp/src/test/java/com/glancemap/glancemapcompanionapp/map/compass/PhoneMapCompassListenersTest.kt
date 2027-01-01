package com.glancemap.glancemapcompanionapp.map.compass

import org.junit.Assert.assertEquals
import org.junit.Test
import org.maplibre.android.location.CompassListener

class PhoneMapCompassListenersTest {
    private val listeners = PhoneMapCompassListeners()

    @Test
    fun smallTurnsReachTheMapOnlyOnceTheyAddUp() {
        val map = RecordingListener().also(listeners::add)
        for (heading in listOf(90f, 90.25f, 90.5f, 90.75f)) listeners.notify(state(heading))
        assertEquals(listOf(90f, 90.75f), map.headings)
        assertEquals("accuracy is passed on each time", 4, map.accuracies)
    }

    @Test
    fun aMapShownAgainGetsTheHeadingAtOnce() {
        val map = RecordingListener().also(listeners::add)
        listeners.notify(state(90f))
        listeners.pause(true, state(90f))
        listeners.notify(state(180f))
        listeners.pause(false, state(90.25f))
        assertEquals(listOf(90f, 90.25f), map.headings)
    }

    @Test
    fun aNewListenerGetsTheNextHeadingHoweverSmallTheTurn() {
        listeners.add(RecordingListener())
        listeners.notify(state(90f))
        val second = RecordingListener().also(listeners::add)
        listeners.notify(state(90.25f))
        assertEquals(listOf(90.25f), second.headings)
    }

    private fun state(heading: Float) =
        phoneCompassStateForSample(
            pipeline = PhoneCompassPipeline.ROTATION_VECTOR,
            headingDegrees = heading,
            accuracy = 3,
            hasSample = true,
        )

    private class RecordingListener : CompassListener {
        val headings = mutableListOf<Float>()
        var accuracies = 0

        override fun onCompassChanged(userHeading: Float) {
            headings += userHeading
        }

        override fun onCompassAccuracyChange(compassStatus: Int) {
            accuracies += 1
        }
    }
}
