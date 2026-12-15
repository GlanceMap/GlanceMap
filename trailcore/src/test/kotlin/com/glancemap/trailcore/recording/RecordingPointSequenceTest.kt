package com.glancemap.trailcore.recording

import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordingPointSequenceTest {
    @Test
    fun appendingAndRevisingAcrossChunksKeepsPreviousSnapshotsUnchanged() {
        fun point(index: Int) = RecordingPoint(GeoPoint(0.0, 0.0), null, index.toLong(), null, null)
        val original = (0 until 1024).map(::point)
        val before = RecordingPointSequence.from(original)
        val appended = before.append(point(1024))
        val revised = appended.withPoint(255, point(2000)).withPoint(1024, point(2001))

        assertEquals(original, before)
        assertEquals(original + point(1024), appended)
        assertEquals(point(2000), revised[255])
        assertEquals(point(2001), revised.last())
        assertEquals(point(255), before[255])
    }
}
