package com.glancemap.glancemapwearos.data.repository

import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizeCyclingWheelCircumferenceMeters
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizeDiagnosticsCaptureMode
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizeGpxToolHikeSacScale
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizeGpxToolRouteStyleForProfile
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizePoiIconSizePx
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizeRecordingDashboardMetricSlots
import com.glancemap.glancemapwearos.data.repository.SettingsRepositoryImpl.Companion.sanitizeTurnByTurnDashboardMetricSlots
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pins how out-of-range or retired stored values are normalised on read. */
class SettingsRepositorySanitizerTest {
    @Test
    fun poiIconSizeMapsRetiredPixelSizesToTheCurrentThree() {
        val cases =
            mapOf(
                18 to SettingsRepository.POI_ICON_SIZE_SMALL_PX,
                22 to SettingsRepository.POI_ICON_SIZE_MEDIUM_PX,
                24 to SettingsRepository.POI_ICON_SIZE_MEDIUM_PX,
                26 to SettingsRepository.POI_ICON_SIZE_LARGE_PX,
                20 to 20,
                28 to 28,
                36 to 36,
                0 to SettingsRepository.POI_ICON_SIZE_DEFAULT_PX,
                30 to SettingsRepository.POI_ICON_SIZE_DEFAULT_PX,
                -20 to SettingsRepository.POI_ICON_SIZE_DEFAULT_PX,
            )
        cases.forEach { (stored, expected) -> assertEquals("stored=$stored", expected, sanitizePoiIconSizePx(stored)) }
        assertEquals(SettingsRepository.POI_ICON_SIZE_DEFAULT_PX, sanitizePoiIconSizePx(null))
        assertEquals(28, SettingsRepository.POI_ICON_SIZE_DEFAULT_PX)
    }

    @Test
    fun cyclingWheelCircumferenceIsClampedAndNonFiniteFallsBackToDefault() {
        val default = SettingsRepository.DEFAULT_CYCLING_WHEEL_CIRCUMFERENCE_METERS
        assertEquals(default, sanitizeCyclingWheelCircumferenceMeters(null), 0f)
        assertEquals(default, sanitizeCyclingWheelCircumferenceMeters(Float.NaN), 0f)
        assertEquals(default, sanitizeCyclingWheelCircumferenceMeters(Float.POSITIVE_INFINITY), 0f)
        assertEquals(default, sanitizeCyclingWheelCircumferenceMeters(Float.NEGATIVE_INFINITY), 0f)
        assertEquals(1.0f, sanitizeCyclingWheelCircumferenceMeters(0f), 0f)
        assertEquals(1.0f, sanitizeCyclingWheelCircumferenceMeters(-2f), 0f)
        assertEquals(2.5f, sanitizeCyclingWheelCircumferenceMeters(3f), 0f)
        assertEquals(1.0f, sanitizeCyclingWheelCircumferenceMeters(1.0f), 0f)
        assertEquals(2.5f, sanitizeCyclingWheelCircumferenceMeters(2.5f), 0f)
        assertEquals(2.2f, sanitizeCyclingWheelCircumferenceMeters(2.2f), 0f)
    }

    @Test
    fun diagnosticsCaptureModeAcceptsOnlyTheExactKnownValues() {
        val full = SettingsRepository.DIAGNOSTICS_CAPTURE_MODE_FULL
        val battery = SettingsRepository.DIAGNOSTICS_CAPTURE_MODE_BATTERY
        val default = SettingsRepository.DEFAULT_DIAGNOSTICS_CAPTURE_MODE
        assertEquals(full, sanitizeDiagnosticsCaptureMode(full))
        assertEquals(battery, sanitizeDiagnosticsCaptureMode(battery))
        assertEquals(default, sanitizeDiagnosticsCaptureMode(null))
        assertEquals(default, sanitizeDiagnosticsCaptureMode(""))
        assertEquals(default, sanitizeDiagnosticsCaptureMode(full.lowercase()))
    }

    @Test
    fun gpxToolRouteStyleKeepsOnlyStylesOfTheActiveProfile() {
        val hike = SettingsRepository.ACTIVITY_PROFILE_HIKE
        val bike = SettingsRepository.ACTIVITY_PROFILE_BIKE
        assertEquals(
            SettingsRepository.GPX_TOOL_ROUTE_STYLE_PREFER_TRAILS,
            sanitizeGpxToolRouteStyleForProfile(hike, SettingsRepository.GPX_TOOL_ROUTE_STYLE_PREFER_TRAILS),
        )
        assertEquals(
            SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_GRAVEL,
            sanitizeGpxToolRouteStyleForProfile(bike, SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_GRAVEL),
        )
        // A style of the other profile falls back to this profile's default.
        assertEquals(
            SettingsRepository.DEFAULT_GPX_TOOL_ROUTE_STYLE,
            sanitizeGpxToolRouteStyleForProfile(hike, SettingsRepository.GPX_TOOL_ROUTE_STYLE_BIKE_ROAD),
        )
        assertEquals(
            SettingsRepository.DEFAULT_BIKE_GPX_TOOL_ROUTE_STYLE,
            sanitizeGpxToolRouteStyleForProfile(bike, SettingsRepository.GPX_TOOL_ROUTE_STYLE_PREFER_EASIEST),
        )
        assertEquals(SettingsRepository.DEFAULT_GPX_TOOL_ROUTE_STYLE, sanitizeGpxToolRouteStyleForProfile(hike, null))
        assertEquals(
            SettingsRepository.DEFAULT_BIKE_GPX_TOOL_ROUTE_STYLE,
            sanitizeGpxToolRouteStyleForProfile(bike, "x"),
        )
    }

    @Test
    fun hikeSacScaleIsClampedToOneThroughFour() {
        assertEquals(2, sanitizeGpxToolHikeSacScale(null, default = 2))
        assertEquals(1, sanitizeGpxToolHikeSacScale(0, default = 2))
        assertEquals(4, sanitizeGpxToolHikeSacScale(9, default = 2))
        assertEquals(3, sanitizeGpxToolHikeSacScale(3, default = 2))
        // An out-of-range default is clamped too.
        assertEquals(4, sanitizeGpxToolHikeSacScale(null, default = 6))
    }

    @Test
    fun recordingDashboardRetiredFullListsBecomeTheProfileDefault() {
        listOf(SettingsRepository.ACTIVITY_PROFILE_HIKE, SettingsRepository.ACTIVITY_PROFILE_BIKE).forEach { profile ->
            val default = defaultRecordingDashboardMetricSlotsForProfile(profile)
            assertEquals(default, sanitizeRecordingDashboardMetricSlots(null, profile))
            // A stored empty string is not "missing": it parses as one blank slot, which falls back to the
            // first default metric and is padded to a single page instead of the full default dashboard.
            val fromEmpty = sanitizeRecordingDashboardMetricSlots("", profile)
            assertEquals(RECORDING_DASHBOARD_PAGE_SLOT_COUNT, fromEmpty.size)
            assertEquals(default.first(), fromEmpty.first())
            assertEquals(newRecordingDashboardPageMetricSlotsForProfile(profile).take(3), fromEmpty.drop(1))
            assertEquals(default, sanitizeRecordingDashboardMetricSlots(default.joinToString(","), profile))
            assertEquals(
                default,
                sanitizeRecordingDashboardMetricSlots(default.joinToString(" , "), profile),
            )
        }
    }

    @Test
    fun turnByTurnDashboardDropsUnknownMetricsAndFallsBackWhenNoneRemain() {
        val default = SettingsRepository.DEFAULT_TURN_BY_TURN_DASHBOARD_METRICS
        assertEquals(default, sanitizeTurnByTurnDashboardMetricSlots(null))
        assertEquals(default, sanitizeTurnByTurnDashboardMetricSlots("unknown,also_unknown"))
        assertEquals(default, sanitizeTurnByTurnDashboardMetricSlots(default.joinToString(",")))
        val withNoise = (listOf("unknown") + default).joinToString(" , ")
        assertEquals(default, sanitizeTurnByTurnDashboardMetricSlots(withNoise))
    }
}
