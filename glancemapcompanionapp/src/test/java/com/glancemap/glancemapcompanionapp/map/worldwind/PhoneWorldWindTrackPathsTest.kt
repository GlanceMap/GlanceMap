package com.glancemap.glancemapcompanionapp.map.worldwind

import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Test

class PhoneWorldWindTrackPathsTest {
    private val hike = List(600) { GeoPoint(46.0 + it / 10_000.0, 11.0) }

    @Test
    fun aNewPositionOnlyReplacesTheEndOfTheRecording() {
        val lines = PhoneWorldWindTrackPaths()
        val before = lines.update(listOf(PhoneMapRouteSegment(hike)), GREEN).toList()
        val longer = hike + GeoPoint(46.1, 11.0)
        val after = lines.update(listOf(PhoneMapRouteSegment(longer)), GREEN).toList()

        assertEquals(3, after.size)
        assertSame(before[0], after[0])
        assertSame(before[1], after[1])
        assertNotSame(before[2], after[2])
    }

    @Test
    fun anotherColourReplacesEveryLine() {
        val lines = PhoneWorldWindTrackPaths()
        val before = lines.update(listOf(PhoneMapRouteSegment(hike)), GREEN).first()

        assertNotSame(before, lines.update(listOf(PhoneMapRouteSegment(hike)), RED).first())
    }

    @Test
    fun thePiecesOfATrackMeetAndMissNoPoint() {
        listOf(2, 256, 257, 258, 513, 600).forEach { size ->
            val pieces = phoneWorldWindTrackPieces(listOf(hike.take(size)))

            assertEquals(hike.take(size), pieces.first() + pieces.drop(1).flatMap { it.drop(1) })
            pieces.zipWithNext { one, next -> assertEquals(one.last(), next.first()) }
            assertEquals(emptyList<Any>(), pieces.filter { it.size < 2 })
        }
    }

    private companion object {
        const val GREEN = 0xff00ff00.toInt()
        const val RED = 0xffff0000.toInt()
    }
}
