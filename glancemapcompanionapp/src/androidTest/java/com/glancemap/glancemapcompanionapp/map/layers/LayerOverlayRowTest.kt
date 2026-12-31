package com.glancemap.glancemapcompanionapp.map.layers

import androidx.activity.ComponentActivity
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Anchor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LayerOverlayRowTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val chosen = mutableStateOf(false)
    private val block = mutableStateOf<LayerOverlayBlock?>(null)

    @Test
    fun tileTogglesAndExplainsWhyItIsUnavailable() {
        composeRule.setContent { MaterialTheme { LayerOverlayRow(LayerOverlayRowState(listOf(spec()))) } }
        val tile = composeRule.onNodeWithTag("layer-overlay-marks")
        val reason = composeRule.activity.getString(LayerOverlayBlock.NO_INTERNET.reason)
        val note = composeRule.activity.getString(R.string.map_layer_overlay_seamarks_note)

        tile.assertIsEnabled().assertIsNotSelected().performTouchInput { click() }
        tile.assertIsSelected()
        composeRule.onNodeWithText(note).assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(6_000)
        composeRule.onNodeWithText(note).assertDoesNotExist()
        composeRule.runOnIdle { block.value = LayerOverlayBlock.NO_INTERNET }
        tile
            .assertIsNotEnabled()
            .assertIsNotSelected()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, reason))
        composeRule.onNodeWithText(reason).assertDoesNotExist()
        tile.performTouchInput { click() }
        composeRule.onNodeWithText(reason).assertIsDisplayed()
        composeRule.runOnIdle {
            assertTrue(chosen.value)
            block.value = null
        }
        tile.assertIsEnabled().assertIsSelected()
        composeRule.onNodeWithText(reason).assertDoesNotExist()
    }

    @Test
    fun theReasonClosesOnASecondTapAndByItself() {
        chosen.value = true
        block.value = LayerOverlayBlock.NO_INTERNET
        composeRule.setContent { MaterialTheme { LayerOverlayRow(LayerOverlayRowState(listOf(spec()))) } }
        val tile = composeRule.onNodeWithTag("layer-overlay-marks")
        val reason = composeRule.activity.getString(LayerOverlayBlock.NO_INTERNET.reason)

        tile.performTouchInput { click() }
        composeRule.onNodeWithText(reason).assertIsDisplayed()
        tile.performTouchInput { click() }
        composeRule.onNodeWithText(reason).assertDoesNotExist()

        tile.performTouchInput { click() }
        composeRule.mainClock.advanceTimeBy(3_000)
        composeRule.onNodeWithText(reason).assertIsDisplayed()
        composeRule.mainClock.advanceTimeBy(3_000)
        composeRule.onNodeWithText(reason).assertDoesNotExist()
    }

    private fun spec() =
        LayerOverlaySpec(
            id = "marks",
            label = R.string.map_layer_overlay_seamarks,
            icon = Icons.Filled.Anchor,
            chosen = chosen.value,
            block = block.value,
            note = R.string.map_layer_overlay_seamarks_note,
            onChange = { chosen.value = it },
        )
}
