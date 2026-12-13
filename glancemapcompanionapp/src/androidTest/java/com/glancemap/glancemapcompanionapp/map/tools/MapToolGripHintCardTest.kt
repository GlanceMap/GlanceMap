package com.glancemap.glancemapcompanionapp.map.tools

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
        // The drag comes first, each gesture over what it does, with Got it on its row; the two taps share a row.
        listOf(
            R.string.map_tool_grip_hint_drag,
            R.string.map_tool_grip_hint_drag_detail,
            R.string.map_tool_grip_hint_tap_left,
            R.string.map_tool_grip_hint_tap_left_detail,
            R.string.map_tool_grip_hint_tap_right,
            R.string.map_tool_grip_hint_tap_right_detail,
        ).forEach { composeRule.onNodeWithText(text.getString(it), useUnmergedTree = true).assertExists() }
        val card = composeRule.onNodeWithTag("map-tool-grip-hint").getUnclippedBoundsInRoot()
        val gotIt = composeRule.onNodeWithText(text.getString(R.string.map_tool_grip_hint_dismiss))
        val button = gotIt.getUnclippedBoundsInRoot()
        val tapLeft = composeRule.onNodeWithText(text.getString(R.string.map_tool_grip_hint_tap_left), useUnmergedTree = true)
        // Got it sits at the top right, above the tap row.
        assertTrue(button.right > card.left + (card.right - card.left) / 2)
        assertTrue(button.bottom <= tapLeft.getUnclippedBoundsInRoot().top)
        gotIt.performClick()
        composeRule.runOnIdle { assertEquals(1, dismissed) }
    }
}
