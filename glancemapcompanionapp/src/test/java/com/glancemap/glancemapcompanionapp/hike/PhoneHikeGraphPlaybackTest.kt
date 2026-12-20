package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.ZoneId

class PhoneHikeGraphPlaybackTest {
    private var now = 0L
    private val controller = ActivityPlaybackController(ActivityPlaybackClock { now })
    private val model =
        PhoneHikeRouteModel(
            hikeRoute(
                listOf(1_000L, 61_000L, 121_000L).mapIndexed { index, time ->
                    TrailPoint(GeoPoint(46.0, 11.0 + index * 0.01), timestampMillis = time)
                },
            ),
        )
    private val plan = PhoneHikePlan(model.route.id)
    private val planned = PhoneHikeTimeline(model, plan)
    private val inputs =
        PhoneHikeGraphInputs(model, plan, planned, 42.0, null, null, ZoneId.of("UTC"), true, emptyList())

    private fun open(): PhoneHikeGraphPlayback {
        controller.play("a", activityPlaybackTimeline(model, planned, null))
        return controller.graphPlayback(requireNotNull(controller.run))
    }

    @Test
    fun tappingTheGraphSeeksPlaybackToThatPlace() {
        val graph = open()

        graph.seek(planned.totalSeconds / 2)

        assertEquals(0.5, controller.clock.shownProgress, 0.01)
        assertEquals(planned.totalSeconds / 2, graph.cursorSeconds, planned.totalSeconds * 0.01)
    }

    @Test
    fun theGraphCursorFollowsPlayback() {
        val graph = open()
        controller.clock.start()

        now += controller.clock.state.lengthSeconds * 250_000_000L
        controller.clock.tick()

        assertEquals(0.25, controller.clock.shownProgress, 1e-6)
        assertEquals(planned.totalSeconds / 4, graph.cursorSeconds, planned.totalSeconds * 0.01)
        val drawn = inputs.copy(playback = graph).withPlaybackCursor()
        assertEquals(planned.totalSeconds / 4, drawn.selectedSeconds, planned.totalSeconds * 0.01)
    }

    @Test
    fun withPlaybackClosedTheGraphIsUnchanged() {
        assertNull(inputs.playback)
        assertSame(inputs, inputs.withPlaybackCursor())
    }
}
