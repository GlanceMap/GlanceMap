package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.diagnostics.PhoneMapFeatureDiagnosticInputs
import com.glancemap.glancemapcompanionapp.map.diagnostics.phoneMapFeatureDiagnosticSummary
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionPhase
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysis
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisLeg
import com.glancemap.glancemapcompanionapp.map.routeanalysis.PhoneMapRouteAnalysisPosition
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneMapFeatureDiagnosticsTest {
    private val point = PhoneMapCoordinate(46.0, 6.0)
    private val leg = PhoneMapRouteAnalysisLeg(1.0, 2.0, 3.0, 4.0)
    private val analysis =
        PhoneMapRouteAnalysis(
            trackId = "track",
            displayName = "Track",
            pointA = point,
            pointAPosition = PhoneMapRouteAnalysisPosition(0, 0.5),
            startToA = leg,
            aToEnd = leg,
        )

    @Test
    fun countsTrackPointsAndExcludesMeasurementEndpointsFromSelectionMarkers() {
        val overlay =
            PhoneMapGpxOverlay(
                id = "track",
                displayName = "Track",
                segments =
                    listOf(
                        PhoneMapRouteSegment(listOf(GeoPoint(46.0, 6.0), GeoPoint(47.0, 7.0))),
                        PhoneMapRouteSegment(listOf(GeoPoint(48.0, 8.0))),
                    ),
            )
        val summary =
            phoneMapFeatureDiagnosticSummary(
                PhoneMapFeatureDiagnosticInputs(
                    overlays = listOf(overlay),
                    markerCount = 5,
                    measurementActive = true,
                    routeAnalysis = analysis.copy(pointB = point),
                ),
            )
        assertEquals(3, summary.visibleGpxPointCount)
        assertEquals(3, summary.selectionMarkerCount)
        assertEquals(2, summary.measurementEndpointCount)
        assertEquals(2, summary.routeAnalysisPointCount)
        assertEquals("route_analysis_complete", summary.selectionPhase)
    }

    @Test
    fun selectionPhaseRetainsTheOriginalPriority() {
        val input =
            PhoneMapFeatureDiagnosticInputs(
                routeAnalysis = analysis,
                selectingPointB = true,
                routePointSelectionPhase = { PhoneMapPointSelectionPhase.DESTINATION },
                poiCreationActive = true,
                searchSelected = true,
            )
        assertEquals("route_analysis_point_b", phoneMapFeatureDiagnosticSummary(input).selectionPhase)
        assertEquals(
            "route_analysis_complete",
            phoneMapFeatureDiagnosticSummary(input.copy(selectingPointB = false)).selectionPhase,
        )
        val withoutAnalysis = input.copy(selectingPointB = false, routeAnalysis = null)
        assertEquals("destination", phoneMapFeatureDiagnosticSummary(withoutAnalysis).selectionPhase)
        assertEquals(
            "poi_location",
            phoneMapFeatureDiagnosticSummary(withoutAnalysis.copy(routePointSelectionPhase = { null })).selectionPhase,
        )
        assertEquals(
            "search_result",
            phoneMapFeatureDiagnosticSummary(
                withoutAnalysis.copy(routePointSelectionPhase = { null }, poiCreationActive = false),
            ).selectionPhase,
        )
        assertEquals("none", phoneMapFeatureDiagnosticSummary(PhoneMapFeatureDiagnosticInputs()).selectionPhase)
    }
}
