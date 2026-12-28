package com.glancemap.glancemapcompanionapp.map.gpx

import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapGpxSettingsTest {
    @Test
    fun gapSegmentsStayGrayInSolidAndElevationModesWithoutDirectionArrows() {
        val gap =
            PhoneMapRouteSegment(
                points = listOf(GeoPoint(46.0, 11.0), GeoPoint(46.0, 12.0)),
                isGap = true,
            )

        listOf(PhoneMapGpxColorMode.SOLID, PhoneMapGpxColorMode.ELEVATION).forEach { colorMode ->
            val rendered =
                listOf(gap).toPhoneMapGpxRenderSegments(
                    PhoneMapGpxSettings(colorMode = colorMode, directionArrowsEnabled = true),
                )

            assertEquals(1, rendered.size)
            assertEquals(PHONE_MAP_GPX_GAP_COLOR_ARGB, rendered.single().colorArgb)
        }
    }

    @Test
    fun defaultsMirrorWatchGpxAppearanceDefaults() {
        val settings = PhoneMapGpxSettings()

        assertEquals(0xFFFF00FF.toInt(), settings.trackColorArgb)
        assertEquals(PhoneMapGpxColorMode.SOLID, settings.colorMode)
        assertEquals(8f, settings.trackWidth, 0f)
        assertEquals(70, settings.trackOpacityPercent)
        assertFalse(settings.directionArrowsEnabled)
        assertTrue(settings.inspectionEnabled)
        assertEquals(3.5f / 3.6f, settings.flatSpeedMetersPerSecond, 0f)
        assertFalse(settings.advancedEtaEnabled)
        assertFalse(settings.staminaAdjustmentEnabled)
    }

    @Test
    fun normalizationKeepsAppearanceValuesInsideWatchRanges() {
        val normalized =
            PhoneMapGpxSettings(
                trackWidth = -10f,
                trackOpacityPercent = 200,
            ).normalized()

        assertEquals(MIN_PHONE_GPX_TRACK_WIDTH, normalized.trackWidth, 0f)
        assertEquals(MAX_PHONE_GPX_TRACK_OPACITY_PERCENT, normalized.trackOpacityPercent)
    }

    @Test
    fun elevationModeKeepsTrackColorsAndDrawsNoArrowGeometry() {
        val segments =
            listOf(
                PhoneMapRouteSegment(
                    points =
                        listOf(
                            GeoPoint(46.0, 6.0),
                            GeoPoint(46.0, 6.01),
                            GeoPoint(46.0, 6.02),
                        ),
                    elevationMeters = listOf(0.0, 10.0, 210.0),
                ),
            )
        val rendered =
            segments.toPhoneMapGpxRenderSegments(
                PhoneMapGpxSettings(
                    colorMode = PhoneMapGpxColorMode.ELEVATION,
                    directionArrowsEnabled = true,
                ),
            )

        assertTrue(rendered.any { segment -> segment.colorArgb == 0xFFD9E3EA.toInt() })
        assertTrue(rendered.any { segment -> segment.colorArgb == 0xFFFF8A3C.toInt() })
        // Arrows are drawn in screen space above the lines, not as extra line geometry.
        assertEquals(2, rendered.size)
    }

    @Test
    fun routeSegmentRetainsElevationAlongsideCoordinates() {
        val segment =
            PhoneMapGpxTrack(
                id = "track",
                points =
                    listOf(
                        TrailPoint(GeoPoint(46.0, 6.0), elevationMeters = 100.0),
                        TrailPoint(GeoPoint(46.0, 6.01), elevationMeters = 120.0),
                    ),
            ).toRouteSegments().single()

        assertEquals(listOf(100.0, 120.0), segment.elevationMeters)
    }

    @Test
    fun advancedEtaSettingsFeedSharedRouteProfile() {
        val points =
            listOf(
                TrailPoint(GeoPoint(46.0, 6.0), elevationMeters = 100.0),
                TrailPoint(GeoPoint(46.0, 6.01), elevationMeters = 0.0),
            )
        val settings =
            PhoneMapGpxSettings(
                flatSpeedMetersPerSecond = 10f,
                advancedEtaEnabled = true,
                uphillVerticalMetersPerHour = 3_600f,
                downhillVerticalMetersPerHour = 1_800f,
            )

        val profile = buildTrailRouteProfile(points, settings.toTrailPacingConfig(points))

        assertEquals(1_800.0, settings.toTrailPacingConfig(points).downhillVerticalMetersPerHour, 0.0)
        assertTrue(profile.estimatedDurationSeconds > profile.totalDistanceMeters / 10.0)
    }

    @Test
    fun bikeActivityUsesTheBikeDefaultSpeedForEta() {
        val settings = PhoneMapGpxSettings()

        assertEquals(
            DEFAULT_PHONE_BIKE_GPX_FLAT_SPEED_METERS_PER_SECOND.toDouble(),
            settings
                .toTrailPacingConfig(
                    points = emptyList(),
                    generalSettings = PhoneGeneralSettings(activityProfile = PhoneActivityProfile.BIKE),
                ).flatSpeedMetersPerSecond,
            0.0001,
        )
    }

    @Test
    fun hikeAndBikeEachKeepTheirOwnSpeed() {
        val settings =
            PhoneMapGpxSettings()
                .withFlatSpeed(PhoneActivityProfile.BIKE, 7f)
                .withFlatSpeed(PhoneActivityProfile.HIKE, 1.2f)

        assertEquals(1.2f, settings.flatSpeed(PhoneActivityProfile.HIKE), 0f)
        assertEquals(7f, settings.flatSpeed(PhoneActivityProfile.BIKE), 0f)

        val preferences = PhoneMapGpxSettingsPreferences(InMemorySharedPreferences())
        preferences.save(settings)
        assertEquals(settings, preferences.load())
    }

    @Test
    fun theOneSpeedOfOlderVersionsGoesToTheActivityItFits() {
        // One speed used to pace both activities: 25 km/h can only have been meant for cycling.
        val cyclist = settingsSavedWithOneSpeed(25f / 3.6f)
        assertEquals(3.5f / 3.6f, cyclist.flatSpeedMetersPerSecond, 0f)
        assertEquals(25f / 3.6f, cyclist.bikeFlatSpeedMetersPerSecond, 0f)

        val hiker = settingsSavedWithOneSpeed(4.2f / 3.6f)
        assertEquals(4.2f / 3.6f, hiker.flatSpeedMetersPerSecond, 0f)
        assertEquals(15f / 3.6f, hiker.bikeFlatSpeedMetersPerSecond, 0f)
    }

    /** Loads twice, as the first load saves the two speeds and must not be split again. */
    private fun settingsSavedWithOneSpeed(metersPerSecond: Float): PhoneMapGpxSettings {
        val stored = InMemorySharedPreferences()
        stored.edit().putFloat("flat_speed_meters_per_second", metersPerSecond).apply()
        val first = PhoneMapGpxSettingsPreferences(stored).load()
        assertEquals(first, PhoneMapGpxSettingsPreferences(stored).load())
        return first
    }
}
