package com.glancemap.glancemapcompanionapp.library

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneLibraryGpxActionsUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tapOpensDetailsAndOverflowMenuOffersRenameAndConfirmedDelete() {
        val item = PhoneLibraryItem.Gpx(libraryTestRoute())
        val mapState = mutableStateOf(libraryTestMapState(composeRule.activity))
        var renamedRoute: Pair<String, String>? = null
        var deletedRoute: String? = null
        var sentRoute: PhoneLibraryItem? = null
        var detailsOpened = 0
        val row =
            PhoneLibraryRowState(
                item = item,
                enabled = true,
                onRenameRoute = { routeId, name -> renamedRoute = routeId to name },
                onDeleteRoute = { routeId -> deletedRoute = routeId },
                onSendGpx = { sentRoute = it },
            )

        composeRule.setContent {
            MaterialTheme {
                Column {
                    LibraryItemRow(row, mapState.value, libraryTestMapActions(mapState)) { detailsOpened++ }
                }
            }
        }

        composeRule.onNodeWithTag("library-item-${item.key}").performClick()
        assertEquals(1, detailsOpened)
        composeRule.onNodeWithTag("library-gpx-overflow-${item.key}").performClick()
        composeRule.onNodeWithTag("library-gpx-details").assertDoesNotExist()
        composeRule.onNodeWithTag("library-gpx-share").assertIsDisplayed()
        composeRule.onNodeWithTag("library-gpx-open-other-app").assertIsDisplayed()
        Espresso.pressBack()

        composeRule.onNodeWithTag("library-gpx-overflow-${item.key}").performClick()
        composeRule.onNodeWithTag("library-gpx-send-watch").performClick()
        assertEquals(item, sentRoute)

        composeRule.onNodeWithTag("library-gpx-overflow-${item.key}").performClick()
        composeRule.onNodeWithTag("library-gpx-rename").performClick()
        val renameField = composeRule.onNodeWithTag("library-gpx-rename-name")
        renameField.performTextClearance()
        renameField.performTextInput("Renamed loop")
        composeRule.onNodeWithTag("library-gpx-rename-confirm").performClick()
        composeRule.waitForIdle()
        assertEquals("route" to "Renamed loop", renamedRoute)

        composeRule.onNodeWithTag("library-gpx-overflow-${item.key}").performClick()
        composeRule.onNodeWithTag("library-gpx-delete").performClick()
        composeRule.onNodeWithTag("library-gpx-delete-confirm").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals("route", deletedRoute)
    }

    @Test
    fun longPressingGpxRowOpensRouteInNewHikeTab() {
        val item = PhoneLibraryItem.Gpx(libraryTestRoute())
        val mapState = mutableStateOf(libraryTestMapState(composeRule.activity))
        var openedItem: PhoneLibraryItem? = null
        val row =
            PhoneLibraryRowState(
                item = item,
                enabled = true,
                onOpenGpxInNewHikeTab = { openedItem = it },
            )

        composeRule.setContent {
            MaterialTheme {
                Column {
                    LibraryItemRow(row, mapState.value, libraryTestMapActions(mapState)) {}
                }
            }
        }

        composeRule.onNodeWithTag("library-item-${item.key}").performTouchInput { longClick() }
        assertEquals(item, openedItem)
    }

    @Test
    fun openInActivityScreenOpensTheRouteInItsOwnTab() {
        val item = PhoneLibraryItem.Gpx(libraryTestRoute())
        val mapState = mutableStateOf(libraryTestMapState(composeRule.activity))
        var tabItem: PhoneLibraryItem? = null
        val row =
            PhoneLibraryRowState(
                item = item,
                enabled = true,
                onOpenGpxInNewHikeTab = { tabItem = it },
            )

        composeRule.setContent {
            MaterialTheme {
                Column {
                    LibraryItemRow(row, mapState.value, libraryTestMapActions(mapState)) {}
                }
            }
        }

        composeRule.onNodeWithTag("library-gpx-overflow-${item.key}").performClick()
        composeRule.onNodeWithTag("library-gpx-open-activity").performClick()
        composeRule.runOnIdle {
            assertEquals(item, tabItem)
        }
    }

    @Test
    fun sendToWatchIsHiddenUntilAWatchIsKnown() {
        val item = PhoneLibraryItem.Gpx(libraryTestRoute())
        val mapState = mutableStateOf(libraryTestMapState(composeRule.activity))
        val watchKnown = mutableStateOf(false)

        composeRule.setContent {
            MaterialTheme {
                Column {
                    LibraryItemRow(
                        PhoneLibraryRowState(item, true, watchKnown = watchKnown.value),
                        mapState.value,
                        libraryTestMapActions(mapState),
                    ) {}
                }
            }
        }

        composeRule.onNodeWithTag("library-gpx-overflow-${item.key}").performClick()
        composeRule.onNodeWithTag("library-gpx-send-watch").assertDoesNotExist()
        composeRule.onNodeWithTag("library-gpx-share").assertExists()
        composeRule.runOnIdle { watchKnown.value = true }
        composeRule.onNodeWithTag("library-gpx-send-watch").assertExists()
    }
}
