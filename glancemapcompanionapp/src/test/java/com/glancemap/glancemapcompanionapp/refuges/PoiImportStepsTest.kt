package com.glancemap.glancemapcompanionapp.refuges

import org.junit.Assert.assertEquals
import org.junit.Test

class PoiImportStepsTest {
    @Test
    fun `scales importer progress into its stage`() {
        assertEquals(0, scaleStageProgress(percent = 0, start = 0, end = 85))
        assertEquals(42, scaleStageProgress(percent = 50, start = 0, end = 85))
        assertEquals(85, scaleStageProgress(percent = 100, start = 0, end = 85))
        assertEquals(67, scaleStageProgress(percent = 50, start = 60, end = 75))
    }

    @Test
    fun `clamps progress and stage bounds`() {
        assertEquals(60, scaleStageProgress(percent = -10, start = 60, end = 75))
        assertEquals(75, scaleStageProgress(percent = 150, start = 60, end = 75))
        assertEquals(100, scaleStageProgress(percent = 50, start = 120, end = 130))
        assertEquals(40, scaleStageProgress(percent = 50, start = 40, end = 10))
    }

    @Test
    fun `refuges stage leaves room for osm enrichment`() {
        assertEquals(0..85, refugesImportStage(enrichWithOsm = false))
        assertEquals(0..55, refugesImportStage(enrichWithOsm = true))
    }
}
