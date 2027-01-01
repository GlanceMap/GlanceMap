package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneHikeCheckpointSaveTest {
    private val saved = PhoneHikeCheckpoint("cp-1", "place", "Hut", 46.0, 11.0, 3, 0.5, 15)
    private val plan = PhoneHikePlan("route", checkpoints = listOf(saved))

    @Test
    fun sameSpotOfAnotherCheckpointIsARepeat() {
        assertTrue(plan.repeatsCheckpoint(draft(fraction = 0.50005)))
    }

    @Test
    fun editingACheckpointInPlaceIsNotARepeat() {
        assertFalse(plan.repeatsCheckpoint(draft(checkpointId = "cp-1")))
    }

    @Test
    fun anotherPlaceSegmentOrFractionIsNotARepeat() {
        assertFalse(plan.repeatsCheckpoint(draft(placeId = "other")))
        assertFalse(plan.repeatsCheckpoint(draft(segmentIndex = 4)))
        assertFalse(plan.repeatsCheckpoint(draft(fraction = 0.5002)))
    }

    @Test
    fun newCheckpointGetsANewIdTrimmedNameAndClampedStop() {
        val checkpoint =
            draft().toCheckpoint("  Lake  ", stopMinutes = 2_000, newId = { "new" }, defaultName = { error("unused") })
        assertEquals(PhoneHikeCheckpoint("new", "place", "Lake", 45.5, 10.5, 3, 0.5, 1_440), checkpoint)
        assertEquals(0, draft().toCheckpoint("Lake", -5, { "new" }, { "unused" }).stopMinutes)
    }

    @Test
    fun blankNameFallsBackAndLongNameIsCut() {
        val keepId = draft(checkpointId = "cp-1")
        assertEquals("Checkpoint 2", keepId.toCheckpoint("   ", 0, { error("unused") }, { "Checkpoint 2" }).name)
        assertEquals(100, keepId.toCheckpoint("x".repeat(150), 0, { "new" }, { "unused" }).name.length)
        assertEquals("cp-1", keepId.toCheckpoint("Hut", 0, { error("unused") }, { "unused" }).id)
    }

    @Test
    fun savingReplacesTheEditedCheckpointAndMovesItLast() {
        val other = saved.copy(id = "cp-2", name = "Pass")
        val edited = saved.copy(name = "Hut 2")
        val updated = plan.copy(checkpoints = listOf(saved, other)).withCheckpoint(edited)
        assertEquals(listOf(other, edited), updated.checkpoints)
    }

    private fun draft(
        placeId: String = "place",
        segmentIndex: Int = 3,
        fraction: Double = 0.5,
        checkpointId: String? = null,
    ) = PhoneHikeCheckpointDraft(
        PhoneHikePosition(segmentIndex, fraction, GeoPoint(45.9, 10.9), 1_000.0, 600.0, null, null, null),
        "",
        placeId,
        GeoPoint(45.5, 10.5),
        checkpointId,
    )
}
