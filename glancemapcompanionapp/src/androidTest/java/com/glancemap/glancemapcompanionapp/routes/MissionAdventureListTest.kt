package com.glancemap.glancemapcompanionapp.routes

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.ui.theme.GlanceMapTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MissionAdventureListTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val adventures =
        listOf(
            MissionAdventure("a", "GR34 Brittany", "2026-06-06", "2026-06-14", people = 2),
            MissionAdventure("b", "Alps", "2026-07-01", "2026-07-03"),
        )

    @Test
    fun showsOneNewAdventureButtonAndDayStatus() {
        setContent(
            MissionPlanUiState(
                isLoading = false,
                adventures = adventures,
                adventureInfo = mapOf("a" to MissionAdventureListInfo(hikingDays = 3, restDays = 1, daysWithRoute = 3)),
            ),
        )

        assertEquals(1, composeRule.onAllNodesWithText(text(R.string.adventure_new)).fetchSemanticsNodes().size)
        composeRule.onNodeWithText("3 hiking days").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.adventure_list_no_gpx)).assertIsDisplayed()
    }

    @Test
    fun rowMenuSharesThatAdventure() {
        var shared: Set<String>? = null
        setContent(MissionPlanUiState(isLoading = false, adventures = adventures), onShare = { shared = it })

        composeRule.onNodeWithTag("adventure-menu-b").performClick()
        composeRule.onNodeWithTag("adventure-share").performClick()

        composeRule.runOnIdle { assertEquals(setOf("b"), shared) }
    }

    @Test
    fun longPressSelectsAndDeletesSeveralAfterConfirming() {
        var deleted: Set<String>? = null
        setContent(MissionPlanUiState(isLoading = false, adventures = adventures), onDeleteMany = { deleted = it })

        composeRule.onNodeWithTag("adventure-row-a").performTouchInput { longClick() }
        composeRule.onNodeWithTag("adventure-row-b").performClick()
        composeRule.onNodeWithText("2 selected").assertIsDisplayed()
        composeRule.onNodeWithTag("adventure-new").assertDoesNotExist()
        composeRule.onNodeWithTag("adventure-delete-selected").performClick()
        composeRule.onNodeWithTag("adventure-delete-many-confirm").performClick()

        composeRule.runOnIdle { assertEquals(setOf("a", "b"), deleted) }
    }

    private fun setContent(
        state: MissionPlanUiState,
        onShare: (Set<String>) -> Unit = {},
        onDeleteMany: (Set<String>) -> Unit = {},
    ) {
        composeRule.setContent {
            GlanceMapTheme {
                MissionPlanScreen(
                    uiState = state,
                    gpxLibrary = MissionGpxLibrary(),
                    onBack = {},
                    onSaveAdventure = { _, _ -> },
                    onSelectAdventure = {},
                    onAddBlankDay = {},
                    onAssignRoute = { _, _ -> },
                    onImportRoute = { _, _ -> },
                    onCreateRoute = {},
                    onSetToday = {},
                    onChangeDay = { _, _ -> },
                    onMoveDay = { _, _ -> },
                    onRemoveDay = {},
                    onLoadDayWeather = { _, _ -> },
                    onRetry = {},
                    onDeleteAdventures = onDeleteMany,
                    onShareAdventures = { ids, _ -> onShare(ids) },
                )
            }
        }
    }

    private fun text(id: Int): String = composeRule.activity.getString(id)
}
