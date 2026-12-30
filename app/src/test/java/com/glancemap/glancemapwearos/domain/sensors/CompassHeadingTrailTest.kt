package com.glancemap.glancemapwearos.domain.sensors

import org.junit.Assert.assertEquals
import org.junit.Test

class CompassHeadingTrailTest {
    private val trail = CompassHeadingTrail()

    @Test
    fun keepsOnlyTheNewestSamples() {
        repeat(20) { record(atMs = it * 20L) }
        assertEquals(CompassHeadingTrail.MAX_SAMPLES, trail.samples.size)
        assertEquals(19 * 20L, trail.samples.last().measuredAtMs)
    }

    @Test
    fun aGapANewRequestAndAnOldSampleStartAgain() {
        record(atMs = 0L)
        record(atMs = 20L)
        record(atMs = 80L)
        assertEquals(listOf(80L), measuredTimes())
        record(atMs = 100L, generation = 2L)
        assertEquals(listOf(100L), measuredTimes())
        record(atMs = 90L, generation = 2L)
        assertEquals(listOf(90L), measuredTimes())
    }

    @Test
    fun aHeldHeadingIsNotPartOfATurn() {
        record(atMs = 0L)
        record(atMs = 20L, held = true)
        assertEquals(emptyList<Long>(), measuredTimes())
        record(atMs = 40L)
        assertEquals(listOf(40L), measuredTimes())
    }

    private fun record(
        atMs: Long,
        generation: Long = 1L,
        held: Boolean = false,
    ) = trail.record(CompassHeadingSample(10f, atMs, atMs + 25L), generation, held)

    private fun measuredTimes() = trail.samples.map { it.measuredAtMs }
}
