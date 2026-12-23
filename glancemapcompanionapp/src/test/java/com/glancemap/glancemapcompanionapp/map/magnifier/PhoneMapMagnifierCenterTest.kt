package com.glancemap.glancemapcompanionapp.map.magnifier

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PhoneMapMagnifierCenterTest {
    private val map = Size(360f, 640f)

    @Test
    fun theBubbleIsAboveTheFingerAndInsideTheMap() {
        assertEquals(Offset(180f, 202f), center(Offset(180f, 300f)))
        assertEquals(Offset(70f, 202f), center(Offset(5f, 300f)))
        assertEquals(Offset(290f, 202f), center(Offset(355f, 300f)))
    }

    @Test
    fun nearTheTopItGoesBelowTheFinger() {
        assertEquals(Offset(180f, 138f), center(Offset(180f, 40f)))
    }

    @Test
    fun onAMapTooLowForEitherItGoesBeside() {
        val low = Size(360f, 200f)
        assertEquals(Offset(198f, 100f), center(Offset(100f, 100f), low))
        assertEquals(Offset(202f, 100f), center(Offset(300f, 100f), low))
    }

    @Test
    fun itNeverCoversWhatItShows() {
        val reach = RADIUS + RADIUS / 2.5f
        listOf(map, Size(360f, 200f), Size(200f, 90f)).forEach { size ->
            for (x in 0..size.width.toInt() step 10) {
                for (y in 0..size.height.toInt() step 10) {
                    val finger = Offset(x.toFloat(), y.toFloat())
                    val away = center(finger, size) - finger
                    assertTrue("$finger on $size", maxOf(abs(away.x), abs(away.y)) > reach)
                }
            }
        }
    }

    private fun center(
        finger: Offset,
        size: Size = map,
    ) = phoneMapMagnifierCenter(finger, size, room = RADIUS + 4f, distance = 98f)

    private companion object {
        const val RADIUS = 66f
    }
}
