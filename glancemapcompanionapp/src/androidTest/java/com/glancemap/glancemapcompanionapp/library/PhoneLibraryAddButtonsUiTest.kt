package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.map.MapLibraryAction
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneLibraryAddButtonsUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val filter = mutableStateOf(PhoneLibraryFilter.GPX)
    private val requested = mutableListOf<MapLibraryAction>()

    @Before
    @After
    fun forgetTheChoices() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context
            .getSharedPreferences("phone_library_add_buttons", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun everyTabStartsWithAllItsButtonsAndTheyWork() {
        showLibrary()
        compose.runOnIdle { filter.value = PhoneLibraryFilter.MAPS }
        compose.onNodeWithTag("library-import-map-button").performClick()
        compose.onNodeWithTag("library-download-map-button").performClick()
        compose.runOnIdle {
            assertEquals(listOf(MapLibraryAction.IMPORT_MAP, MapLibraryAction.DOWNLOAD_BUNDLE), requested)
        }

        compose.runOnIdle { filter.value = PhoneLibraryFilter.GPX }
        compose.onNodeWithTag("library-add-button").assertIsDisplayed()
        compose.onNodeWithTag("library-new-folder-button").performClick()
        compose.onNodeWithTag("library-folder-name").assertIsDisplayed()
    }

    @Test
    fun theThreePoiButtonsFitANarrowPhone() {
        filter.value = PhoneLibraryFilter.POIS
        showLibrary()
        compose.onNodeWithTag("library-new-folder-button").assertIsDisplayed()
        compose.onNodeWithTag("library-add-button").assertIsDisplayed().performClick()
        compose.onNodeWithTag("library-download-pois-button").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(listOf(MapLibraryAction.ADD_POI, MapLibraryAction.DOWNLOAD_POI), requested)
        }
    }

    @Test
    fun theButtonsAreEquallyHighInEveryTab() {
        showLibrary()

        fun height(
            tab: PhoneLibraryFilter,
            tag: String,
        ): Int {
            compose.runOnIdle { filter.value = tab }
            return compose
                .onNodeWithTag(tag)
                .fetchSemanticsNode()
                .size.height
        }
        val routes = height(PhoneLibraryFilter.GPX, "library-add-button")
        assertEquals("POIs", routes, height(PhoneLibraryFilter.POIS, "library-download-pois-button"))
        assertEquals("Maps", routes, height(PhoneLibraryFilter.MAPS, "library-download-map-button"))
    }

    @Test
    fun aSwitchTakesOnlyItsOwnButtonAwayAndLeavesTheMenuOpen() {
        showLibrary()
        compose.onNodeWithTag("library-list-menu").performClick()
        compose.onNodeWithTag("library-new-folder-shown").assertIsOn().performClick()
        compose.onNodeWithTag("library-new-folder-shown").assertIsOff()
        compose.onNodeWithTag("library-new-folder").assertIsDisplayed()
        compose.onNodeWithTag("library-new-folder-button").assertDoesNotExist()
        compose.onNodeWithTag("library-add-button").assertExists()

        // The choice is this tab's own, and is kept.
        compose.runOnIdle {
            val kept = LibraryAddButtonPreferences(compose.activity).load()
            assertEquals(LibraryAddEntry.entries.toSet() - LibraryAddEntry.ROUTE_FOLDER, kept)
        }

        compose.onNodeWithTag("library-add-shown").performClick()
        compose.onNodeWithTag("library-add-button").assertDoesNotExist()
        compose.onNodeWithTag("library-add-shown").performClick()
        compose.onNodeWithTag("library-add-button").assertExists()
    }

    private fun showLibrary() {
        val mapState = mutableStateOf(libraryTestMapState(compose.activity))
        val menu = PhoneLibraryHeaderMenuSlot()
        val actions = libraryTestActions().copy(headerMenu = menu, onMapAction = { requested += it })
        compose.setContent {
            MaterialTheme {
                Box(Modifier.width(320.dp)) {
                    Column {
                        menu.content?.invoke()
                        LibraryPanelContent(
                            PhoneLibraryListState(emptyList(), filter.value),
                            mapState.value,
                            libraryTestMapActions(mapState),
                            actions,
                        )
                    }
                }
            }
        }
    }
}
