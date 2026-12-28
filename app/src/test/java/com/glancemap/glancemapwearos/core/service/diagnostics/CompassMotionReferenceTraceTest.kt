package com.glancemap.glancemapwearos.core.service.diagnostics

import com.glancemap.glancemapwearos.core.service.diagnostics.export.writeCompassDeepTraceSection
import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingProvenance
import com.glancemap.glancemapwearos.domain.sensors.CompassProviderType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompassMotionReferenceTraceTest {
    @Test
    fun recordsTheGyroscopeTurnBesideBothHeadings() {
        val trace = CompassMotionReferenceTrace()
        trace.recordSensor(CompassDeepTraceRawSensor.ACCELEROMETER, floatArrayOf(0.5f, -1.25f, 9.81f), 995L)
        // One second at 90 degrees per second around Z, then the sample that closes the turn.
        for (atMs in 1_000L..2_000L step 20L) trace.gyro(atMs, zDegPerSec = 90f)
        trace.recordProvider(provider(2_010L, headingDeg = 168.4f, relativeDeg = 12.34f))
        trace.finishLine()

        val line = trace.lines().single()
        assertTrue(line, line.startsWith("motion_reference startAtMs=2010 provenance=google_fused_7 gyroGaps=0 "))
        assertEquals("0:1684:123:0:0:900:10:50:-125:981:46", line.points().single())
    }

    @Test
    fun turnsAreTotalsSoNoMotionIsLostBetweenPointsAndLines() {
        val trace = CompassMotionReferenceTrace()
        for (atMs in 1_000L..4_000L step 20L) {
            trace.gyro(atMs, zDegPerSec = -30f)
            trace.recordProvider(provider(atMs, headingDeg = 90f, relativeDeg = null))
        }
        trace.finishLine()

        val points = trace.lines().flatMap { it.points() }.map { it.split(':') }
        assertTrue(trace.lines().size > 1)
        assertEquals("0", points.first()[GYRO_Z])
        assertEquals("-900", points.last()[GYRO_Z])
        assertTrue(points.all { it[RELATIVE] == "na" })
    }

    @Test
    fun highRateHeadingsAreThinnedAndTheOldestLinesAreDropped() {
        val trace = CompassMotionReferenceTrace(lineCapacity = 3)
        for (atMs in 1_000L..11_000L step 20L) {
            trace.gyro(atMs, zDegPerSec = 0f)
            trace.recordProvider(provider(atMs))
        }

        assertEquals(3, trace.lines().size)
        assertEquals(7, trace.droppedLines)
        assertTrue(trace.lines().all { it.points().size == 25 })
        val lastPoints = trace.lines().last().points()
        assertEquals("40", lastPoints[1].substringBefore(':'))
    }

    @Test
    fun aNewCompassStartAndALongPauseEachBeginTheirOwnLine() {
        val trace = CompassMotionReferenceTrace()
        trace.gyro(1_000L, zDegPerSec = 0f)
        trace.recordProvider(provider(1_000L, generation = 7L))
        trace.recordProvider(provider(1_010L, generation = 8L))
        trace.recordProvider(provider(3_000L, generation = 8L))
        trace.finishLine()

        assertEquals(
            listOf("1000 google_fused_7", "1010 google_fused_8", "3000 google_fused_8"),
            trace.lines().map { "${it.field("startAtMs")} ${it.field("provenance")}" },
        )
    }

    @Test
    fun aGyroscopePauseIsCountedAndNeverGuessed() {
        val trace = CompassMotionReferenceTrace()
        trace.gyro(1_000L, zDegPerSec = 90f)
        trace.gyro(1_100L, zDegPerSec = 90f)
        trace.gyro(1_050L, zDegPerSec = 90f)
        trace.gyro(5_000L, zDegPerSec = 90f)
        trace.gyro(5_100L, zDegPerSec = 90f)
        trace.recordProvider(provider(5_100L))
        trace.finishLine()

        val line = trace.lines().single()
        assertEquals("1", line.field("gyroGaps"))
        assertEquals("180", line.onlyPoint()[GYRO_Z])
    }

    @Test
    fun nothingIsRecordedWithoutAGyroscopeAndClearForgetsTheTurn() {
        val trace = CompassMotionReferenceTrace()
        trace.recordProvider(provider(1_000L))
        trace.recordSensor(CompassDeepTraceRawSensor.GYROSCOPE, floatArrayOf(Float.NaN, 0f, 0f), 1_010L)
        trace.recordProvider(provider(1_050L))
        trace.finishLine()
        assertTrue(trace.lines().isEmpty())

        trace.gyro(2_000L, zDegPerSec = 90f)
        trace.gyro(2_100L, zDegPerSec = 90f)
        trace.clear()
        trace.gyro(3_000L, zDegPerSec = 90f)
        trace.recordProvider(provider(3_000L))
        trace.finishLine()
        val line = trace.lines().single()
        assertEquals("0", line.onlyPoint()[GYRO_Z])
        assertEquals("0", line.field("gyroGaps"))
    }

    @Test
    fun theExportKeepsTheMotionReferenceApartFromTheOtherLines() {
        val output = StringBuilder()
        output.writeCompassDeepTraceSection(
            CompassDeepTraceSnapshot(
                active = false,
                sessionCount = 1,
                windowCount = 1,
                droppedLines = 0,
                lastStopReason = "export",
                lines = listOf("window index=1"),
                motionReferenceLines = listOf("motion_reference startAtMs=1000"),
                droppedMotionReferenceLines = 4,
            ),
        )

        assertTrue(output.contains("motionReferenceLineCount=1\n"))
        assertTrue(output.contains("droppedMotionReferenceLines=4\n"))
        assertTrue(output.endsWith("Compass Deep Trace Motion Reference\nmotion_reference startAtMs=1000\n"))
    }

    private fun CompassMotionReferenceTrace.gyro(
        atMs: Long,
        zDegPerSec: Float,
    ) = recordSensor(
        CompassDeepTraceRawSensor.GYROSCOPE,
        floatArrayOf(0f, 0f, Math.toRadians(zDegPerSec.toDouble()).toFloat()),
        atMs,
    )

    private fun provider(
        atElapsedMs: Long,
        headingDeg: Float = 10f,
        relativeDeg: Float? = 20f,
        generation: Long = 7L,
    ) = CompassDeepTraceProviderSample(
        provider = "google_fused",
        headingDeg = headingDeg,
        headingErrorDeg = 25f,
        accuracy = 1,
        startupWarmup = false,
        usable = true,
        magneticFieldUt = 46.2f,
        relativeHeadingDeg = relativeDeg,
        provenance = CompassHeadingProvenance(CompassProviderType.GOOGLE_FUSED, generation),
        atElapsedMs = atElapsedMs,
    )

    private fun String.field(name: String): String = substringAfter("$name=").substringBefore(' ')

    private fun String.points(): List<String> = field("points").split('|')

    private fun String.onlyPoint(): List<String> = points().single().split(':')

    private companion object {
        const val RELATIVE = 2
        const val GYRO_Z = 5
    }
}
