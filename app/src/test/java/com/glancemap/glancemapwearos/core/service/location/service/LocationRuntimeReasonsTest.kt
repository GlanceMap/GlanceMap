package com.glancemap.glancemapwearos.core.service.location.service

import com.glancemap.glancemapwearos.core.service.location.policy.NavigationRuntimeDemandReason
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationRuntimeReasonsTest {
    @Test
    fun swipingTheAppAwayKeepsGpsForARecording() {
        listOf(
            NavigationRuntimeDemandReason.RECORDING,
            NavigationRuntimeDemandReason.RECORDING_AUTO_PAUSED,
            NavigationRuntimeDemandReason.RECORDING_GUIDANCE,
        ).forEach { reason -> assertTrue(reason, keepsGpsAfterTaskRemoval(trackingEnabled = true, reason)) }
    }

    @Test
    fun swipingTheAppAwayStopsGpsForMapUseGuidanceAloneAndPausedRecordings() {
        listOf(NavigationRuntimeDemandReason.IDLE, NavigationRuntimeDemandReason.GUIDANCE_BACKGROUND)
            .forEach { reason -> assertFalse(reason, keepsGpsAfterTaskRemoval(trackingEnabled = true, reason)) }
        assertFalse(
            keepsGpsAfterTaskRemoval(
                trackingEnabled = false,
                runtimeReason = NavigationRuntimeDemandReason.RECORDING,
            ),
        )
    }
}
