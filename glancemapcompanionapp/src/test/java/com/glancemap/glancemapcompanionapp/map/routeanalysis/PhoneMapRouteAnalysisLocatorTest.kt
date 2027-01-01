package com.glancemap.glancemapcompanionapp.map.routeanalysis

import com.glancemap.glancemapcompanionapp.hike.PHONE_HIKE_ON_ROUTE_METERS
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapRouteAnalysisLocatorTest {
    private val item =
        PhoneMapGpxItem(
            id = "route",
            displayName = "Route",
            track =
                PhoneMapGpxTrack(
                    id = "route",
                    points =
                        listOf(
                            TrailPoint(GeoPoint(46.0, 6.0), elevationMeters = 100.0),
                            TrailPoint(GeoPoint(46.0, 6.01), elevationMeters = 150.0),
                            TrailPoint(GeoPoint(46.0, 6.02), elevationMeters = 120.0),
                        ),
                ),
            enabled = true,
        )
    private val analysis =
        buildPhoneMapRouteAnalysis(
            pointA =
                requireNotNull(findClosestPhoneMapRoutePosition(PhoneMapCoordinate(46.0, 6.005), listOf(item))),
            settings = PhoneMapGpxSettings(),
            generalSettings = PhoneGeneralSettings(),
        )
    private val locator = requireNotNull(PhoneMapRouteAnalysisLocator.create(item.track, analysis))

    @Test
    fun usesTheActivityScreenThreshold() {
        assertEquals(40.0, PHONE_HIKE_ON_ROUTE_METERS, 0.0)
    }

    @Test
    fun aFixWithinTheActivityThresholdIsOnTheTrack() {
        val you = locator.locate(fix(metersNorth = 35.0, longitude = 6.015), previous = null)

        assertNotNull(you)
        // Past A (at 6.005), three quarters of the way along: its leg matches the analysis profile.
        val expected = analysis.startToA.distanceMeters + analysis.aToEnd.distanceMeters
        assertEquals(expected * 0.75, requireNotNull(you).fromStart.distanceMeters, 1.0)
        val sections = phoneMapRouteAnalysisSections(analysis, you.fromStart)
        assertEquals(
            listOf(
                PhoneMapRouteAnalysisMark.START to PhoneMapRouteAnalysisMark.POINT_A,
                PhoneMapRouteAnalysisMark.POINT_A to PhoneMapRouteAnalysisMark.YOU,
                PhoneMapRouteAnalysisMark.YOU to PhoneMapRouteAnalysisMark.END,
            ),
            sections.map { it.from to it.to },
        )
    }

    @Test
    fun aFixBeyondTheActivityThresholdIsOffTheTrack() {
        assertNull(locator.locate(fix(metersNorth = 45.0, longitude = 6.015), previous = null))
        assertNull(locator.locate(fix(metersNorth = 500.0, longitude = 6.002), previous = null))
    }

    @Test
    fun withoutYouTheCardIsAsBefore() {
        val sections = phoneMapRouteAnalysisSections(analysis, youFromStart = null)

        assertEquals(2, sections.size)
        assertEquals(analysis.startToA.distanceMeters, sections[0].leg.distanceMeters, 1e-6)
        assertEquals(analysis.aToEnd.distanceMeters, sections[1].leg.distanceMeters, 1e-6)
    }

    private fun fix(
        metersNorth: Double,
        longitude: Double,
    ) = PhoneMapLocation(
        latitude = 46.0 + metersNorth / METERS_PER_DEGREE_LATITUDE,
        longitude = longitude,
        accuracyMeters = 5f,
        fixElapsedRealtimeMillis = 0L,
    )

    private companion object {
        const val METERS_PER_DEGREE_LATITUDE = 111_195.0
    }
}
