package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneMapContentDialogsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun renamePassesEditedNameAndDisplaysErrors() {
        val state =
            PhoneMapContentDialogState().apply {
                name = "old map"
                error = "Rename failed"
            }
        var confirmedName: String? = null
        composeRule.setContent {
            PhoneMapContentRenameDialog(
                state = state,
                onDismiss = {},
                onConfirm = { confirmedName = state.name },
            )
        }

        composeRule.onNodeWithText("Rename failed").assertIsDisplayed()
        composeRule.onNodeWithText("old map").performTextReplacement("new map")
        composeRule.onNode(hasText(text(R.string.map_content_action_rename)) and hasClickAction()).performClick()
        composeRule.runOnIdle { assertEquals("new map", confirmedName) }
    }

    @Test
    fun busyDeleteDisablesActionsAndShowsError() {
        composeRule.setContent {
            PhoneMapContentDeleteDialog(
                name = "example.map",
                error = "Delete failed",
                busy = true,
                onDismiss = {},
                onConfirm = {},
            )
        }

        composeRule.onNodeWithText("Delete failed").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.map_content_delete_message, "example.map")).assertIsDisplayed()
        composeRule.onNode(hasText(text(R.string.map_content_action_delete)) and hasClickAction()).assertIsNotEnabled()
        composeRule.onNode(hasText(text(R.string.map_poi_cancel)) and hasClickAction()).assertIsNotEnabled()
    }

    @Test
    fun failedRenameCanBeEditedAndRetried() {
        val target = PhoneMapManagedContent.OfflineMap(PhoneOfflineMap(File("old.map"), "fixture"))
        val state = PhoneMapContentDialogState().apply { openRename(target) }
        var attempts = 0
        var savedName: String? = null
        composeRule.setContent {
            val scope = rememberCoroutineScope()
            PhoneMapContentDialogs(
                state = state,
                visible = true,
                scope = scope,
                renameContent = { _, name ->
                    attempts++
                    if (attempts == 1) error("Rename failed")
                    savedName = name
                },
                deleteContent = {},
            )
        }

        val confirm = hasText(text(R.string.map_content_action_rename)) and hasClickAction()
        composeRule.onNode(confirm).performClick()
        composeRule.onNodeWithText("Rename failed").assertIsDisplayed()
        composeRule.onNodeWithText("old").performTextReplacement("new")
        composeRule.onNodeWithText("Rename failed").assertDoesNotExist()
        composeRule.onNode(confirm).performClick()
        composeRule.runOnIdle {
            assertEquals("new", savedName)
            assertNull(state.renameTarget)
        }
    }

    private fun text(
        id: Int,
        vararg args: Any,
    ): String = InstrumentationRegistry.getInstrumentation().targetContext.getString(id, *args)
}
