package com.glancemap.glancemapcompanionapp.map.compass

import android.hardware.SensorManager
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapOrientation
import com.glancemap.glancemapcompanionapp.map.mapsforge.mapsforgeRotationDegreesFor
import com.glancemap.glancemapcompanionapp.map.mapsforge.phoneOfflineMarkerScreenRotationDegrees
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapCompassPresentationTest {
    @Test
    fun northUpKeepsTheMapAndNorthIndicatorFixedWhileTheMarkerFollowsHeading() {
        listOf(0f, 90f, 180f, 270f).forEach { heading ->
            val presentation = phoneMapCompassPresentation(PhoneMapOrientation.NORTH_UP, heading)

            assertEquals(0f, presentation.mapBearingDegrees, 0.001f)
            assertEquals(heading, requireNotNull(presentation.markerScreenRotationDegrees), 0.001f)
            assertEquals(0f, presentation.northIndicatorScreenRotationDegrees, 0.001f)
        }
    }

    @Test
    fun headingUpRotatesTheMapKeepsMarkerScreenUpAndShowsNorthRelativeToScreen() {
        val expectedNorthRotation = mapOf(0f to 0f, 90f to 270f, 180f to 180f, 270f to 90f)

        expectedNorthRotation.forEach { (heading, northRotation) ->
            val presentation = phoneMapCompassPresentation(PhoneMapOrientation.HEADING_UP, heading)

            assertEquals(heading, presentation.mapBearingDegrees, 0.001f)
            assertEquals(0f, requireNotNull(presentation.markerScreenRotationDegrees), 0.001f)
            assertEquals(northRotation, presentation.northIndicatorScreenRotationDegrees, 0.001f)
        }
    }

    @Test
    fun manualBearingDetachesFollowAndRemainsAuthoritativeUntilRecenter() {
        val manual = PhoneMapMode(orientation = PhoneMapOrientation.HEADING_UP).detachAfterManualRotation(90f)
        val presentation = phoneMapCompassPresentation(manual, 10f)

        assertEquals(90f, presentation.mapBearingDegrees, 0.001f)
        assertEquals(280f, requireNotNull(presentation.markerScreenRotationDegrees), 0.001f)
        assertEquals(270f, presentation.northIndicatorScreenRotationDegrees, 0.001f)

        val recentered = manual.recenterOnLocation()
        assertEquals(PhoneMapFollowMode.FOLLOW_LOCATION, recentered.follow)
        assertNull(recentered.manualBearingDegrees)
        assertEquals(10f, phoneMapCompassPresentation(recentered, 10f).mapBearingDegrees, 0.001f)
    }

    @Test
    fun manualBearingNormalizesAcrossZero() {
        val presentation = phoneMapCompassPresentation(PhoneMapMode().detachAfterManualRotation(359f), 1f)

        assertEquals(2f, requireNotNull(presentation.markerScreenRotationDegrees), 0.001f)
        assertEquals(1f, presentation.northIndicatorScreenRotationDegrees, 0.001f)
    }

    @Test
    fun liveRotationKeepsMarkerAndNorthAlignedWhenAnOlderBearingIsReplayed() {
        val delayed = phoneMapCompassPresentation(PhoneMapMode().withManualBearing(350f), 10f)
        val live = delayed.withMapBearing(20f)

        assertEquals(20f, live.mapBearingDegrees, 0.001f)
        assertEquals(350f, requireNotNull(live.markerScreenRotationDegrees), 0.001f)
        assertEquals(340f, live.northIndicatorScreenRotationDegrees, 0.001f)
        assertEquals(delayed, live.withMapBearing(350f))
    }

    @Test
    fun offlineLiveRotationDoesNotInventACompassMarker() {
        val offline = phoneMapCompassPresentation(PhoneMapMode().toggleOfflineMode(), 90f).withMapBearing(450f)
        assertEquals(PhoneMapCompassPresentation(90f, null, 270f), offline)
    }

    @Test
    fun northIndicatorFollowsTheRenderedMapRatherThanTheRequestedCompassHeading() {
        val requested = phoneMapCompassPresentation(PhoneMapOrientation.HEADING_UP, 90f)
        val displayed = PhoneMapCameraSnapshot(46.0, 7.0, 12.0, bearingDegrees = 30f)
        assertEquals(270f, requested.northIndicatorScreenRotationDegrees, 0.001f)
        assertEquals(330f, phoneMapNorthIndicatorRotationDegrees(displayed.bearingDegrees), 0.001f)
    }

    @Test
    fun renderedNorthDirectionStaysCorrectAtCardinalBearingsAndAcrossZero() {
        val bearings = mapOf(0f to 0f, 90f to 270f, 180f to 180f, 270f to 90f, 359f to 1f, 360f to 0f, -90f to 90f)
        bearings.forEach { (bearing, rotation) ->
            assertEquals(rotation, phoneMapNorthIndicatorRotationDegrees(bearing), 0.001f)
        }
    }

    @Test
    fun bearingToleranceHandlesWrapAroundWithoutExactEquality() {
        assertFalse(phoneMapBearingNeedsSync(currentDegrees = 359.8f, targetDegrees = 0.2f))
        assertTrue(phoneMapBearingNeedsSync(currentDegrees = 359f, targetDegrees = 1f))
    }

    @Test
    fun offlineMarkerRotationCompensatesForMapsforgeMapRotation() {
        assertEquals(0f, phoneOfflineMarkerScreenRotationDegrees(90f, 90f), 0.001f)
        assertEquals(350f, phoneOfflineMarkerScreenRotationDegrees(10f, 20f), 0.001f)
    }

    @Test
    fun headingWrapUsesTheShortestSmoothingPath() {
        assertEquals(1f, shortestPhoneHeadingDelta(targetDegrees = 0f, currentDegrees = 359f), 0.001f)
        assertEquals(359.24f, smoothPhoneHeading(currentDegrees = 359f, targetDegrees = 0f), 0.001f)
        assertEquals(-90f, mapsforgeRotationDegreesFor(90f), 0.001f)
        assertEquals(90f, mapsforgeRotationDegreesFor(270f), 0.001f)
    }

    @Test
    fun unavailableOrInvalidSensorSamplesNeverProduceRenderableHeading() {
        val unavailable =
            phoneCompassStateForSample(
                pipeline = PhoneCompassPipeline.NONE,
                headingDegrees = 90f,
                accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
            )
        val invalid =
            phoneCompassStateForSample(
                pipeline = PhoneCompassPipeline.ROTATION_VECTOR,
                headingDegrees = Float.NaN,
                accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
            )

        assertFalse(unavailable.sensorAvailable)
        assertFalse(unavailable.isRenderable)
        assertNull(unavailable.headingDegrees)
        assertTrue(invalid.sensorAvailable)
        assertFalse(invalid.isRenderable)
        assertNull(invalid.headingDegrees)
        assertEquals(
            1f,
            requireNotNull(
                phoneCompassStateForSample(
                    pipeline = PhoneCompassPipeline.ROTATION_VECTOR,
                    headingDegrees = 361f,
                    accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
                ).headingDegrees,
            ),
            0.001f,
        )
    }

    @Test
    fun compassConeRequiresRecentTrustworthyHeading() {
        val trusted =
            phoneCompassStateForSample(
                pipeline = PhoneCompassPipeline.ROTATION_VECTOR,
                headingDegrees = 90f,
                accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
                sampleElapsedRealtimeMillis = 10_000L,
            )
        val weak =
            phoneCompassStateForSample(
                pipeline = PhoneCompassPipeline.ROTATION_VECTOR,
                headingDegrees = 90f,
                accuracy = SensorManager.SENSOR_STATUS_ACCURACY_LOW,
                sampleElapsedRealtimeMillis = 10_000L,
            )

        assertTrue(isPhoneCompassTrustworthyForCone(trusted, nowElapsedRealtimeMillis = 11_500L))
        assertFalse(isPhoneCompassTrustworthyForCone(trusted, nowElapsedRealtimeMillis = 11_501L))
        assertFalse(isPhoneCompassTrustworthyForCone(weak, nowElapsedRealtimeMillis = 10_100L))
        assertFalse(
            isPhoneCompassTrustworthyForCone(
                trusted.copy(magneticInterference = true),
                nowElapsedRealtimeMillis = 10_100L,
            ),
        )
    }

    @Test
    fun sensorPipelineUsesWearCompatibleFallbackPriority() {
        assertEquals(
            PhoneCompassPipeline.ROTATION_VECTOR,
            resolvePhoneCompassPipeline(
                hasRotationVector = true,
                hasHeadingSensor = true,
                hasMagAccelerometerFallback = true,
            ),
        )
        assertEquals(
            PhoneCompassPipeline.HEADING_SENSOR,
            resolvePhoneCompassPipeline(
                hasRotationVector = false,
                hasHeadingSensor = true,
                hasMagAccelerometerFallback = true,
            ),
        )
        assertEquals(
            PhoneCompassPipeline.MAG_ACCEL_FALLBACK,
            resolvePhoneCompassPipeline(
                hasRotationVector = false,
                hasHeadingSensor = false,
                hasMagAccelerometerFallback = true,
            ),
        )
    }

    @Test
    fun sensorRegistrationTreatsFrameworkFailuresAsUnavailable() {
        assertTrue(phoneCompassRegistrationSucceeded { true })
        assertFalse(phoneCompassRegistrationSucceeded { false })
        assertFalse(
            phoneCompassRegistrationSucceeded {
                throw IllegalStateException("native sensor queue unavailable")
            },
        )
    }

    @Test
    fun unusableFusedSampleDoesNotPreventSensorFallback() {
        assertFalse(
            phoneCompassFusedSampleIsUsable(
                headingDegrees = 90f,
                accuracy = SensorManager.SENSOR_STATUS_UNRELIABLE,
            ),
        )
        assertTrue(
            phoneCompassFusedSampleIsUsable(
                headingDegrees = 90f,
                accuracy = SensorManager.SENSOR_STATUS_ACCURACY_LOW,
            ),
        )
        assertFalse(
            phoneCompassFusedSampleIsUsable(
                headingDegrees = Float.NaN,
                accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH,
            ),
        )
    }

    @Test
    fun aStillPhonesHeadingCreepDoesNotRedrawTheMapUntilItAddsUp() {
        val applied = northUp(47f)

        assertTrue(phoneMapCompassPresentationNeedsRedraw(null, applied))
        assertFalse(phoneMapCompassPresentationNeedsRedraw(applied, northUp(47.3f)))
        assertTrue(phoneMapCompassPresentationNeedsRedraw(applied, northUp(47.6f)))
        // Across north the turn is measured the short way.
        assertFalse(phoneMapCompassPresentationNeedsRedraw(northUp(359.9f), northUp(0.2f)))
    }

    private fun northUp(heading: Float?) = phoneMapCompassPresentation(PhoneMapOrientation.NORTH_UP, heading)

    @Test
    fun headingUpCreepAndALostOrRegainedMarkerFollowTheSameRule() {
        val headingUp = phoneMapCompassPresentation(PhoneMapOrientation.HEADING_UP, 120f)

        assertFalse(
            phoneMapCompassPresentationNeedsRedraw(
                headingUp,
                phoneMapCompassPresentation(PhoneMapOrientation.HEADING_UP, 120.4f),
            ),
        )
        assertTrue(
            phoneMapCompassPresentationNeedsRedraw(
                headingUp,
                phoneMapCompassPresentation(PhoneMapOrientation.HEADING_UP, 121f),
            ),
        )
        val noHeading = phoneMapCompassPresentation(PhoneMapOrientation.NORTH_UP, null)
        val withHeading = phoneMapCompassPresentation(PhoneMapOrientation.NORTH_UP, 0f)
        assertTrue(phoneMapCompassPresentationNeedsRedraw(noHeading, withHeading))
        assertTrue(phoneMapCompassPresentationNeedsRedraw(withHeading, noHeading))
        assertFalse(phoneMapCompassPresentationNeedsRedraw(noHeading, noHeading))
    }
}
