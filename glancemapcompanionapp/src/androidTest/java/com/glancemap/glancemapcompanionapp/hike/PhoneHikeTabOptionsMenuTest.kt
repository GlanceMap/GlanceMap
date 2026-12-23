package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.glancemap.glancemapcompanionapp.discovery.TrailPlaceWay
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PhoneHikeTabOptionsMenuTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun findTrailsOffersAnotherPlace() {
        val asked = mutableListOf<TrailPlaceWay>()
        show { asked += it }
        compose.onNodeWithText("Search a place").performClick()
        compose.onNodeWithTag("hike-tabs-options").performClick()
        compose.onNodeWithText("Pick on map").performClick()
        compose.runOnIdle { assertEquals(listOf(TrailPlaceWay.SEARCH, TrailPlaceWay.PICK), asked) }
    }

    @Test
    fun otherTabsDoNot() {
        show(findPlace = null)
        compose.onNodeWithTag("hike-tabs-close-all").assertIsDisplayed()
        compose.onNodeWithText("Search a place").assertDoesNotExist()
        compose.onNodeWithText("Pick on map").assertDoesNotExist()
    }

    private fun show(findPlace: ((TrailPlaceWay) -> Unit)?) {
        compose.setContent {
            MaterialTheme { PhoneHikeTabOptionsMenu(PhoneHikeTabOptions(findPlace, null, canCloseAll = true) {}) }
        }
        compose.onNodeWithTag("hike-tabs-options").performClick()
    }
}
