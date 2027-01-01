package com.glancemap.trailcore.geo

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.random.Random

class RisingDistancesTest {
    @Test
    fun findsTheSameIndexAsReadingFromTheStart() {
        val random = Random(4)
        repeat(300) {
            // Steps of zero stand for a gap or a point recorded twice.
            val steps = List(random.nextInt(0, 40)) { if (random.nextInt(3) == 0) 0.0 else random.nextDouble(20.0) }
            val distances = steps.runningFold(0.0, Double::plus).drop(random.nextInt(2))
            val targets = distances + List(10) { random.nextDouble(-5.0, 450.0) }
            targets.forEach { target ->
                val atLeast = distances.indexOfFirst { it >= target }.orSize(distances)
                val above = distances.indexOfFirst { it > target }.orSize(distances)
                assertEquals(atLeast, distances.firstIndexAtLeast(target))
                assertEquals(atLeast, distances.toDoubleArray().firstIndexAtLeast(target))
                assertEquals(above, distances.firstIndexAbove(target))
            }
        }
    }

    private fun Int.orSize(distances: List<Double>): Int = if (this < 0) distances.size else this
}
