package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.comparison.PHONE_MAP_HANDOVER_HIDE_DELAY_MS
import com.glancemap.glancemapcompanionapp.map.comparison.PHONE_MAP_HANDOVER_OVERLAP_MS
import com.glancemap.glancemapcompanionapp.map.comparison.PhoneMapComparisonHandover
import com.glancemap.glancemapcompanionapp.map.comparison.rememberPhoneMapComparisonHandover
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapComparisonHandoverTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var alpha by mutableStateOf(0.5f)
    private lateinit var handover: PhoneMapComparisonHandover

    @Test
    fun eachEndOverlapsOverlaysThenLeavesOneMapWorking() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            handover = rememberPhoneMapComparisonHandover(alpha > 0f, comparisonCoversBase = alpha >= 1f)
        }
        settle()
        assertEquals(handover(base = true, baseOverlays = false, comparison = true, overlays = true), handover)

        move(to = 0f, waitMs = 50)
        assertEquals(handover(base = true, baseOverlays = true, comparison = true, overlays = true), handover)
        composeRule.mainClock.advanceTimeBy(PHONE_MAP_HANDOVER_OVERLAP_MS)
        assertEquals(handover(base = true, baseOverlays = true, comparison = true, overlays = false), handover)
        settle()
        assertEquals(handover(base = true, baseOverlays = true, comparison = false, overlays = false), handover)

        move(to = 0.01f, waitMs = 50)
        assertEquals(handover(base = true, baseOverlays = true, comparison = true, overlays = true), handover)
        settle()
        assertEquals(handover(base = true, baseOverlays = false, comparison = true, overlays = true), handover)

        move(to = 1f, waitMs = 50)
        assertEquals(handover(base = true, baseOverlays = false, comparison = true, overlays = true), handover)
        settle()
        assertEquals(handover(base = false, baseOverlays = false, comparison = true, overlays = true), handover)
    }

    private fun move(
        to: Float,
        waitMs: Long,
    ) {
        composeRule.runOnUiThread { alpha = to }
        composeRule.mainClock.advanceTimeBy(waitMs)
    }

    private fun settle() = composeRule.mainClock.advanceTimeBy(PHONE_MAP_HANDOVER_HIDE_DELAY_MS * 2)

    private fun handover(
        base: Boolean,
        baseOverlays: Boolean,
        comparison: Boolean,
        overlays: Boolean,
    ) = PhoneMapComparisonHandover(base, baseOverlays, comparison, overlays)
}
