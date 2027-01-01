package com.glancemap.glancemapcompanionapp.map.magnifier

import android.content.Context
import android.graphics.Color
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapMagnifierTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()
    private var armed = true
    private val state = PhoneMapMagnifierState { armed }
    private var map: GreenMap? = null

    @Test
    fun aHeldFingerOpensItFollowsAndEndsTheMapsOwnGesture() {
        setMap()
        compose.onNodeWithTag("map").performTouchInput {
            down(center)
            advanceEventTime(1_000)
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { assertNotNull(state.finger) }
        compose.onNodeWithTag("map").performTouchInput { moveBy(Offset(40f, 0f)) }
        val map = compose.onNodeWithTag("map").fetchSemanticsNode()
        val center = map.size.width / 2f
        compose.runOnIdle { assertEquals(center + 40f, state.finger!!.x, 1f) }
        compose.onNodeWithTag("map").performTouchInput { up() }
        compose.runOnIdle {
            assertNull(state.finger)
            assertEquals(listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_CANCEL), this.map!!.actions)
        }
    }

    @Test
    fun aDragOrASwitchedOffMagnifierLeavesTheMapItsGesture() {
        setMap()
        compose.onNodeWithTag("map").performTouchInput {
            down(center)
            moveBy(Offset(200f, 0f))
            advanceEventTime(1_000)
            up()
        }
        compose.runOnIdle {
            assertEquals(MotionEvent.ACTION_UP, map!!.actions.last())
            armed = false
        }
        compose.onNodeWithTag("map").performTouchInput {
            down(center)
            advanceEventTime(1_000)
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.runOnIdle { assertNull(state.finger) }
        compose.onNodeWithTag("map").performTouchInput { up() }
    }

    @Test
    fun thePictureHasTheMapsSurfaceAndWhatIsDrawnOverIt() {
        setMap()
        compose.waitUntil(5_000) { map?.drawn == true }
        val view = requireNotNull(map)
        val position = IntArray(2)
        val picture =
            runBlocking {
                withContext(Dispatchers.Main) {
                    view.getLocationInWindow(position)
                    val center = Offset(position[0] + view.width / 2f, position[1] + view.height / 2f)
                    requireNotNull(phoneMapMagnifierCamera(view, PICTURE_PX)).copyAround(center)
                }
            }
        val pixels = requireNotNull(picture).asAndroidBitmap()
        assertEquals(Color.BLUE, pixels.getPixel(PICTURE_PX / 2, PICTURE_PX / 2))
        assertEquals(Color.GREEN, pixels.getPixel(2, 2))
    }

    private fun setMap() {
        compose.setContent {
            Box(Modifier.fillMaxSize().phoneMapMagnifierBubble(state).testTag("map")) {
                Box(Modifier.fillMaxSize().phoneMapMagnifierGesture(state)) {
                    AndroidView({ GreenMap(it).also { view -> map = view } }, Modifier.fillMaxSize())
                }
                Box(Modifier.align(Alignment.Center).size(8.dp).background(androidx.compose.ui.graphics.Color.Blue))
            }
        }
        compose.waitForIdle()
    }

    /** Draws on its own surface, as the online, MBTiles and 3D maps do. */
    private class GreenMap(
        context: Context,
    ) : SurfaceView(context),
        SurfaceHolder.Callback {
        val actions = mutableListOf<Int>()

        @Volatile
        var drawn = false

        init {
            holder.addCallback(this)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked != MotionEvent.ACTION_MOVE) actions += event.actionMasked
            return true
        }

        override fun surfaceCreated(holder: SurfaceHolder) = Unit

        override fun surfaceChanged(
            holder: SurfaceHolder,
            format: Int,
            width: Int,
            height: Int,
        ) {
            val canvas = holder.lockCanvas()
            canvas.drawColor(Color.GREEN)
            holder.unlockCanvasAndPost(canvas)
            drawn = true
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
    }

    private companion object {
        const val PICTURE_PX = 160
    }
}
