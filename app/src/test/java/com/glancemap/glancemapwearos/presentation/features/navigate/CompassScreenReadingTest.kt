package com.glancemap.glancemapwearos.presentation.features.navigate

import android.hardware.SensorManager
import com.glancemap.glancemapwearos.domain.sensors.CompassProviderType
import com.glancemap.glancemapwearos.domain.sensors.CompassRenderState
import com.glancemap.glancemapwearos.domain.sensors.HeadingSource
import com.glancemap.glancemapwearos.domain.sensors.initialCompassRenderState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompassScreenReadingTest {
    @Test
    fun aNewSampleOfTheSameQualityChangesNothingOnTheScreen() {
        val first = sample(headingDeg = 10f, atElapsedMs = 1_000L, errorDeg = 4f)
        val second = sample(headingDeg = 80f, atElapsedMs = 1_040L, errorDeg = 5f)
        assertEquals(first.reading(colors = false), second.reading(colors = false))
    }

    @Test
    fun whatTheScreenShowsChangesTheReading() {
        val good = sample(headingDeg = 10f, atElapsedMs = 1_000L, errorDeg = 4f)
        assertNotEquals(good.reading(colors = false), good.copy(magneticInterference = true).reading(colors = false))
        assertNotEquals(good.reading(colors = false), good.copy(headingSampleStale = true).reading(colors = false))
        assertNotEquals(
            good.reading(colors = false),
            good.copy(accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE).reading(colors = false),
        )
    }

    @Test
    fun theHeadingErrorIsKeptOnlyWhileTheConeShowsIt() {
        val sample = sample(headingDeg = 10f, atElapsedMs = 1_000L, errorDeg = 4f)
        assertEquals(4f, sample.reading(colors = true).headingErrorDeg)
        assertNull(sample.reading(colors = false).headingErrorDeg)
        assertNull(sample.screenReading(true, CompassProviderType.GOOGLE_FUSED).headingErrorDeg)
        assertNull(sample.copy(headingSampleStale = true).reading(colors = true).headingErrorDeg)
    }

    private fun CompassRenderState.reading(colors: Boolean) = screenReading(colors, CompassProviderType.SENSOR_MANAGER)

    private fun sample(
        headingDeg: Float,
        atElapsedMs: Long,
        errorDeg: Float,
    ) = initialCompassRenderState(CompassProviderType.SENSOR_MANAGER).copy(
        headingDeg = headingDeg,
        accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
        headingErrorDeg = errorDeg,
        headingSampleElapsedRealtimeMs = atElapsedMs,
        headingSource = HeadingSource.ROTATION_VECTOR,
        headingRenderable = true,
        headingTrusted = true,
    )
}
