package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingSample
import com.glancemap.glancemapwearos.presentation.features.navigate.NavigationRotationTarget
import com.glancemap.glancemapwearos.presentation.features.navigate.angleDeltaDeg
import com.glancemap.glancemapwearos.presentation.features.navigate.resolveHeadingAnimationDelta
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TurnPlaybackTest {
    @Test
    fun aRecordedTurnIsDrawnMuchMoreEvenlyWithoutFallingBehind() {
        val before = replay(playBack = false)
        val after = replay(playBack = true)

        val beforeUneven = before.evenness()
        val afterUneven = after.evenness()
        assertTrue("before $beforeUneven", requireNotNull(beforeUneven.typicalPct) > 25.0)
        assertTrue("after $afterUneven", requireNotNull(afterUneven.typicalPct) < 10.0)
        assertTrue("after $afterUneven", requireNotNull(afterUneven.worstTenthPct) < 30.0)
        // The turn is over at the end of the recording: both must have arrived at the same heading.
        assertEquals(before.turnedDeg, after.turnedDeg, 1.0)
        // Up to 160 degrees a second: three degrees are less than 20 ms.
        assertTrue(largestDifference(before, after) < 3.0)
    }

    @Test
    fun aSteadyTurnThroughNorthKeepsItsSpeed() {
        val samples = List(8) { sample(index = it, headingDeg = (356f + it * 2f) % 360f) }
        val playback = TurnPlayback()
        val first = requireNotNull(playback.headingAt(samples, 140.0))
        val second = requireNotNull(playback.headingAt(samples, 150.0))
        assertEquals(1f, angleDeltaDeg(second, first), 0.05f)
    }

    @Test
    fun smallAndBigStepsBecomeEven() {
        var headingDeg = 90f
        val samples =
            List(8) { index ->
                headingDeg += if (index % 2 == 0) 1f else 3f
                sample(index, headingDeg)
            }
        val playback = TurnPlayback()
        val headings = (0..4).map { requireNotNull(playback.headingAt(samples, 130.0 + it * 10.0)) }
        headings.zipWithNext { earlier, later -> assertEquals(1f, angleDeltaDeg(later, earlier), 0.05f) }
    }

    @Test
    fun aLateSampleIsBridgedOnlyForAMoment() {
        val samples = List(8) { sample(index = it, headingDeg = 100f + it * 4f) }
        val playback = TurnPlayback()
        val late = requireNotNull(playback.headingAt(samples, 230.0))
        assertEquals(samples.last().headingDeg, late, 0.1f)
        assertNull(playback.headingAt(samples, 400.0))
    }

    @Test
    fun tooFewSamplesAreNotPlayedBack() {
        assertNull(TurnPlayback().headingAt(emptyList(), 50.0))
        assertNull(TurnPlayback().headingAt(List(3) { sample(it, it * 2f) }, 70.0))
    }

    @Test
    fun aStepIsLimitedLikeEveryOtherRotation() {
        assertEquals(10f, resolveTurnPlaybackDelta(diffDeg = 90f, frameDeltaMs = 17f, maxStepDeg = 10f), 0f)
        assertEquals(-10f, resolveTurnPlaybackDelta(diffDeg = -90f, frameDeltaMs = 17f, maxStepDeg = 10f), 0f)
    }

    /** The rotation loop at 60 frames a second, with a state for each sample as during a published turn. */
    private fun replay(playBack: Boolean): TurnSteps {
        val samples = RecordedTurn.samples
        val follower = NavigateTurnFollower(clockOffsetNanos = { 0L })
        val drawn = TurnSteps()
        var displayedDeg = samples.first().headingDeg
        var frameAtMs = samples[8].arrivedAtMs.toDouble()
        while (frameAtMs < samples.last().arrivedAtMs) {
            val arrived = samples.filter { it.arrivedAtMs <= frameAtMs }.takeLast(8)
            val live = NavigationRotationTarget(arrived.last().headingDeg)
            val target =
                follower.follow(live, live.headingDeg, arrived.takeIf { playBack }, (frameAtMs * 1_000_000).toLong())
            val diffDeg = angleDeltaDeg(target.headingDeg, displayedDeg)
            displayedDeg +=
                if (target.playsBackTurn) {
                    resolveTurnPlaybackDelta(diffDeg, FRAME_MS, maxStepDeg = 20f)
                } else {
                    resolveHeadingAnimationDelta(diffDeg, true, FRAME_MS, responsiveRotation = true)
                }
            drawn.add(frameAtMs, displayedDeg)
            frameAtMs += FRAME_MS
        }
        return drawn
    }

    private fun largestDifference(
        first: TurnSteps,
        second: TurnSteps,
    ): Double =
        first.headings
            .zip(second.headings) { a, b -> abs(a - b) }
            .drop(10)
            .max()

    private fun sample(
        index: Int,
        headingDeg: Float,
    ) = CompassHeadingSample(headingDeg, measuredAtMs = index * 20L, arrivedAtMs = index * 20L + 10L)

    private companion object {
        const val FRAME_MS = 16.666_667f
    }
}
