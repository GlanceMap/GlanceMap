package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneHikeCheckpointLibraryTest {
    @Test
    fun checkpointsAreGroupedByRouteInRouteOrderWithoutRepeats() {
        val a = checkpoint("a", segment = 2, fraction = 0.1)
        val b = checkpoint("b", segment = 0, fraction = 0.9)
        val c = checkpoint("c", segment = 2, fraction = 0.05)
        val today = PhoneHikePlan(routeId = "route-1", checkpoints = listOf(a, b))
        val saved = PhoneHikePlan(routeId = "route-1", checkpoints = listOf(b, c))
        val empty = PhoneHikePlan(routeId = "route-2")

        val folders = phoneHikeCheckpointFolders(today, listOf(saved, empty))

        assertEquals(listOf("route-1"), folders.map { it.routeId })
        assertEquals(listOf("b", "c", "a"), folders.single().checkpoints.map { it.id })
    }

    private fun checkpoint(
        id: String,
        segment: Int,
        fraction: Double,
    ) = PhoneHikeCheckpoint(id, "place-$id", "Checkpoint $id", 46.0, 6.0, segment, fraction)
}
