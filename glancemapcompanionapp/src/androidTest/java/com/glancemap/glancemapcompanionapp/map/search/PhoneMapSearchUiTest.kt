package com.glancemap.glancemapcompanionapp.map.search

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.defaultPhoneMapCamera
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhoneMapSearchUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun compactSearchInputTakesFocusImmediatelyAndScaleKeepsPhysicalWidthAtLargeFontSize() {
        val state = mutableStateOf(PhoneMapSearchUiState())
        val expanded = mutableStateOf(false)
        var submissions = 0
        setNarrowSearchContent(state, expanded) { submissions += 1 }
        composeRule.onNodeWithTag("map-search-open").performClick()
        composeRule
            .onNodeWithTag("map-search-input")
            .assertIsFocused()
            .performTextInput("Grenoble")
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(1)
        composeRule.runOnIdle {
            assertTrue(expanded.value)
            assertEquals("Grenoble", state.value.query)
            assertEquals(0, submissions)
        }
        val bar =
            composeRule
                .onNodeWithTag("map-search-scale-bar", useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot
        val scaleNodes =
            composeRule.onAllNodes(
                androidx.compose.ui.test
                    .hasText("m", substring = true),
                useUnmergedTree = true,
            )
        val metresLabel =
            scaleNodes
                .fetchSemanticsNodes()
                .mapNotNull { node ->
                    node.config[androidx.compose.ui.semantics.SemanticsProperties.Text]
                        .firstOrNull()
                        ?.text
                        ?.takeIf { it.endsWith(" m") }
                }.single()
        assertEquals(metresLabel.removeSuffix(" m").toDouble(), bar.width * 2.0, 2.1)
        assertTrue(bar.left >= 0f && bar.width > 0f)
    }

    @Test
    fun theLoupeStaysWhereItIsWhenTheSearchOpens() {
        setSearchContent(mutableStateOf(PhoneMapSearchUiState()), mutableStateOf(false), {}, {})
        val label = composeRule.activity.getString(R.string.map_search_action)

        fun loupe() =
            composeRule
                .onNodeWithContentDescription(label, useUnmergedTree = true)
                .fetchSemanticsNode()
                .boundsInRoot.center
        val closed = loupe()
        composeRule.onNodeWithTag("map-search-open").performClick()
        composeRule.onNodeWithTag("map-search-input").assertIsFocused()
        val open = loupe()
        assertEquals("down", closed.y, open.y, 1f)
        assertEquals("across", closed.x, open.x, 1f)
    }

    @Test
    fun typingUsesOneInlineFieldAndOnlySubmissionSearches() {
        val state = mutableStateOf(PhoneMapSearchUiState(online = false))
        val expanded = mutableStateOf(false)
        var submissions = 0
        val result = PhoneMapSearchResult("fixture", "Museum", "source.poi", PhoneMapCoordinate(48.85, 2.35))
        var selected: PhoneMapSearchResult? = null
        val onlineLabel = composeRule.activity.getString(R.string.map_search_online_enabled)
        val closeLabel = composeRule.activity.getString(R.string.common_action_close)
        setSearchContent(
            state,
            expanded,
            onSearch = { submissions += 1 },
            onResultSelected = { selected = it },
        )
        composeRule
            .onNodeWithText(
                composeRule.activity.getString(R.string.map_search_offline_scope),
            ).assertDoesNotExist()
        composeRule.onNodeWithTag("map-search-input").assertDoesNotExist()
        composeRule.onNodeWithTag("map-search-open").performClick()
        composeRule
            .onNodeWithTag("map-search-input")
            .assertIsFocused()
            .performTextInput("Museum")
        composeRule.onAllNodes(hasSetTextAction()).assertCountEquals(1)
        composeRule
            .onNodeWithText(
                composeRule.activity.getString(R.string.map_search_offline_scope),
            ).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, submissions) }
        composeRule
            .onNodeWithContentDescription(onlineLabel)
            .assertIsOff()
            .performClick()
            .assertIsOn()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.map_search_attribution)).assertIsDisplayed()
        composeRule
            .onNodeWithText(
                composeRule.activity.getString(R.string.map_search_offline_scope),
            ).assertDoesNotExist()
        composeRule.onNodeWithTag("map-search-input").performClick().performImeAction()
        composeRule.runOnIdle {
            assertEquals("Museum", state.value.query)
            assertEquals(1, submissions)
            state.value = state.value.copy(searched = true, reply = PhoneMapSearchReply(listOf(result)))
        }
        composeRule.onNodeWithText("source.poi").performClick()
        composeRule.runOnIdle { assertEquals(result, selected) }
        // Selecting a result collapses the search back to the loupe.
        composeRule.onNodeWithTag("map-search-input").assertDoesNotExist()
        composeRule.onNodeWithContentDescription(closeLabel).assertDoesNotExist()
        composeRule.onNodeWithTag("map-search-open").performClick()
        composeRule.onNodeWithContentDescription(closeLabel).performClick()
        composeRule.onNodeWithTag("map-search-input").assertDoesNotExist()
        composeRule.runOnIdle { assertEquals("Museum", state.value.query) }
        composeRule.onNodeWithTag("map-search-open").performClick()
        composeRule.onNodeWithTag("map-search-input").assertIsFocused()
        composeRule.runOnIdle { assertEquals(1, submissions) }
    }

    private fun setNarrowSearchContent(
        state: MutableState<PhoneMapSearchUiState>,
        expanded: MutableState<Boolean>,
        onSearch: () -> Unit,
    ) {
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1.7f)) {
                MaterialTheme {
                    Box(modifier = Modifier.width(320.dp).padding(horizontal = 72.dp)) {
                        PhoneMapSearchControl(
                            presentation =
                                PhoneMapSearchControlState(
                                    state.value,
                                    expanded.value,
                                    { PhoneMapCameraSnapshot(48.85, 2.35, 14.0, groundResolutionMetersPerPixel = 2.0) },
                                    isMetric = true,
                                ),
                            actions =
                                PhoneMapSearchActions(
                                    onFocus = { expanded.value = true },
                                    onQueryChanged = { state.value = state.value.copy(query = it) },
                                    onOnlineChanged = {},
                                    onSearch = onSearch,
                                    onResultSelected = {},
                                    onDismiss = { expanded.value = false },
                                ),
                        )
                    }
                }
            }
        }
    }

    private fun setSearchContent(
        state: MutableState<PhoneMapSearchUiState>,
        expanded: MutableState<Boolean>,
        onSearch: () -> Unit,
        onResultSelected: (PhoneMapSearchResult) -> Unit,
    ) {
        composeRule.setContent {
            val actions =
                PhoneMapSearchActions(
                    onFocus = { expanded.value = true },
                    onQueryChanged = { state.value = state.value.copy(query = it) },
                    onOnlineChanged = { state.value = state.value.copy(online = it) },
                    onSearch = onSearch,
                    onResultSelected = {
                        onResultSelected(it)
                        expanded.value = false
                    },
                    onDismiss = { expanded.value = false },
                )
            MaterialTheme {
                Column(Modifier.width(320.dp)) {
                    PhoneMapSearchControl(
                        presentation =
                            PhoneMapSearchControlState(
                                state.value,
                                expanded.value,
                                { defaultPhoneMapCamera },
                                true,
                            ),
                        actions = actions,
                    )
                    if (expanded.value) PhoneMapSearchPanel(state.value, actions)
                }
            }
        }
    }

    @Test
    fun onlineSearchChoiceSurvivesPreferenceReloadAndOtherSettingsChanges() {
        val context =
            object : ContextWrapper(composeRule.activity.applicationContext) {
                override fun getApplicationContext(): Context = this

                override fun getSharedPreferences(
                    name: String,
                    mode: Int,
                ) = super.getSharedPreferences("photon_search_test_$name", mode)
            }
        val storage = context.getSharedPreferences("phone_general_settings", Context.MODE_PRIVATE)
        storage.edit().clear().commit()
        try {
            val preferences = PhoneGeneralSettingsPreferences(context)
            assertTrue(preferences.isOnlineSearchEnabled())
            preferences.setOnlineSearchEnabled(false)
            preferences.save(preferences.load().copy(isMetric = false))
            assertFalse(PhoneGeneralSettingsPreferences(context).isOnlineSearchEnabled())
            preferences.setOnlineSearchEnabled(true)
            assertTrue(PhoneGeneralSettingsPreferences(context).isOnlineSearchEnabled())
        } finally {
            storage.edit().clear().commit()
        }
    }

    @Test
    fun selectedResultSurvivesSavedStateRestoration() {
        val restoration = StateRestorationTester(composeRule)
        lateinit var selection: MutableState<PhoneMapSearchResult?>
        val result = PhoneMapSearchResult("fixture", "Museum", "Paris", PhoneMapCoordinate(48.85, 2.35))
        restoration.setContent {
            selection = rememberSaveable(stateSaver = phoneMapSearchResultSaver) { mutableStateOf(null) }
        }
        composeRule.runOnIdle { selection.value = result }
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle { assertEquals(result, selection.value) }
    }
}
