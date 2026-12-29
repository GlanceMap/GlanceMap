package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

class WeatherMapRouteTest {
    @Test
    fun `each run of one kind of weather is one stretch`() {
        val steps = steps(null, rain(1.0), rain(3.0), snow(1.0), dry, rain(1.0), dry)

        assertEquals(
            listOf(
                WeatherMapStretch(WeatherMapKind.RAIN, 100.0, 300.0),
                WeatherMapStretch(WeatherMapKind.SNOW, 300.0, 400.0),
                WeatherMapStretch(WeatherMapKind.RAIN, 500.0, 600.0),
            ),
            weatherMapStretches(steps),
        )
    }

    @Test
    fun `a break in the rain adds no distance but keeps the stretch going`() {
        val steps =
            listOf(
                WeatherMapStep(0, 0.0, rain(1.0)),
                WeatherMapStep(600, 100.0, rain(1.0)),
                WeatherMapStep(1_200, 100.0, rain(1.0)),
                WeatherMapStep(1_800, 200.0, dry),
            )

        assertEquals(listOf(WeatherMapStretch(WeatherMapKind.RAIN, 0.0, 200.0)), weatherMapStretches(steps))
    }

    @Test
    fun `a stretch follows the track between its two distances`() {
        val lines = weatherMapLines(track, distances, WeatherMapStretch(WeatherMapKind.RAIN, 50.0, 150.0))

        val line = lines.single()
        assertEquals(listOf(11.005, 11.01, 11.015), line.map { (it.longitude * 1_000).roundToInt() / 1_000.0 })
    }

    @Test
    fun `a gap in the track is not joined`() {
        val broken = track.mapIndexed { index, point -> if (index == 2) point.copy(startsNewSegment = true) else point }

        val whole = WeatherMapStretch(WeatherMapKind.RAIN, 0.0, 200.0)
        val lines = weatherMapLines(broken, listOf(0.0, 100.0, 100.0, 200.0), whole)

        assertEquals(listOf(2, 2), lines.map { it.size })
    }

    @Test
    fun `a stretch outside the track has no line`() {
        assertTrue(weatherMapLines(track, distances, WeatherMapStretch(WeatherMapKind.RAIN, 300.0, 400.0)).isEmpty())
    }

    /** Ten minutes and 100 m apart. */
    private fun steps(vararg conditions: WeatherMapCondition?): List<WeatherMapStep> {
        val all = conditions.toList()
        return all.mapIndexed { index, condition -> WeatherMapStep(index * 600L, index * 100.0, condition) }
    }

    private val dry = WeatherMapCondition.DRY
    private val track = (0..3).map { TrailPoint(GeoPoint(47.0, 11.0 + it * 0.01)) }
    private val distances = listOf(0.0, 100.0, 200.0, 300.0)
}
