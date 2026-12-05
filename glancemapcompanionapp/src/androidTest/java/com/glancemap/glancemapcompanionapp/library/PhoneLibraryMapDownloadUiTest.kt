package com.glancemap.glancemapcompanionapp.library

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneLibraryMapDownloadUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun downloadMapOpensTheRegionDownloadDirectly() {
        val requested = mutableListOf<MapLibraryAction>()
        val actions = libraryTestActions().copy(onMapAction = { action -> requested += action })
        compose.setContent { LibraryDownloadMapButton(actions = actions, enabled = true) }

        compose.onNodeWithTag("library-download-map").performClick()

        compose.runOnIdle { assertEquals(listOf(MapLibraryAction.DOWNLOAD_BUNDLE), requested) }
    }
}
