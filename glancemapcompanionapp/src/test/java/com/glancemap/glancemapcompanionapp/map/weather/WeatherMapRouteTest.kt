package com.glancemap.glancemapcompanionapp.map.weather

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
    fun `a break in the rain adds no distance but keeps the spell going`() {
        val steps =
            listOf(
                WeatherMapStep(0, 0.0, rain(1.0)),
                WeatherMapStep(600, 100.0, rain(1.0)),
                WeatherMapStep(1_200, 100.0, rain(1.0)),
                WeatherMapStep(1_800, 200.0, dry),
            )

        assertEquals(listOf(WeatherMapStretch(WeatherMapKind.RAIN, 0.0, 200.0)), weatherMapStretches(steps))
        assertEquals(WeatherMapOutlook.Wet(WeatherMapKind.RAIN, 0, 1_800, more = false), weatherMapOutlook(steps))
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

    @Test
    fun `the outlook is the first weather still ahead, named after its worst`() {
        val steps = steps(rain(1.0), dry, dry, dry, rain(1.0), storm, dry, dry, dry, snow(1.0), dry)

        assertEquals(WeatherMapOutlook.Wet(WeatherMapKind.RAIN, 0, 600, more = true), weatherMapOutlook(steps))
        assertEquals(
            WeatherMapOutlook.Wet(WeatherMapKind.STORM, 2_400, 3_600, more = true),
            weatherMapOutlook(steps, fromEpochSeconds = 600),
        )
        assertEquals(
            WeatherMapOutlook.Wet(WeatherMapKind.SNOW, 5_400, 6_000, more = false),
            weatherMapOutlook(steps, fromEpochSeconds = 5_500),
        )
    }

    @Test
    fun `showers a few minutes apart are one spell`() {
        val steps = steps(rain(1.0), dry, dry, rain(1.0), dry)

        assertEquals(WeatherMapOutlook.Wet(WeatherMapKind.RAIN, 0, 2_400, more = false), weatherMapOutlook(steps))
    }

    @Test
    fun `dry is only promised as far as the forecast reaches`() {
        assertEquals(WeatherMapOutlook.Dry(1_200, complete = true), weatherMapOutlook(steps(dry, dry, dry)))
        assertEquals(WeatherMapOutlook.Dry(1_200, complete = false), weatherMapOutlook(steps(dry, dry, null, null)))
        assertNull(weatherMapOutlook(steps(null, null, null)))
        assertNull(weatherMapOutlook(steps(dry, dry), fromEpochSeconds = 9_999))
    }

    @Test
    fun `one place gets a step for every frame up to the forecast's end`() {
        val start = TEST_START_SECONDS
        val forecast = testForecast(frames = 3) { frame, _, _ -> if (frame == 1) rain(2.0) else dry }

        val steps = forecast.stepsAt(GeoPoint(47.05, 11.05))

        assertEquals(4, steps.size)
        assertEquals(
            WeatherMapOutlook.Wet(WeatherMapKind.RAIN, start + 900, start + 1_800, more = false),
            weatherMapOutlook(steps),
        )
    }

    /** Ten minutes and 100 m apart. */
    private fun steps(vararg conditions: WeatherMapCondition?): List<WeatherMapStep> {
        val all = conditions.toList()
        return all.mapIndexed { index, condition -> WeatherMapStep(index * 600L, index * 100.0, condition) }
    }

    private val dry = WeatherMapCondition.DRY
    private val storm = WeatherMapCondition(WeatherMapKind.STORM, 3.0)
    private val track = (0..3).map { TrailPoint(GeoPoint(47.0, 11.0 + it * 0.01)) }
    private val distances = listOf(0.0, 100.0, 200.0, 300.0)
}
