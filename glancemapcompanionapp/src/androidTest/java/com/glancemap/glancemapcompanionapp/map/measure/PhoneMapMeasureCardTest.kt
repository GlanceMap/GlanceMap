package com.glancemap.glancemapcompanionapp.map.measure

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapMeasureCardTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val climb = PhoneMapMeasureSlope(1_240.0, 1_527.0, 1_713.0)
    private val longDescent = PhoneMapMeasureSlope(12_400.0, 2_713.0, 987.0)

    private val slope = mutableStateOf(climb)
    private val open = mutableStateOf(false)
    private var cleared = 0

    @Test
    fun aTapOpensAndClosesTheDrawingAndTheCloseButtonOnlyClears() {
        showCard()
        drawing().assertDoesNotExist()

        composeRule.onNodeWithText("+186 m").performClick()
        drawing().assertIsDisplayed()
        composeRule.onNodeWithText("+186 m").performClick()
        drawing().assertDoesNotExist()

        composeRule
            .onNodeWithContentDescription(composeRule.activity.getString(R.string.map_popup_clear))
            .performClick()
        composeRule.runOnIdle { assertEquals(1, cleared) }
        drawing().assertDoesNotExist()
    }

    @Test
    fun everyValueFitsInOneLowRowOnASmallPhone() {
        showCard()
        listOf(climb, longDescent).forEach { measured ->
            composeRule.runOnIdle { slope.value = measured }
            composeRule.waitForIdle()
            val height = composeRule.onNodeWithTag(CARD).getUnclippedBoundsInRoot().height
            assertTrue("card height $height", height <= 80.dp)
        }
    }

    @Test
    fun aShorterValueDoesNotMoveTheOtherColumns() {
        slope.value = longDescent
        showCard()
        val distance = composeRule.activity.getString(R.string.map_popup_stat_distance)
        val before = composeRule.onNodeWithText(distance).getUnclippedBoundsInRoot()

        // Both heights unknown: every value but the distance becomes a dash.
        composeRule.runOnIdle { slope.value = PhoneMapMeasureSlope(12_400.0, null, null) }
        composeRule.waitForIdle()
        assertEquals(before, composeRule.onNodeWithText(distance).getUnclippedBoundsInRoot())
    }

    private fun showCard() {
        composeRule.setContent {
            MaterialTheme {
                Box(Modifier.requiredWidth(360.dp)) {
                    PhoneMapMeasureCard(
                        texts = slope.value.texts(isMetric = true),
                        drawingOpen = open.value,
                        onToggleDrawing = { open.value = !open.value },
                        onClear = { cleared += 1 },
                    )
                }
            }
        }
    }

    /** Screen readers skip the drawing, so only the unmerged tree has it. */
    private fun drawing() = composeRule.onNodeWithTag(DRAWING, useUnmergedTree = true)

    private companion object {
        const val CARD = "map-result-card"
        const val DRAWING = "map-measure-drawing"
    }
}
