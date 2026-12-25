package com.glancemap.glancemapcompanionapp.hike

import org.junit.Assert.assertEquals
import org.junit.Test

class PhoneHikeChartFrameTest {
    private val frame =
        PhoneHikeChartFrame(10f..110f, top = 0f, bottom = 50f, xAt = { 0f }, elevationY = { 0f }, elevationRange = null)

    @Test
    fun labelsStayInsideTheChart() {
        assertEquals(40f, frame.labelStart(center = 60f, width = 40f), 0f)
        assertEquals(10f, frame.labelStart(center = 12f, width = 40f), 0f)
        assertEquals(70f, frame.labelStart(center = 108f, width = 40f), 0f)
    }

    @Test
    fun aLabelWiderThanTheChartStartsAtItsLeftEdge() {
        assertEquals(10f, frame.labelStart(center = 60f, width = 180f), 0f)
    }
}
