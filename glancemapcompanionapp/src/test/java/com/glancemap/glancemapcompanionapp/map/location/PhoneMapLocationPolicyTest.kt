package com.glancemap.glancemapcompanionapp.map.location

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFollowMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapLocationPolicyTest {
    @Test
    fun resumedVisibleMapFollowingUserUsesHighAccuracyProfile() {
        val preferred =
            preferredPhoneMapLocationRequestProfile(PhoneMapFollowMode.FOLLOW_LOCATION, liveRoutingEnabled = false)
        assertEquals(PhoneMapLocationRequestProfile.FOLLOW, profile(preferredProfile = preferred))
    }

    @Test
    fun visibleMapBrowsingUsesLowerPowerProfile() {
        val preferred = preferredPhoneMapLocationRequestProfile(PhoneMapFollowMode.FREE, liveRoutingEnabled = false)
        assertEquals(PhoneMapLocationRequestProfile.BROWSE, profile(preferredProfile = preferred))
    }

    @Test
    fun detachedLiveRoutingUsesHighAccuracyWithTenSecondFreshness() {
        val preferred = preferredPhoneMapLocationRequestProfile(PhoneMapFollowMode.FREE, liveRoutingEnabled = true)
        val profile = requireNotNull(profile(preferredProfile = preferred))
        val fix = PhoneMapLocation(46.0, 7.0, 5f, fixElapsedRealtimeMillis = 90_000L)

        assertEquals(PhoneMapLocationRequestProfile.FOLLOW, profile)
        assertEquals(2_000L, profile.expectedIntervalMillis)
        assertTrue(isPhoneMapLocationFreshForMarker(fix, 100_000L, profile.expectedIntervalMillis))
        assertFalse(isPhoneMapLocationFreshForMarker(fix, 100_001L, profile.expectedIntervalMillis))
    }

    @Test
    fun liveRoutingCannotOverrideLocationOwnershipOrAvailability() {
        val preferred = preferredPhoneMapLocationRequestProfile(PhoneMapFollowMode.FREE, liveRoutingEnabled = true)

        assertNull(profile(mapActive = false, preferredProfile = preferred))
        assertNull(profile(gpsEnabled = false, preferredProfile = preferred))
        assertNull(profile(hasLocationPermission = false, preferredProfile = preferred))
        assertNull(profile(recordingServiceOwnsLocation = true, preferredProfile = preferred))
    }

    @Test
    fun hiddenOrPausedMapStopsAndReturningMapCanRestart() {
        val visibleProfile = profile(mapActive = true)
        val hiddenProfile = profile(mapActive = false)
        val pausedProfile = profile(mapActive = false)
        val returnedProfile = profile(mapActive = true)

        assertEquals(PhoneMapLocationRequestProfile.FOLLOW, visibleProfile)
        assertNull(hiddenProfile)
        assertNull(pausedProfile)
        assertEquals(PhoneMapLocationRequestProfile.FOLLOW, returnedProfile)
    }

    @Test
    fun recordingOrActiveGuidanceLeavesLocationToServiceOwner() {
        assertNull(profile(recordingServiceOwnsLocation = true))
        assertEquals(PhoneMapLocationRequestProfile.FOLLOW, profile(recordingServiceOwnsLocation = false))
    }

    @Test
    fun gpsOffDoesNotStartForegroundMapLocation() {
        assertNull(profile(gpsEnabled = false))
    }

    @Test
    fun markerFreshnessMatchesWatchThreeIntervalWindowAndHistoricalFallback() {
        assertEquals(10_000L, phoneMapMarkerFreshnessMaxAgeMillis(1_000L))
        assertEquals(10_000L, phoneMapMarkerFreshnessMaxAgeMillis(2_000L))
        assertEquals(30_000L, phoneMapMarkerFreshnessMaxAgeMillis(10_000L))
        assertEquals(30_000L, phoneMapMarkerFreshnessMaxAgeMillis(20_000L))

        val location = PhoneMapLocation(46.0, 7.0, 5f, fixElapsedRealtimeMillis = 90_000L)
        assertTrue(isPhoneMapLocationFreshForMarker(location, 100_000L, expectedIntervalMillis = 2_000L))
        assertFalse(isPhoneMapLocationFreshForMarker(location, 100_001L, expectedIntervalMillis = 2_000L))
        assertFalse(isPhoneMapLocationFreshForMarker(location.copy(accuracyMeters = null), 95_000L, 2_000L))
        assertFalse(isPhoneMapLocationFreshForMarker(location.copy(fixElapsedRealtimeMillis = 0L), 95_000L, 2_000L))
    }

    private fun profile(
        mapActive: Boolean = true,
        gpsEnabled: Boolean = true,
        hasLocationPermission: Boolean = true,
        recordingServiceOwnsLocation: Boolean = false,
        preferredProfile: PhoneMapLocationRequestProfile = PhoneMapLocationRequestProfile.FOLLOW,
    ): PhoneMapLocationRequestProfile? =
        selectPhoneMapLocationRequestProfile(
            mapActive = mapActive,
            gpsEnabled = gpsEnabled,
            hasLocationPermission = hasLocationPermission,
            recordingServiceOwnsLocation = recordingServiceOwnsLocation,
            preferredProfile = preferredProfile,
        )
}
