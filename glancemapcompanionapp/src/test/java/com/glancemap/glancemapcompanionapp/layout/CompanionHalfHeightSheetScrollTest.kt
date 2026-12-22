package com.glancemap.glancemapcompanionapp.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionHalfHeightSheetScrollTest {
    private var scrolled = 0f
    private var sheet = 0f

    /** A list 100 px longer than its window in a sheet that follows every drag. */
    private val drag =
        HalfHeightSheetDrag(
            scrollContent = { by ->
                val before = scrolled
                scrolled = (scrolled + by).coerceIn(0f, 100f)
                scrolled - before
            },
            moveSheet = { by ->
                sheet += by
                by
            },
        )

    @Test
    fun draggingUpScrollsTheListAndNeverOpensTheSheetFurther() {
        drag.onDrag(-60f)
        assertEquals(60f, scrolled, 0f)
        drag.onDrag(-90f)
        assertEquals(100f, scrolled, 0f)
        assertEquals(0f, sheet, 0f)
        assertFalse(drag.finishSheetPull())
    }

    @Test
    fun draggingDownReturnsToTheTopThenPullsTheSheetDown() {
        drag.onDrag(-40f)
        drag.onDrag(70f)
        assertEquals(0f, scrolled, 0f)
        assertEquals(30f, sheet, 0f)
        assertTrue(drag.finishSheetPull())
        assertFalse(drag.finishSheetPull())
    }

    @Test
    fun aPulledSheetGoesBackBeforeTheListScrolls() {
        drag.onDrag(30f)
        drag.onDrag(-50f)
        assertEquals(0f, sheet, 0f)
        assertEquals(20f, scrolled, 0f)
        assertFalse(drag.finishSheetPull())
    }
}
