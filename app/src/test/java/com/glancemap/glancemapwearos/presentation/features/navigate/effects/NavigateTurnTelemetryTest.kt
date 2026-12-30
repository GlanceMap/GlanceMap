package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingSample
import com.glancemap.glancemapwearos.presentation.features.navigate.NavMode
import com.glancemap.glancemapwearos.presentation.features.navigate.NavigationRotationTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigateTurnTelemetryTest {
    private val lines = mutableListOf<String>()
    private var capturing = true
    private val telemetry = NavigateTurnTelemetry(NavMode.COMPASS_FOLLOW, { capturing }, lines::add)
    private var frame = 0

    @Test
    fun aFullTurnWritesOneLine() {
        turn(frames = 121, stepDeg = 3f)
        val line = lines.single()
        listOf("turnedDeg=360", "durationMs=2000", "peakDegPerSec=180", "frames=121", "lateFrames=0", "unevenPct=0")
            .forEach { assertTrue("$it in $line", "$it " in line) }
        assertTrue(line, "playedBackFrames=121 " in line && "samples=121 " in line)
        assertTrue(line, line.endsWith("sensorDelayMs=25"))
    }

    @Test
    fun aSmallMovementOrNoCaptureWritesNothing() {
        turn(frames = 12, stepDeg = 3f)
        capturing = false
        turn(frames = 121, stepDeg = 3f)
        assertEquals(emptyList<String>(), lines)
    }

    @Test
    fun unevenStepsAreMeasuredAgainstTheSpeedAroundThem() {
        val steps = TurnSteps()
        var headingDeg = 0f
        repeat(100) {
            headingDeg += if (it % 2 == 0) 1.5f else 4.5f
            steps.add(it * 20.0, headingDeg)
        }
        val evenness = steps.evenness()
        assertEquals(50.0, requireNotNull(evenness.typicalPct), 1.0)
        assertEquals(150.0, requireNotNull(evenness.peakDegPerSec), 1.0)
    }

    private fun turn(
        frames: Int,
        stepDeg: Float,
    ) {
        repeat(frames) { draw(turning = true, headingDeg = (350f + it * stepDeg) % 360f) }
        draw(turning = false, headingDeg = 0f)
    }

    private fun draw(
        turning: Boolean,
        headingDeg: Float,
    ) {
        frame += 1
        telemetry.onFrame(
            turning = turning,
            frameTimeNanos = frame * 1_000_000_000L / 60,
            displayedHeadingDeg = headingDeg,
            target = NavigationRotationTarget(headingDeg, playsBackTurn = true),
            turnSamples = listOf(CompassHeadingSample(headingDeg, frame * 20L, frame * 20L + 25L)),
        )
    }
}
