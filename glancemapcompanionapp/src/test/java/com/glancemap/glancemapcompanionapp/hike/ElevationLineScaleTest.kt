package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.ui.graphics.StrokeJoin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ElevationLineScaleTest {
    private val scale = ElevationLineScale(lowest = 370.0, highest = 540.0, top = 90f, bottom = 186f, lineWidth = 8f)

    @Test
    fun theLowestPointLeavesRoomForHalfTheLine() {
        assertEquals(182f, scale.y(370.0), 0.001f)
    }

    @Test
    fun theHighestPointStaysAtTheTop() {
        assertEquals(90f, scale.y(540.0), 0.001f)
    }

    @Test
    fun aRoundCorneredLineStaysAboveTheBottomEdgeThroughASharpDip() {
        val stroke = elevationLineStroke(8f)

        assertEquals(StrokeJoin.Round, stroke.join)
        listOf(378.0, 370.0, 378.5, 371.0, 540.0).forEach { height ->
            assertTrue(scale.y(height) + stroke.width / 2f <= 186f)
        }
    }

    @Test
    fun aFlatRouteLiesOnTheBottomEdge() {
        val flat = ElevationLineScale(lowest = 400.0, highest = 400.0, top = 90f, bottom = 186f, lineWidth = 8f)

        assertEquals(182f, flat.y(400.0), 0.001f)
    }
}
