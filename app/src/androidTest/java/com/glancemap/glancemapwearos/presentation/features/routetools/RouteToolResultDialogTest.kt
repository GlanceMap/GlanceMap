package com.glancemap.glancemapwearos.presentation.features.routetools

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isEditable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.presentation.design.theme.GlanceMapTheme
import com.glancemap.glancemapwearos.test.SmallRoundWatchMaxText
import com.glancemap.glancemapwearos.test.withWearDeviceConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RouteToolResultDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun newRouteCanKeepDefaultNameWithoutRenaming() {
        var renamedTo: String? = null
        composeRule.setContent {
            withWearDeviceConfig(SmallRoundWatchMaxText) {
                GlanceMapTheme {
                    RouteToolResultDialog(
                        visible = true,
                        result = savedRoute,
                        isMetric = true,
                        renameInProgress = false,
                        renameError = null,
                        onDismiss = {},
                        onDelete = {},
                        onRenameOpen = {},
                        onRenameConfirm = { renamedTo = it },
                    )
                }
            }
        }

        composeRule.onNode(isEditable()).assertIsDisplayed()
        composeRule.onNodeWithText("OK").performClick()
        composeRule.onNodeWithText("Done").performScrollTo().assertIsDisplayed()
        assertNull(renamedTo)
    }

    @Test
    fun editedNameIsConfirmedBeforeShowingRouteActions() {
        var renamedTo: String? = null
        var result by mutableStateOf(savedRoute)
        composeRule.setContent {
            withWearDeviceConfig(SmallRoundWatchMaxText) {
                GlanceMapTheme {
                    RouteToolResultDialog(
                        visible = true,
                        result = result,
                        isMetric = true,
                        renameInProgress = false,
                        renameError = null,
                        onDismiss = {},
                        onDelete = {},
                        onRenameOpen = {},
                        onRenameConfirm = {
                            renamedTo = it
                            result = result.copy(displayTitle = it, successMessageRes = R.string.gpx_gpx_renamed)
                        },
                    )
                }
            }
        }

        composeRule.onNode(isEditable()).performTextReplacement("Mountain loop")
        composeRule.onNodeWithText("OK").performClick()
        composeRule.onNodeWithText("Done").performScrollTo().assertIsDisplayed()
        assertEquals("Mountain loop", renamedTo)
    }

    @Test
    fun failedRenameKeepsNameEditableAndShowsError() {
        var error by mutableStateOf<String?>(null)
        composeRule.setContent {
            withWearDeviceConfig(SmallRoundWatchMaxText) {
                GlanceMapTheme {
                    RouteToolResultDialog(
                        visible = true,
                        result = savedRoute,
                        isMetric = true,
                        renameInProgress = false,
                        renameError = error,
                        onDismiss = {},
                        onDelete = {},
                        onRenameOpen = { error = null },
                        onRenameConfirm = { error = "Name already exists" },
                    )
                }
            }
        }

        composeRule.onNode(isEditable()).performTextReplacement("Existing route")
        composeRule.onNodeWithText("OK").performClick()
        composeRule.onNodeWithText("Name already exists").performScrollTo().assertIsDisplayed()
        composeRule.onNode(isEditable()).assertExists()
        composeRule.onNodeWithText("Done").assertDoesNotExist()
    }
}

private val savedRoute =
    RouteToolSaveResult(
        fileName = "Route.gpx",
        filePath = "/Route.gpx",
        displayTitle = "Route",
        distanceMeters = 1000.0,
        elevationGainMeters = 20.0,
        elevationLossMeters = 20.0,
        estimatedDurationSec = 600.0,
        replacedCurrent = false,
        promptForName = true,
    )
