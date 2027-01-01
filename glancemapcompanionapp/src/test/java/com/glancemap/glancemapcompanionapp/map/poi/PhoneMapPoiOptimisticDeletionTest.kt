package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class PhoneMapPoiOptimisticDeletionTest {
    private val events = mutableListOf<String>()

    @Test
    fun hidesBeforeDeletingAndDoesNotRestoreOnSuccess() =
        runBlocking {
            val deleted =
                deletePoiOptimistically(
                    hide = { events += "hide" },
                    delete = { events += "delete" },
                    restore = { events += "restore" },
                )

            assertTrue(deleted)
            assertEquals(listOf("hide", "delete"), events)
        }

    @Test
    fun restoresAndReportsWhenTheDeleteFails() =
        runBlocking {
            val deleted =
                deletePoiOptimistically(
                    hide = { events += "hide" },
                    delete = { error("disk full") },
                    restore = { events += "restore" },
                )

            assertFalse(deleted)
            assertEquals(listOf("hide", "restore"), events)
        }

    @Test
    fun cancellationIsPassedOnWithoutRestoring() {
        try {
            runBlocking {
                deletePoiOptimistically(
                    hide = { events += "hide" },
                    delete = { throw CancellationException("closed") },
                    restore = { events += "restore" },
                )
            }
            fail("Cancellation was swallowed")
        } catch (_: CancellationException) {
            assertEquals(listOf("hide"), events)
        }
    }

    @Test
    fun removedPoisLeaveTheListUntilAReloadNoLongerHasThem() {
        val points = listOf(poi("a"), poi("b"), poi("c"))

        assertEquals(listOf("a", "c"), points.withoutRemoved(setOf("b")).map(PhoneMapPoi::id))
        assertEquals(points, points.withoutRemoved(emptySet()))
        // A reload that still lists "b" (delete not on disk yet) keeps hiding it; one without it drops the id.
        assertEquals(setOf("b"), setOf("b").stillListedIn(points))
        assertEquals(emptySet<String>(), setOf("b").stillListedIn(listOf(poi("a"), poi("c"))))
    }

    private fun poi(id: String) = PhoneMapPoi(id, "my-places.poi", GeoPoint(46.0, 7.0), PoiType.GENERIC, id, null)
}
