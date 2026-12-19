package com.glancemap.glancemapwearos.presentation.features.navigate

import com.glancemap.glancemapwearos.data.repository.PoiType
import com.glancemap.glancemapwearos.presentation.features.poi.PoiNavigateTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mapsforge.core.model.LatLong

class StartupSavedCenterTest {
    private val saved = LatLong(45.9237, 6.8694)
    private val waiting =
        OnlineStartupMapFallbackInput(
            offlineMode = false,
            shouldTrackLocation = true,
            locationMarkerLatLong = null,
            retainedLocationAnchor = null,
            lastKnownLocation = null,
            startupMapFallbackState = StartupMapFallbackState.WAITING,
            navigateTarget = null,
            pendingPoiFocusTarget = null,
        )

    @Test
    fun savedCenterSeedsCameraWhileWaitingForFirstFix() {
        assertEquals(saved, resolveStartupSavedCenterSeed(waiting, saved))
    }

    @Test
    fun nothingSavedMeansNoSeed() {
        assertNull(resolveStartupSavedCenterSeed(waiting, null))
    }

    @Test
    fun liveOrRetainedPositionWinsOverSavedCenter() {
        assertNull(resolveStartupSavedCenterSeed(waiting.copy(locationMarkerLatLong = LatLong(1.0, 2.0)), saved))
        assertNull(resolveStartupSavedCenterSeed(waiting.copy(lastKnownLocation = LatLong(1.0, 2.0)), saved))
        assertNull(
            resolveStartupSavedCenterSeed(
                waiting.copy(
                    retainedLocationAnchor =
                        RetainedLocationAnchor(
                            latLong = LatLong(1.0, 2.0),
                            fixElapsedRealtimeMs = 1L,
                            accuracyM = 5f,
                            sourceEpoch = 0L,
                        ),
                ),
                saved,
            ),
        )
    }

    @Test
    fun offlineModeTrackingOffPanningAndPoiFocusKeepExistingStartup() {
        assertNull(resolveStartupSavedCenterSeed(waiting.copy(offlineMode = true), saved))
        assertNull(resolveStartupSavedCenterSeed(waiting.copy(shouldTrackLocation = false), saved))
        assertNull(resolveStartupSavedCenterSeed(waiting.copy(shouldFollowPosition = false), saved))
        val target = PoiNavigateTarget(lat = 1.0, lon = 2.0, label = "Hut", type = PoiType.entries.first())
        assertNull(resolveStartupSavedCenterSeed(waiting.copy(navigateTarget = target), saved))
        assertNull(resolveStartupSavedCenterSeed(waiting.copy(pendingPoiFocusTarget = target), saved))
    }

    @Test
    fun noSeedOnceStartupFlowHasMovedOn() {
        StartupMapFallbackState.entries
            .filter { it != StartupMapFallbackState.WAITING }
            .forEach { state ->
                assertNull(resolveStartupSavedCenterSeed(waiting.copy(startupMapFallbackState = state), saved))
            }
    }

    @Test
    fun firstValidFixIsPersisted() {
        assertTrue(shouldPersistStartupCenter(previous = null, next = saved))
    }

    @Test
    fun smallMovesAreNotPersisted() {
        // About 11 m north.
        val next = LatLong(saved.latitude + 0.0001, saved.longitude)
        assertFalse(shouldPersistStartupCenter(previous = saved, next = next))
    }

    @Test
    fun movesBeyondThresholdArePersisted() {
        // About 33 m north.
        val next = LatLong(saved.latitude + 0.0003, saved.longitude)
        assertTrue(shouldPersistStartupCenter(previous = saved, next = next))
    }

    @Test
    fun invalidCoordinatesAreNeverPersistedOrRestored() {
        assertFalse(shouldPersistStartupCenter(previous = null, next = LatLong(0.0, 0.0)))
        assertNull(decodeSavedCenter(0.0.toRawBits(), 0.0.toRawBits()))
        assertNull(decodeSavedCenter(Double.NaN.toRawBits(), 6.0.toRawBits()))
        assertNull(decodeSavedCenter(91.0.toRawBits(), 6.0.toRawBits()))
        assertNull(decodeSavedCenter(45.0.toRawBits(), 181.0.toRawBits()))
    }

    @Test
    fun savedCenterRoundTripsThroughRawBits() {
        assertEquals(saved, decodeSavedCenter(saved.latitude.toRawBits(), saved.longitude.toRawBits()))
    }
}
