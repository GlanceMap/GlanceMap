package com.glancemap.glancemapcompanionapp.layout

import org.junit.Assert.assertEquals
import org.junit.Test

class CompanionSheetNavigationBarTest {
    @Test
    fun `half open sheet content stops above the navigation bar`() {
        assertEquals(604f, sheetContentVisibleHeightPx(1_000f, roomBelowTopPx = 700f, navigationBarPx = 96), 0f)
    }

    @Test
    fun `fully open sheet content is not cut`() {
        assertEquals(1_000f, sheetContentVisibleHeightPx(1_000f, roomBelowTopPx = 1_096f, navigationBarPx = 96), 0f)
    }

    @Test
    fun `content that is not placed yet is not cut`() {
        assertEquals(
            1_000f,
            sheetContentVisibleHeightPx(1_000f, roomBelowTopPx = Float.POSITIVE_INFINITY, navigationBarPx = 96),
            0f,
        )
    }

    @Test
    fun `content sliding below the screen never gets a negative height`() {
        assertEquals(0f, sheetContentVisibleHeightPx(1_000f, roomBelowTopPx = 20f, navigationBarPx = 96), 0f)
    }
}
