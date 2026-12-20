package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityPlaybackControllerTest {
    private class FakeView(
        override var is3d: Boolean = false,
        override var supports3d: Boolean = true,
    ) : ActivityPlaybackView {
        val before = ActivityPlaybackSavedView(is3d, PhoneMapCameraSnapshot(45.0, 6.0, 12.0), 20.0, PhoneMapMode())
        var restored: ActivityPlaybackSavedView? = null
        var detached = 0
        var shownAt: GeoPoint? = null
        var covered = true
        var onlineAsked = 0

        override fun covers(timeline: ActivityPlaybackTimeline) = covered

        override fun useOnlineMap() {
            onlineAsked++
        }

        override fun save() = before

        override fun show(
            in3d: Boolean,
            center: GeoPoint?,
            rangeMeters: Double,
        ) {
            is3d = in3d
            shownAt = center
        }

        override fun restore(saved: ActivityPlaybackSavedView) {
            restored = saved
            is3d = saved.is3d
        }

        override fun detachFromLocation() {
            detached++
        }
    }

    private var now = 0L
    private val controller = ActivityPlaybackController(ActivityPlaybackClock { now })
    private val timeline = recorded(1_000, 61_000, 121_000)

    private fun recorded(
        vararg times: Long,
        gapAt: Int = -1,
    ): ActivityPlaybackTimeline {
        val points =
            times.mapIndexed { index, time ->
                TrailPoint(
                    GeoPoint(46.0, 11.0 + index * 0.01),
                    startsNewSegment = index == gapAt,
                    timestampMillis = time,
                )
            }
        val model = PhoneHikeRouteModel(hikeRoute(points))
        return activityPlaybackTimeline(model, PhoneHikeTimeline(model, PhoneHikePlan(model.route.id)), null)
    }

    private fun attach(view: FakeView) = view.also { controller.view = it }

    @Test
    fun `playback stops waiting for 3D when the map went back to 2D by itself`() {
        val view = attach(FakeView())
        controller.play("a", timeline)
        controller.show(in3d = true)
        assertTrue(controller.isLoading3d)
        view.supports3d = false
        view.is3d = false

        controller.show(in3d = false)
        assertFalse(controller.isLoading3d)
        assertNotNull(controller.run)
    }

    @Test
    fun `the first play opens in 2D, the 3D chip opens 3D at the marker, and closing goes back`() {
        val view = attach(FakeView())
        controller.play("a", timeline)
        assertFalse(view.is3d)
        assertFalse(controller.isLoading3d)
        controller.show(in3d = true)

        assertTrue(view.is3d)
        assertTrue(controller.isLoading3d)
        assertEquals(GeoPoint(46.0, 11.0), view.shownAt)
        assertEquals(1, view.detached)
        controller.close("a")
        assertFalse(view.is3d)
        assertEquals(view.before, view.restored)
        assertNull(controller.run)
        assertFalse(controller.isLoading3d)
    }

    @Test
    fun `an offline map without the track keeps the flyover in 2D and says so`() {
        val view = attach(FakeView().apply { covered = false })
        controller.play("a", timeline)
        controller.show(in3d = true)

        assertFalse(view.is3d)
        assertFalse(controller.isLoading3d)
        assertTrue(controller.isOutsideMap)
        assertNotNull(controller.run)
        controller.show(in3d = true)
        assertFalse(view.is3d)
        assertTrue(controller.isOutsideMap)

        controller.close("a")
        assertFalse(controller.isOutsideMap)
    }

    @Test
    fun `switching to the online map opens 3D once it is shown`() {
        val view = attach(FakeView().apply { covered = false })
        controller.play("a", timeline)
        controller.show(in3d = true)
        controller.useOnlineMap()
        assertEquals(1, view.onlineAsked)

        controller.onMapChanged()
        assertFalse("still the offline map", view.is3d)
        view.covered = true
        controller.onMapChanged()

        assertTrue(view.is3d)
        assertTrue(controller.isLoading3d)
        assertFalse(controller.isOutsideMap)
    }

    @Test
    fun `a map that covers the track is never asked to change`() {
        val view = attach(FakeView())
        controller.play("a", timeline)
        controller.show(in3d = true)
        controller.onMapChanged()

        assertTrue(view.is3d)
        assertFalse(controller.isOutsideMap)
        assertEquals(0, view.onlineAsked)
    }

    @Test
    fun `a 3D view stays open and gets its own camera back`() {
        val view = attach(FakeView(is3d = true))
        controller.play("a", timeline)
        assertFalse(controller.isLoading3d)
        controller.close("a")

        assertTrue(view.is3d)
        assertEquals(view.before, controller.restoring3d)
    }

    @Test
    fun `playing again keeps the view chosen during playback`() {
        val view = attach(FakeView())
        controller.play("a", timeline)
        controller.show(in3d = true)
        controller.clock.pause()
        controller.play("a", timeline)

        assertTrue(view.is3d)
        controller.close("a")
        assertEquals(view.before, view.restored)
    }

    @Test
    fun `a map without 3D, or a 3D view that fails, plays in 2D`() {
        val flat = attach(FakeView(supports3d = false))
        controller.play("a", timeline)
        assertFalse(flat.is3d)
        assertFalse(controller.isLoading3d)
        controller.close("a")

        val failing = attach(FakeView())
        controller.play("a", timeline)
        controller.show(in3d = true)
        controller.on3dReady(failed = true)
        assertFalse(failing.is3d)
        assertTrue(controller.has3dFailed)
        assertTrue(controller.clock.isPlaying)
    }

    @Test
    fun `a drag pauses the flyover, and Play or a seek on the graph follows the marker again`() {
        val view = attach(FakeView())
        controller.play("a", timeline)
        assertTrue(controller.isFlying)
        controller.stopFollowing()

        assertFalse(controller.isFlying)
        assertFalse(controller.clock.isPlaying)
        assertEquals(false, controller.frameAt(now, 0.0)?.isFollowing)
        controller.play("a", timeline)
        assertTrue(controller.isFlying)
        assertEquals(2, view.detached)

        controller.stopFollowing()
        val graph = controller.graphPlayback(requireNotNull(controller.run))
        graph.seek(graph.cursorSeconds)
        assertEquals(true, controller.frameAt(now, 0.0)?.isFollowing)
        assertFalse("a seek leaves the flyover paused", controller.clock.isPlaying)
        assertEquals(3, view.detached)

        controller.play("a", timeline)
        assertEquals("Play while following detaches nothing more", 3, view.detached)
    }

    @Test
    fun `playback stays open but shows no marker across a gap or while the route is hidden`() {
        controller.play("a", recorded(1_000, 61_000, 121_000, gapAt = 1))
        controller.clock.seek(0.25)
        assertNotNull(controller.frameAt(now, 0.0))
        assertNull(controller.frameAt(now, 0.0)?.position)
        controller.clock.seek(0.75)
        assertNotNull(controller.frameAt(now, 0.0)?.position)

        controller.isRouteOnMap = false
        assertNull(controller.frameAt(now, 0.0))
        assertNotNull(controller.run)
    }

    @Test
    fun `frames between ticks have their own place`() {
        controller.play("a", timeline)
        controller.clock.start()
        val places =
            (1..4).map {
                now += 16_000_000L
                requireNotNull(controller.frameAt(now, 0.016)?.position).distanceMeters
            }

        assertEquals(places.sorted().distinct(), places)
        assertEquals(0.0, controller.clock.shownProgress, 0.0)
    }

    @Test
    fun `closing the previous route keeps the one opened after it`() {
        controller.play("a", timeline)
        controller.play("b", timeline)
        controller.close("a")
        assertEquals("b", controller.run?.routeId)

        controller.close("b")
        assertNull(controller.run)
    }

    @Test
    fun `a changed plan keeps the place in the open route only`() {
        controller.play("a", timeline)
        controller.clock.seek(0.5)
        val changed = recorded(1_000, 2_000, 3_000)
        controller.update("b", changed)
        assertEquals(timeline, controller.run?.timeline)
        controller.update("a", changed)
        assertEquals(changed, controller.run?.timeline)
        assertEquals(0.5, controller.clock.shownProgress, 0.0)
    }
}
