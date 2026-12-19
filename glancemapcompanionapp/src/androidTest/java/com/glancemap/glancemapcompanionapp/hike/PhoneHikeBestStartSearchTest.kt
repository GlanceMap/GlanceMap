package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.ZoneId
import java.util.Collections
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * The hike screen redraws every second and on each fix, building new Best start inputs each time. The dialog must
 * search once for equal inputs, search again after a real change, and keep the last list shown meanwhile.
 */
@RunWith(AndroidJUnit4::class)
class PhoneHikeBestStartSearchTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun searchesOnceAcrossRedrawsAndAgainAfterARealChange() {
        val points = listOf(TrailPoint(GeoPoint(46.0, 11.0), 100.0), TrailPoint(GeoPoint(46.0, 11.01), 200.0))
        val model = PhoneHikeRouteModel(PhoneHikeRoute("route", "track", "Route", points, 0.0, TrailGuidanceEtaConfig(1.2)))
        val plan = PhoneHikePlan(model.route.id)
        val timeline = PhoneHikeTimeline(model, plan)
        val lookup = PhoneHikeForecastLookup(model, plan, emptyList())
        val zone = ZoneId.of("UTC")
        val redraw = mutableIntStateOf(0)
        val departure = mutableStateOf(Instant.parse("2026-12-17T09:00:00Z"))
        val settings = mutableStateOf(PhoneHikeBestStartSettings())
        val searches = AtomicInteger()
        val release = AtomicReference(CountDownLatch(0))
        val frames = Collections.synchronizedSet(mutableSetOf<Int>())
        val shown = Collections.synchronizedList(mutableListOf<List<PhoneHikeStartOption>?>())
        composeRule.setContent {
            val frame = redraw.intValue
            val options =
                rememberPhoneHikeBestStarts(
                    PhoneHikeBestStartInputs.forDeparture(timeline, lookup, zone, departure.value),
                    settings.value,
                ) { _, _ ->
                    val search = searches.incrementAndGet()
                    release.get().await(5, TimeUnit.SECONDS)
                    listOf(option(search))
                }
            SideEffect {
                frames += frame
                shown += options
            }
        }
        composeRule.waitUntil { shown.lastOrNull() == listOf(option(1)) }

        repeat(5) {
            composeRule.runOnIdle { redraw.intValue++ }
            composeRule.waitForIdle()
        }
        // The same start a day later has the same time of day, so the options would not change either.
        composeRule.runOnIdle { departure.value = departure.value.plusSeconds(86_400) }
        composeRule.waitForIdle()
        assertEquals(1, searches.get())
        assertEquals(6, frames.size)

        release.set(CountDownLatch(1))
        composeRule.runOnIdle { departure.value = departure.value.plusSeconds(1_800) }
        composeRule.waitUntil { searches.get() == 2 }
        composeRule.runOnIdle { redraw.intValue++ }
        composeRule.waitForIdle()
        // While the new search runs the last list stays, never the spinner again.
        assertEquals(listOf(option(1)), shown.last())
        release.get().countDown()
        composeRule.waitUntil { shown.lastOrNull() == listOf(option(2)) }

        composeRule.runOnIdle { settings.value = settings.value.copy(days = 1) }
        composeRule.waitUntil { shown.lastOrNull() == listOf(option(3)) }
        assertEquals(3, searches.get())
        // The spinner (null) shows only before the first result.
        assertNull(shown.first())
        assertTrue(shown.dropWhile { it == null }.none { it == null })
    }

    private fun option(search: Int) = PhoneHikeStartOption(Instant.EPOCH, Instant.EPOCH, search.toDouble(), 0.0, null, emptyList())
}
