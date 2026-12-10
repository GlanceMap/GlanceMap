package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxToolOptions
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.defaultPhoneHikeRouting
import com.glancemap.glancemapcompanionapp.map.gpx.effectiveHike
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxToolStyles
import com.glancemap.glancemapcompanionapp.map.gpx.sanitized
import com.glancemap.glancemapcompanionapp.map.guidance.PHONE_GUIDANCE_GPS_AUTOMATIC
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceFeedbackSettings
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceMessage
import com.glancemap.glancemapcompanionapp.map.guidance.PhoneGuidanceUiState
import com.glancemap.glancemapcompanionapp.map.guidance.phoneGuidanceBatchDelayMs
import com.glancemap.glancemapcompanionapp.map.guidance.phoneGuidanceElevationFraction
import com.glancemap.glancemapcompanionapp.map.guidance.phoneGuidanceGpsIntervalMs
import com.glancemap.glancemapcompanionapp.map.guidance.phoneGuidancePopupVisible
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapsforgeBaseLayerIdentity
import com.glancemap.glancemapcompanionapp.map.mapsforge.phoneMapsforgeTileCacheId
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneFullscreenControl
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapLabelSize
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.trailcore.guidance.TrailGuidanceMode
import com.glancemap.trailcore.guidance.TrailGuidanceState
import com.glancemap.trailcore.recording.RecordingElevationProfileConfig
import com.glancemap.trailcore.recording.RecordingSettings
import com.glancemap.trailcore.routing.BRouterRoutePreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneSettingsParityTest {
    private val automatic: (Boolean) -> Long = { screenOn -> if (screenOn) 3_000L else 10_000L }

    @Test
    fun guidanceGpsDefaultsKeepTheSharedPolicy() {
        val defaults = PhoneGuidanceFeedbackSettings()
        assertEquals(3_000L, phoneGuidanceGpsIntervalMs(defaults, screenOn = true, automaticMs = automatic))
        assertEquals(10_000L, phoneGuidanceGpsIntervalMs(defaults, screenOn = false, automaticMs = automatic))
    }

    @Test
    fun guidanceGpsUsesFixedAndSameAsScreenOnChoices() {
        val fixed = PhoneGuidanceFeedbackSettings(screenOnGpsSeconds = 5, screenOffGpsSeconds = 20)
        assertEquals(5_000L, phoneGuidanceGpsIntervalMs(fixed, screenOn = true, automaticMs = automatic))
        assertEquals(20_000L, phoneGuidanceGpsIntervalMs(fixed, screenOn = false, automaticMs = automatic))
        val same = fixed.copy(screenOffGpsSeconds = RecordingSettings.GPS_INTERVAL_SAME_AS_SCREEN_ON_SECONDS)
        assertEquals(5_000L, phoneGuidanceGpsIntervalMs(same, screenOn = false, automaticMs = automatic))
        val sameAutomatic = same.copy(screenOnGpsSeconds = PHONE_GUIDANCE_GPS_AUTOMATIC)
        assertEquals(3_000L, phoneGuidanceGpsIntervalMs(sameAutomatic, screenOn = false, automaticMs = automatic))
    }

    @Test
    fun screenOffSaverNeverBatchesARecordingOrTheAwakeScreen() {
        val on = PhoneGuidanceFeedbackSettings(screenOffSaverEnabled = true)
        assertEquals(20_000L, phoneGuidanceBatchDelayMs(on, false, recordingNeedsLocation = false, 10_000L))
        assertEquals(0L, phoneGuidanceBatchDelayMs(on, false, recordingNeedsLocation = true, 10_000L))
        assertEquals(0L, phoneGuidanceBatchDelayMs(on, true, recordingNeedsLocation = false, 10_000L))
        assertEquals(0L, phoneGuidanceBatchDelayMs(PhoneGuidanceFeedbackSettings(), false, false, 10_000L))
    }

    @Test
    fun hiddenGuidancePopupReturnsForStatesThatNeedAttention() {
        val hidden = PhoneGuidanceFeedbackSettings(compactPopupEnabled = false)
        val following = PhoneGuidanceUiState(guidance = followingGuidance())
        assertFalse(phoneGuidancePopupVisible(hidden, following))
        assertTrue(phoneGuidancePopupVisible(PhoneGuidanceFeedbackSettings(), following))
        assertTrue(phoneGuidancePopupVisible(hidden, following.copy(paused = true)))
        assertTrue(phoneGuidancePopupVisible(hidden, following.copy(message = PhoneGuidanceMessage.GPS_UNAVAILABLE)))
        val offRoute = following.guidance?.copy(offRoute = true)
        assertTrue(phoneGuidancePopupVisible(hidden, following.copy(guidance = offRoute)))
    }

    @Test
    fun elevationProgressNeedsARealTotal() {
        assertEquals(0.75f, phoneGuidanceElevationFraction(250.0, 1_000.0))
        assertEquals(0f, phoneGuidanceElevationFraction(1_200.0, 1_000.0))
        assertNull(phoneGuidanceElevationFraction(10.0, 0.0))
        assertNull(phoneGuidanceElevationFraction(null, 1_000.0))
        assertNull(phoneGuidanceElevationFraction(Double.NaN, 1_000.0))
    }

    @Test
    fun elevationFilterDefaultsAreUnchangedAndValuesStayInTheWatchRange() {
        assertEquals(RecordingElevationProfileConfig(), PhoneMapGpxSettings().elevationFilter)
        assertEquals(RecordingElevationProfileConfig(), RecordingElevationProfileConfig().sanitized())
        val sanitized = RecordingElevationProfileConfig(500f, 9f, 0f).sanitized()
        assertEquals(100f, sanitized.smoothingDistanceMeters)
        assertEquals(2f, sanitized.neutralDiffThresholdMeters)
        assertEquals(0.5f, sanitized.trendActivationThresholdMeters)
    }

    @Test
    fun editingABuiltInHikeStyleStartsFromItsOwnValues() {
        val trails = PhoneGpxToolOptions(BRouterRoutePreset.PREFER_TRAILS).effectiveHike()
        assertEquals(20f, trails.pathPreference)
        assertEquals(2, trails.sacScalePreferred)
        val forest = defaultPhoneHikeRouting.copy(considerForest = true, pathPreference = 10f)
        val balanced = PhoneGpxToolOptions(BRouterRoutePreset.BALANCED_HIKE, hike = forest).effectiveHike()
        assertTrue(balanced.considerForest)
        assertEquals(0f, balanced.pathPreference)
        assertEquals(forest, PhoneGpxToolOptions(BRouterRoutePreset.CUSTOM_HIKE, hike = forest).effectiveHike())
    }

    @Test
    fun routeTypesFollowTheActivity() {
        val hike = phoneGpxToolStyles(PhoneActivityProfile.HIKE).map { it.first }
        val bike = phoneGpxToolStyles(PhoneActivityProfile.BIKE).map { it.first }
        assertEquals(BRouterRoutePreset.BALANCED_HIKE, hike.first())
        assertEquals(BRouterRoutePreset.BIKE_TOURING, bike.first())
        assertTrue(hike.none(bike::contains))
    }

    @Test
    fun fullscreenHidesEveryControlByDefaultAndKeepsOnlyChosenOnes() {
        val defaults = PhoneMapSettings()
        assertFalse(defaults.tapToToggleToolbarEnabled)
        assertFalse(defaults.fullscreenButtonEnabled)
        assertFalse(defaults.fullscreenAutoEnabled)
        assertEquals(5, defaults.fullscreenAutoDelaySeconds)
        assertTrue(defaults.tapTogglesFullscreen(controlsHidden = true))
        assertFalse(defaults.tapTogglesFullscreen(controlsHidden = false))
        // Like the watch, full screen keeps nothing but the attribution unless the user keeps a control.
        PhoneFullscreenControl.entries.forEach { assertFalse(defaults.showsInFullscreen(it, fullscreenActive = true)) }
        PhoneFullscreenControl.entries.forEach { assertTrue(defaults.showsInFullscreen(it, fullscreenActive = false)) }
        val hidden = defaults.copy(fullscreenVisibleControls = setOf(PhoneFullscreenControl.MODE))
        assertFalse(hidden.showsInFullscreen(PhoneFullscreenControl.ZOOM, fullscreenActive = true))
        assertTrue(hidden.showsInFullscreen(PhoneFullscreenControl.ZOOM, fullscreenActive = false))
        assertTrue(hidden.showsInFullscreen(PhoneFullscreenControl.MODE, fullscreenActive = true))
    }

    @Test
    fun labelSizeChangesOnlyTheNonDefaultTileCache() {
        val theme = PhoneOfflineThemeCatalog.defaultConfig
        val base = PhoneMapsforgeBaseLayerIdentity("map", theme)
        assertEquals(1f, PhoneMapSettings().mapLabelSize.scale)
        val large = base.copy(themeConfig = theme.copy(labelScale = PhoneMapLabelSize.LARGE.scale))
        assertTrue(phoneMapsforgeTileCacheId(base) != phoneMapsforgeTileCacheId(large))
        assertEquals(1.5f, PhoneOfflineThemeCatalog.resolve(large.themeConfig).labelScale)
    }

    private fun followingGuidance() =
        TrailGuidanceState(
            active = true,
            mode = TrailGuidanceMode.FOLLOW_ROUTE,
            trackTitle = "Route",
            nextInstruction = null,
            distanceToInstructionMeters = null,
            distanceToStartMeters = null,
            bearingToStartDegrees = null,
            distanceToRouteMeters = null,
            bearingToRouteDegrees = null,
            distanceRemainingMeters = null,
            routeProgressFraction = null,
            offRoute = false,
        )
}
