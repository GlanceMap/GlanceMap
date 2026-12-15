package com.glancemap.glancemapcompanionapp.map.measure

import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarkerKind
import com.glancemap.glancemapcompanionapp.map.poi.phoneMapDistanceMeasurementMarkers
import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.DecimalFormatSymbols
import java.util.Locale

class PhoneMapDistanceMeasurementTest {
    @Test
    fun distanceUsesGreatCircleMeters() {
        val distance =
            phoneMapDistanceMeters(
                PhoneMapCoordinate(latitude = 0.0, longitude = 0.0),
                PhoneMapCoordinate(latitude = 0.0, longitude = 1.0),
            )

        assertEquals(111_195.0, distance, 100.0)
    }

    @Test
    fun distanceFormatsUsingSelectedUnits() {
        assertEquals("1.5 km", formatPhoneMapMeasuredDistance(1_500.0, isMetric = true))
        assertEquals("1.0 mi", formatPhoneMapMeasuredDistance(1_609.344, isMetric = false))
    }

    @Test
    fun distanceMeasurementFormatsMetersWithThousandsAndKilometersAboveNineThousandNineHundredNinetyNine() {
        assertEquals("12 m", formatPhoneMapDistanceMeters(12.34))
        assertEquals("1 000 m", formatPhoneMapDistanceMeters(1_000.0))
        assertEquals("1 500 m", formatPhoneMapDistanceMeters(1_500.0))
        assertEquals("9 999 m", formatPhoneMapDistanceMeters(9_999.0))
        assertEquals(String.format(Locale.getDefault(), "%.2f km", 10.12), formatPhoneMapDistanceMeters(10_120.0))
        assertEquals("—", formatPhoneMapDistanceMeters(Double.NaN))
        assertEquals("—", formatPhoneMapDistanceMeters(-5.0))
    }

    @Test
    fun kilometresAndMilesGroupThousandsLikeMetres() {
        val separator = DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
        assertEquals("999${separator}99 km", formatPhoneMapDistanceMeters(999_990.0))
        assertEquals("2 424${separator}50 km", formatPhoneMapDistanceMeters(2_424_500.0))
        assertEquals("13 853${separator}00 km", formatPhoneMapDistanceMeters(13_853_000.0))
        assertEquals("1 000${separator}00 km", formatPhoneMapDistanceMeters(999_999.0))
        assertEquals("2 424${separator}50 mi", formatPhoneMapDistanceMeters(2_424.5 * 1_609.344, isMetric = false))
        assertEquals("13 853${separator}0 km", formatPhoneMapMeasuredDistance(13_853_000.0, isMetric = true))
    }

    @Test
    fun endpointElevationsPreserveSeaLevelNegativeValuesAndSelectedUnits() {
        assertEquals("0 m", formatPhoneMapElevation(0.0, isMetric = true))
        assertEquals("-12 m", formatPhoneMapElevation(-12.0, isMetric = true))
        assertEquals("1 200 m", formatPhoneMapElevation(1_200.0, isMetric = true))
        assertEquals("-1 200 m", formatPhoneMapElevation(-1_200.0, isMetric = true))
        assertEquals("328 ft", formatPhoneMapElevation(100.0, isMetric = false))
        assertEquals("10 000 ft", formatPhoneMapElevation(3_048.0, isMetric = false))
        assertEquals("—", formatPhoneMapElevation(Double.NaN, isMetric = true))
        assertEquals("—", formatPhoneMapElevation(Double.POSITIVE_INFINITY, isMetric = false))
    }

    @Test
    fun liveDistancePrefersRenderedMarkerOriginOverLocationFallback() {
        val renderedMarker = PhoneMapCoordinate(latitude = 46.0, longitude = 6.0)
        val locationFallback = PhoneMapCoordinate(latitude = 46.0, longitude = 7.0)
        val target = PhoneMapCoordinate(latitude = 46.0, longitude = 6.01)
        val position =
            PhoneMapLiveMetricsPosition(
                target = target,
                userScreenPoint = PhoneMapScreenPoint(x = 0f, y = 0f),
                origin = renderedMarker,
            )

        val liveDistance = phoneMapLiveDistanceMeters(position, locationFallback)

        assertEquals(phoneMapDistanceMeters(renderedMarker, target), liveDistance ?: Double.NaN, 0.0)
    }

    @Test
    fun liveMetricsOriginUsesMarkerPositionInsteadOfMapCenter() {
        val marker = PhoneMapCoordinate(latitude = 46.0, longitude = 6.0)
        val mapCenter = PhoneMapCoordinate(latitude = 46.0, longitude = 7.0)

        assertEquals(
            marker,
            resolvePhoneMapLiveMetricsOrigin(
                markerPosition = marker,
                locationFallback = mapCenter,
            ),
        )
    }

    @Test
    fun measurementCreatesTwoDistinctMapMarkers() {
        val first = PhoneMapCoordinate(latitude = 46.0, longitude = 6.0)
        val second = PhoneMapCoordinate(latitude = 46.1, longitude = 6.1)

        val markers =
            phoneMapDistanceMeasurementMarkers(
                PhoneMapDistanceMeasurement(first = first, second = second),
            )

        assertEquals(
            listOf(
                PhoneMapPointSelectionMarkerKind.MEASUREMENT_FIRST,
                PhoneMapPointSelectionMarkerKind.MEASUREMENT_SECOND,
            ),
            markers.map { marker -> marker.kind },
        )
        assertEquals(listOf("A", "B"), markers.map { marker -> marker.kind.label })
        assertEquals(first, markers.first().point)
        assertEquals(second, markers.last().point)
    }

    @Test
    fun nearestMeasurementHandleCanBeSelectedAndMoved() {
        assertEquals(
            0,
            phoneMapMeasurementHandleIndex(
                first = PhoneMapScreenPoint(x = 100f, y = 100f),
                second = PhoneMapScreenPoint(x = 220f, y = 220f),
                x = 106f,
                y = 102f,
                maxDistancePx = 16f,
            ),
        )
        assertEquals(
            PhoneMapDistanceMeasurement(
                first = PhoneMapCoordinate(latitude = 46.2, longitude = 6.1),
                second = PhoneMapCoordinate(latitude = 46.1, longitude = 6.1),
            ),
            PhoneMapDistanceMeasurement(
                first = PhoneMapCoordinate(latitude = 46.0, longitude = 6.0),
                second = PhoneMapCoordinate(latitude = 46.1, longitude = 6.1),
            ).moveEndpoint(
                index = 0,
                point = PhoneMapCoordinate(latitude = 46.2, longitude = 6.1),
            ),
        )
    }

    @Test
    fun measurementHandleOutsideTouchTargetIsIgnored() {
        assertEquals(
            null,
            phoneMapMeasurementHandleIndex(
                first = PhoneMapScreenPoint(x = 100f, y = 100f),
                second = PhoneMapScreenPoint(x = 220f, y = 220f),
                x = 130f,
                y = 100f,
                maxDistancePx = 16f,
            ),
        )
    }
}
