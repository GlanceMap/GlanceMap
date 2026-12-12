package com.glancemap.glancemapcompanionapp.map.tools

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MapToolGripHintCardTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun explainsBothGripTapsAndTheDragAndDismisses() {
        var dismissed = 0
        composeRule.setContent { MaterialTheme { MapToolGripHintCard(onDismiss = { dismissed++ }) } }
        val text = composeRule.activity
        // The two taps share a row, each gesture over what it does; the drag stays one line under them.
        listOf(
            R.string.map_tool_grip_hint_tap_left,
            R.string.map_tool_grip_hint_tap_left_detail,
            R.string.map_tool_grip_hint_tap_right,
            R.string.map_tool_grip_hint_tap_right_detail,
        ).forEach { composeRule.onNodeWithText(text.getString(it), useUnmergedTree = true).assertExists() }
        composeRule
            .onNodeWithText(
                "${text.getString(R.string.map_tool_grip_hint_drag)} · ${text.getString(R.string.map_tool_grip_hint_drag_detail)}",
            ).assertExists()
        composeRule.onNodeWithTag("map-tool-grip-hint").assertExists()
        composeRule.onNodeWithText(text.getString(R.string.map_tool_grip_hint_dismiss)).performClick()
        composeRule.runOnIdle { assertEquals(1, dismissed) }
    }
}
