package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.presentation.features.navigate.NavMode
import org.junit.Assert.assertEquals
import org.junit.Test

class NavigateRenderedAnglesTest {
    private val angles = NavigateRenderedAngles(initialHeadingDeg = 0f)

    @Test
    fun northFollowsEveryFrameOfATurnWhileTheScreenIsUpdatedEvery40Ms() {
        val screenSteps = mutableListOf<Float>()
        repeat(7) { frame ->
            val headingDeg = frame * 2f
            angles.onFrame(headingDeg, -headingDeg, nowElapsedMs = 1_000L + frame * 16L, force = false)

            assertEquals(-headingDeg, angles.northRotationDeg(NavMode.COMPASS_FOLLOW), 0f)
            screenSteps += angles.mapRotationDeg
        }

        assertEquals(listOf(0f, 0f, 0f, -6f, -6f, -6f, -12f), screenSteps.map { it + 0f })
        assertEquals(12f, angles.headingDeg, 0f)
    }

    @Test
    fun northComesFromTheHeadingWithTheMapNorthUpAndFromTheMapOtherwise() {
        angles.onFrame(headingDeg = 90f, mapRotationDeg = 0f, nowElapsedMs = 1_000L, force = false)

        assertEquals(-90f, angles.northRotationDeg(NavMode.NORTH_UP_FOLLOW), 0f)
        assertEquals(0f, angles.northRotationDeg(NavMode.PANNING) + 0f, 0f)
    }

    @Test
    fun aForcedFrameReachesTheScreenAtOnce() {
        angles.onFrame(headingDeg = 10f, mapRotationDeg = -10f, nowElapsedMs = 1_000L, force = false)
        angles.onFrame(headingDeg = 20f, mapRotationDeg = -20f, nowElapsedMs = 1_001L, force = true)

        assertEquals(20f, angles.headingDeg, 0f)
        assertEquals(-20f, angles.mapRotationDeg, 0f)
    }
}
