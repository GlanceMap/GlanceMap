package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingProvenance
import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingSample
import com.glancemap.glancemapwearos.domain.sensors.CompassProviderType
import com.glancemap.glancemapwearos.domain.sensors.CompassRelativeMotionSample
import com.glancemap.glancemapwearos.presentation.features.navigate.NavigationRotationTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigateTurnFollowerTest {
    private val follower = NavigateTurnFollower(clockOffsetNanos = { 5_000L * NANOS_PER_MS })
    private val samples =
        List(8) { CompassHeadingSample(100f + it * 3f, 5_000L + it * 20L, 5_010L + it * 20L) }
    private val liveHeadingDeg = samples.last().headingDeg

    @Test
    fun aTurnFollowsTheSensorTimes() {
        val target = follow(NavigationRotationTarget(liveHeadingDeg))
        assertTrue(target.playsBackTurn)
        assertTrue(target.headingDeg in 100f..liveHeadingDeg)
        assertNotEquals(liveHeadingDeg, target.headingDeg)
    }

    @Test
    fun withoutATurnTheLiveHeadingStays() {
        val live = NavigationRotationTarget(liveHeadingDeg)
        assertEquals(live, follow(live, turnSamples = null))
        assertEquals(live, follow(live, turnSamples = emptyList()))
    }

    @Test
    fun wakeMagneticAndHeldTargetsAreNeverReplaced() {
        val provenance = CompassHeadingProvenance(CompassProviderType.GOOGLE_FUSED, generation = 1L)
        val relative = CompassRelativeMotionSample(20f, 0.9f, atElapsedMs = 5_150L, provenance = provenance)
        listOf(
            NavigationRotationTarget(liveHeadingDeg, maxVisualStepDeg = 10f),
            NavigationRotationTarget(liveHeadingDeg, recordsWakeReleaseStep = true),
            NavigationRotationTarget(liveHeadingDeg, relativeMotionSample = relative),
            NavigationRotationTarget(liveHeadingDeg - 30f),
        ).forEach { target ->
            assertEquals(target, follow(target))
            assertFalse(follow(target).playsBackTurn)
        }
    }

    private fun follow(
        target: NavigationRotationTarget,
        turnSamples: List<CompassHeadingSample>? = samples,
    ) = follower.follow(target, liveHeadingDeg, turnSamples, frameTimeNanos = 155L * NANOS_PER_MS)

    private companion object {
        const val NANOS_PER_MS = 1_000_000L
    }
}
