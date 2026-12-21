package com.glancemap.glancemapcompanionapp.hike

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapMode
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.guidance.TrailGuidanceEtaConfig
import com.glancemap.trailcore.profile.TrailPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class ActivityPlaybackControlsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private class Map3d : ActivityPlaybackView {
        override var is3d = false
        override val supports3d = true

        override fun save() = ActivityPlaybackSavedView(false, PhoneMapCameraSnapshot(46.0, 11.0, 12.0), 0.0, PhoneMapMode())

        override fun show(
            in3d: Boolean,
            center: GeoPoint?,
            rangeMeters: Double,
        ) {
            is3d = in3d
        }

        override fun restore(saved: ActivityPlaybackSavedView) = Unit

        override fun detachFromLocation() = Unit
    }

    private val points =
        listOf(TrailPoint(GeoPoint(46.0, 11.0), 100.0), TrailPoint(GeoPoint(46.0, 11.05), 400.0))
    private val model =
        PhoneHikeRouteModel(PhoneHikeRoute("route", "track", "Route", points, 0.0, TrailGuidanceEtaConfig(1.2)))
    private val hikePlan = PhoneHikePlan(model.route.id)
    private val timeline = PhoneHikeTimeline(model, hikePlan)
    private val controller = ActivityPlaybackController().apply { view = Map3d() }

    private fun show() {
        composeRule.setContent {
            MaterialTheme {
                // A 360 dp phone less the panel's side padding, in the Activity panel's order.
                Column(Modifier.width(336.dp).testTag("panel")) {
                    val playback =
                        rememberActivityPlayback(
                            controller,
                            ActivityPlaybackPlan(model, timeline, null),
                            ZoneId.of("UTC"),
                        )
                    PhoneHikeGraph(
                        PhoneHikeGraphInputs(
                            model,
                            hikePlan,
                            timeline,
                            0.0,
                            null,
                            null,
                            ZoneId.of("UTC"),
                            true,
                            emptyList(),
                            playback = playback.graph,
                        ),
                    ) {}
                    playback.panel()
                    PhoneHikeStartHandle(
                        label = "Start 22:24",
                        shift = PhoneHikeStartShift({}, {}),
                        onBestStart = {},
                        play = playback.play,
                    )
                    playback.controls()
                }
            }
        }
    }

    @Test
    fun playOpensPlaybackThenPausesAndTheControlsFitOneRow() {
        show()
        composeRule.onNodeWithTag("hike-play-activity").assertWidthIsEqualTo(40.dp).performClick()
        composeRule.waitForIdle()
        assertNotNull(controller.run)
        assertTrue(controller.clock.isPlaying)

        val row = composeRule.onNodeWithTag("panel").getUnclippedBoundsInRoot()
        val short = composeRule.onNodeWithText("15 s").getUnclippedBoundsInRoot()
        val long = composeRule.onNodeWithText("30 s").getUnclippedBoundsInRoot()
        val chip3d = composeRule.onNodeWithText("3D").getUnclippedBoundsInRoot()
        val close = composeRule.onNodeWithContentDescription("Close").getUnclippedBoundsInRoot()
        val strip = composeRule.onNodeWithTag("hike-start-handle").getUnclippedBoundsInRoot()
        assertEquals(short.top, long.top)
        assertTrue(chip3d.top < short.bottom && short.top < chip3d.bottom)
        assertTrue(chip3d.right <= close.left)
        assertTrue(close.right <= row.right)
        assertTrue("the controls sit under the start strip", short.top >= strip.bottom)
        assertTrue("the flyover opens in 2D", controller.view?.is3d == false)

        composeRule.onNodeWithTag("hike-play-activity").performClick()
        composeRule.waitForIdle()
        assertFalse(controller.clock.isPlaying)
        assertNotNull(controller.run)
    }

    @Test
    fun playMirrorsFindBestStartOnTheStartStrip() {
        show()

        val strip = composeRule.onNodeWithTag("hike-start-handle").getUnclippedBoundsInRoot()
        val play = composeRule.onNodeWithTag("hike-play-activity").getUnclippedBoundsInRoot()
        val best = composeRule.onNodeWithTag("hike-best-start-button").getUnclippedBoundsInRoot()
        composeRule.onNodeWithTag("hike-play-activity").assertWidthIsEqualTo(40.dp)
        assertEquals(strip.left, play.left)
        assertEquals(strip.right, best.right)
        assertEquals(play.top, best.top)
        // The quarter-hour arrows sit inside the track's two ends, between Play and Find best start.
        val earlier = composeRule.onNodeWithContentDescription("Start 15 minutes earlier").getUnclippedBoundsInRoot()
        val later = composeRule.onNodeWithContentDescription("Start 15 minutes later").getUnclippedBoundsInRoot()
        assertTrue(earlier.left >= play.right && earlier.left - play.right <= 8.dp)
        assertTrue(later.right <= best.left && best.left - later.right <= 8.dp)
        assertTrue(earlier.right - earlier.left >= 48.dp && later.right - later.left >= 48.dp)
    }

    @Test
    fun theGraphSeeksPlayback() {
        show()
        composeRule.onNodeWithTag("hike-play-activity").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hike-profile").performSemanticsAction(SemanticsActions.SetProgress) {
            it((timeline.totalSeconds / 2).toFloat())
        }
        composeRule.waitForIdle()

        assertEquals(0.5, controller.clock.shownProgress, 0.02)
    }
}
