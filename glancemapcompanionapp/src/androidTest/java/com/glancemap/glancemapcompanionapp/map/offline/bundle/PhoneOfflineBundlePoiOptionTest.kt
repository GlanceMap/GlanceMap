package com.glancemap.glancemapcompanionapp.map.offline.bundle

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test

class PhoneOfflineBundlePoiOptionTest {
    @get:Rule val compose = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private var poi by mutableStateOf(PhoneOfflineBundlePoiChoice(true, PhoneOfflineBundlePoiSource.ALL))

    @Test
    fun choosingTypesShowsTheirChipsAndCountsThem() {
        showPoiCard()
        compose.onNodeWithTag("bundle-poi-source-all").assertIsSelected()
        compose.onNodeWithTag("bundle-poi-category-huts").assertDoesNotExist()

        compose.onNodeWithTag("bundle-poi-source-osm").performClick()
        compose.onNodeWithTag("bundle-poi-source-osm").assertIsSelected()
        compose.onNodeWithText(typeCount(3)).assertIsDisplayed()

        compose.onNodeWithTag("bundle-poi-category-food").performClick()
        compose.onNodeWithText(typeCount(4)).assertIsDisplayed()
    }

    @Test
    fun chosenTypesComeBackAfterTryingAllPlaces() {
        showPoiCard()
        compose.onNodeWithTag("bundle-poi-source-osm").performClick()
        compose.onNodeWithTag("bundle-poi-category-water").performClick()
        compose.onNodeWithTag("bundle-poi-source-all").performClick()
        compose.onNodeWithTag("bundle-poi-source-osm").performClick()

        compose.runOnIdle { assertEquals(setOf("huts", "peaks"), poi.source.osmCategoryIds) }
    }

    @Test
    fun turningPoiOffHidesItsOptions() {
        showPoiCard()
        compose.onNodeWithText(context.getString(R.string.transfer_download_poi_label)).performClick()

        compose.runOnIdle { assertFalse(poi.include) }
        compose.onNodeWithTag("bundle-poi-source-all").assertDoesNotExist()
    }

    private fun showPoiCard() = compose.setContent { PhoneOfflineBundlePoiOption(poi, onPoiChanged = { poi = it }) }

    private fun typeCount(chosen: Int) = context.getString(R.string.map_bundle_poi_type_count, chosen, 11)
}
