package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

class WeatherMapShapesTest {
    @Test
    fun `a shower becomes one closed outline around its wet points`() {
        val shapes =
            testForecast { _, row, column -> if (row in 2..3 && column in 2..4) rain(5.0) else WeatherMapCondition.DRY }
                .shapes(0)

        assertEquals(listOf(WeatherMapLevel.LIGHT, WeatherMapLevel.MODERATE), shapes.shapes.map { it.level })
        val light =
            shapes.shapes
                .first()
                .polygons
                .single()
        assertTrue(light.holes.isEmpty())
        assertTrue(light.outline.surrounds(GeoPoint(47.05, 11.06)))
        assertFalse(light.outline.surrounds(GeoPoint(47.0, 11.0)))
    }

    @Test
    fun `a dry gap inside rain is a hole`() {
        val shapes =
            testForecast(testGrid(9, 9)) { _, row, column ->
                if (row in 3..5 && column in 3..5) WeatherMapCondition.DRY else rain(1.0)
            }.shapes(0)

        val polygon =
            shapes.shapes
                .single()
                .polygons
                .single()
        val hole = polygon.holes.single()
        assertTrue(hole.surrounds(GeoPoint(47.08, 11.08)))
        assertFalse(hole.surrounds(GeoPoint(47.02, 11.02)))
    }

    @Test
    fun `an island inside a gap is its own outline`() {
        val shapes =
            testForecast(testGrid(11, 11)) { _, row, column ->
                val ring = maxOf(abs(row - 5), abs(column - 5))
                if (ring in 1..3) WeatherMapCondition.DRY else rain(1.0)
            }.shapes(0)

        val polygons = shapes.shapes.single().polygons
        assertEquals(2, polygons.size)
        assertEquals(listOf(0, 1), polygons.map { it.holes.size }.sorted())
    }

    @Test
    fun `rain everywhere fills the area up to its edge`() {
        val forecast = testForecast { _, _, _ -> rain(1.0) }
        val outline =
            forecast
                .shapes(0)
                .shapes
                .single()
                .polygons
                .single()
                .outline

        assertEquals(forecast.grid.area.north, outline.maxOf { it.latitude }, 1e-9)
        assertEquals(forecast.grid.area.west, outline.minOf { it.longitude }, 1e-9)
    }

    @Test
    fun `dry weather draws nothing`() {
        assertTrue(testForecast { _, _, _ -> WeatherMapCondition.DRY }.shapes(0).shapes.isEmpty())
    }

    @Test
    fun `rain and snow meet without covering the same ground`() {
        val shapes =
            testForecast { _, _, column -> if (column < 4) rain(2.0) else snow(2.0) }
                .shapes(0)
                .shapes
                .associateBy { it.kind }

        val rain = requireNotNull(shapes[WeatherMapKind.RAIN]).polygons.single()
        val snow = requireNotNull(shapes[WeatherMapKind.SNOW]).polygons.single()
        val overlap = rain.outline.maxOf { it.longitude } - snow.outline.minOf { it.longitude }
        assertEquals(0.0, overlap, 1e-9)
    }

    @Test
    fun `what is drawn matches the forecast at any place`() {
        val random = Random(7)
        repeat(40) { round ->
            val values = List(8 * 9) { if (random.nextInt(3) == 0) random.nextDouble(0.5, 12.0) else 0.0 }
            val forecast =
                testForecast(testGrid(8, 9), frames = 1) { _, row, column ->
                    values[row * 9 + column].let { if (it > 0.0) rain(it) else WeatherMapCondition.DRY }
                }
            val light =
                forecast
                    .shapes(0)
                    .shapes
                    .filter { it.level == WeatherMapLevel.LIGHT }
                    .flatMap { it.polygons }
            var wrong = 0
            var checked = 0
            repeat(400) {
                val point = GeoPoint(random.nextDouble(47.0, 47.14), random.nextDouble(11.0, 11.16))
                // Rounded corners may move an outline a little, so only places clear of any outline count.
                val clear =
                    light.all { polygon ->
                        (polygon.holes + listOf(polygon.outline)).all { ring ->
                            ring.all { hypot(it.latitude - point.latitude, it.longitude - point.longitude) > 0.004 }
                        }
                    }
                if (clear) {
                    checked++
                    val drawn =
                        light.any { patch ->
                            patch.outline.surrounds(point) && patch.holes.none { it.surrounds(point) }
                        }
                    val wet = requireNotNull(forecast.conditionAt(point, TEST_START_SECONDS)).isWet
                    if (drawn != wet) wrong++
                }
            }
            assertTrue("round $round checked $checked", checked > 20)
            assertEquals("round $round of $checked", 0, wrong)
        }
    }

    @Test
    fun `an unchanged frame is equal and another is not`() {
        val forecast = testForecast { _, _, _ -> rain(1.0) }

        assertEquals(forecast.shapes(1), forecast.shapes(1))
        assertFalse(forecast.shapes(1) == forecast.shapes(2))
    }

    private fun List<GeoPoint>.surrounds(point: GeoPoint): Boolean =
        ContourRing(map { ContourPoint(it.latitude, it.longitude) })
            .contains(ContourPoint(point.latitude, point.longitude))
}
