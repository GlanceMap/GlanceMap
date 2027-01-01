package com.glancemap.glancemapcompanionapp.map.offline

import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapOfflineCallbacksTest {
    private val events = mutableListOf<String>()
    private val point = PhoneMapCoordinate(46.0, 6.0)

    @Test
    fun baseBlocksCompetingInputButStillEndsMeasurementDrag() {
        val callbacks =
            phoneMapOfflineBaseCallbacks(
                PhoneMapOfflineCallbackOwnership(
                    comparisonActive = true,
                    comparisonOwnsFollow = true,
                    comparisonOwnsOverlays = true,
                ),
                actions(),
            )
        callbacks.onCameraChanged(defaultPhoneMapCamera)
        callbacks.onMapTap(point)
        callbacks.onTwoFingerTap(point, point)
        callbacks.onMeasurementDragChanged(1)
        callbacks.onMeasurementDragChanged(null)
        callbacks.onLocationFollowUnavailable()
        assertEquals(listOf("drag:null", "base-unavailable"), events)
    }

    @Test
    fun comparisonRetainsItsDistinctActivationAndCommandRules() {
        val callbacks =
            phoneMapOfflineComparisonCallbacks(
                PhoneMapOfflineCallbackOwnership(
                    comparisonActive = false,
                    comparisonOwnsFollow = true,
                    comparisonOwnsOverlays = false,
                ),
                actions(),
            )
        callbacks.onCameraChanged(defaultPhoneMapCamera)
        callbacks.onMapTap(point)
        callbacks.onCameraCommandHandled(42L)
        callbacks.onLocationFollowUnavailable()
        assertEquals(listOf("tap", "command:42", "comparison-unavailable"), events)
    }

    @Test
    fun baseForwardsInputWhenItOwnsTheMap() {
        val callbacks =
            phoneMapOfflineBaseCallbacks(
                PhoneMapOfflineCallbackOwnership(false, false, false),
                actions(),
            )
        callbacks.onCameraChanged(defaultPhoneMapCamera)
        callbacks.onMapTap(point)
        callbacks.onTwoFingerTap(point, point)
        callbacks.onMeasurementDragChanged(1)
        callbacks.onCameraCommandHandled(42L)
        assertEquals(listOf("base-camera", "tap", "measure", "drag:1", "command:42"), events)
    }

    @Test
    fun activeComparisonPublishesItsCameraWhileCommandOwnershipRemainsSeparate() {
        val callbacks =
            phoneMapOfflineComparisonCallbacks(
                PhoneMapOfflineCallbackOwnership(true, false, false),
                actions(),
            )
        callbacks.onCameraChanged(defaultPhoneMapCamera)
        callbacks.onMapTap(point)
        callbacks.onCameraCommandHandled(42L)
        callbacks.onLocationFollowUnavailable()
        assertEquals(listOf("comparison-camera", "tap"), events)
    }

    private fun actions() =
        PhoneMapOfflineCallbackActions(
            onBaseCameraChanged = { events.add("base-camera") },
            onComparisonCameraChanged = { events.add("comparison-camera") },
            onBaseCameraInput = {},
            onComparisonCameraInput = {},
            onLivePositionChanged = {},
            onViewportChanged = {},
            onPoiSelected = {},
            onMapTap = { events.add("tap") },
            onMapFeatureTap = {},
            onMapLongPress = {},
            onTwoFingerTap = { _, _ -> events.add("measure") },
            onMeasurementPointMoved = { _, _ -> },
            onMeasurementDragChanged = { events.add("drag:$it") },
            onUserPan = {},
            onUserRotation = {},
            onCameraCommandHandled = { events.add("command:$it") },
            onBaseMapError = {},
            onComparisonMapError = {},
            onBaseFollowUnavailable = { events.add("base-unavailable") },
            onComparisonFollowUnavailable = { events.add("comparison-unavailable") },
        )
}
