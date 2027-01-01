package com.glancemap.glancemapcompanionapp.library

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PhoneLibraryFoldersUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val organization = mutableStateOf(PhoneLibraryOrganization())
    private var sent: List<PhoneLibraryItem> = emptyList()
    private var folderSequence = 0

    @Test
    fun searchIsImmediatelyAvailableAndRootHeadingIsHidden() {
        setContent()
        composeRule.onNodeWithText(label(R.string.library_folder_root)).assertDoesNotExist()
        composeRule.onNodeWithTag("library-search").assertIsDisplayed().performTextInput("missing")
        composeRule.onNodeWithText("Forest loop").assertDoesNotExist()
    }

    @Test
    fun createsNestedFoldersMovesAnEntryAndBackGoesToTheParent() {
        setContent()
        createFolder("Alps")
        composeRule.onNodeWithTag("library-folder-folder-1").performClick()
        createFolder("Day 1")
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasText("Forest loop"))
        composeRule.onNodeWithTag("library-gpx-overflow-gpx/route").performClick()
        composeRule.onNodeWithTag("library-gpx-move").performClick()
        composeRule.onNodeWithText("Alps / Day 1").performClick()
        assertEquals("folder-2", organization.value.entry(PhoneLibraryItem.Gpx(libraryTestRoute())).folderId)
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasTestTag("library-folder-folder-1"))
        composeRule.onNodeWithTag("library-folder-folder-1").performClick()
        composeRule.onNodeWithTag("library-folder-folder-2").performClick()
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasText("Forest loop"))
        composeRule.onNodeWithText("Forest loop").assertIsDisplayed()
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.onNodeWithTag("library-folder-folder-2").assertIsDisplayed()
    }

    @Test
    fun hikeBikeAndRecordingFiltersKeepTheirSelectionsDistinct() {
        val route = PhoneLibraryItem.Gpx(libraryTestRoute())
        val recording =
            PhoneLibraryItem.Gpx(
                libraryTestRoute().copy(id = "recording", displayName = "Coast ride", isRecording = true),
            )
        organization.value =
            organization.value.classify(route, PhoneLibraryActivity.HIKE).classify(recording, PhoneLibraryActivity.BIKE)
        setContent(listOf(route, recording))
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasTestTag("library-kind-RECORDING"))
        composeRule.onNodeWithTag("library-kind-RECORDING").performClick()
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasText("Coast ride"))
        composeRule.onNodeWithText("Coast ride").assertIsDisplayed()
        composeRule.onNodeWithText("Forest loop").assertDoesNotExist()
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasTestTag("library-activity-HIKE"))
        composeRule.onNodeWithTag("library-activity-HIKE").performScrollTo().performClick()
        composeRule.onNodeWithText("Coast ride").assertDoesNotExist()
        composeRule.onNodeWithTag("library-activity-BIKE").performScrollTo().performClick()
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasText("Coast ride"))
        composeRule.onNodeWithText("Coast ride").assertIsDisplayed()
    }

    @Test
    fun routeDetailsShowTheSummaryTheMainActionAndTheSmallerActions() {
        setContent()
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasText("Forest loop"))
        composeRule.onNodeWithText("Forest loop").performClick()
        listOf(
            "library-details-summary",
            "library-classify-HIKE",
            "library-details-main",
            "library-details-appearance",
            "library-details-edit-gpx",
        ).forEach { composeRule.onNodeWithTag(it).performScrollTo().assertExists() }
    }

    @Test
    fun activityChoiceUpdatesTheItemWithoutChangingMapVisibility() {
        setContent()
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasText("Forest loop"))
        composeRule.onNodeWithText("Forest loop").performClick()
        composeRule.onNodeWithTag("library-classify-HIKE").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("library-classify-UNSPECIFIED").assertDoesNotExist()
        composeRule.onNodeWithTag("library-classify-BIKE").performScrollTo().performClick()
        composeRule.onNodeWithText(label(R.string.common_action_close)).performClick()
        assertEquals(
            PhoneLibraryActivity.BIKE,
            organization.value.entry(PhoneLibraryItem.Gpx(libraryTestRoute())).activity,
        )
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasTestTag("library-activity-BIKE"))
        composeRule.onNodeWithTag("library-activity-BIKE").performScrollTo().performClick()
        composeRule.onNodeWithTag("library-list").performScrollToNode(hasText("Forest loop"))
        composeRule.onNodeWithText("Forest loop").assertIsDisplayed()
    }

    @Test
    fun savedFoldersRestoreAndDamagedMetadataIsNotOverwrittenOnLoad() {
        val preferenceName = "library-organization-test-" + UUID.randomUUID()
        val context =
            object : ContextWrapper(composeRule.activity) {
                override fun getSharedPreferences(
                    name: String,
                    mode: Int,
                ) = super.getSharedPreferences(preferenceName, mode)
            }
        try {
            val item = PhoneLibraryItem.Gpx(libraryTestRoute())
            val stored =
                PhoneLibraryOrganization()
                    .createFolder("trip", "Trip", null)
                    .move(item, "trip")
                    .classify(item, PhoneLibraryActivity.HIKE)
            PhoneLibraryOrganizationStore(context).save(stored)
            assertEquals(stored, PhoneLibraryOrganizationStore(context).load())
            val preferences = context.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
            preferences.edit().putString("organization", "damaged json").commit()
            assertThrows(IOException::class.java) { PhoneLibraryOrganizationStore(context).load() }
            assertEquals("damaged json", preferences.getString("organization", null))
        } finally {
            composeRule.activity.deleteSharedPreferences(preferenceName)
        }
    }

    @Test
    fun foldersRenameAndDeleteOnlyAfterConfirmation() {
        setContent()
        createFolder("Alps")
        composeRule.onNodeWithTag("library-folder-menu-folder-1").performClick()
        composeRule.onNodeWithTag("library-folder-rename").performClick()
        composeRule.onNodeWithTag("library-folder-rename-name").performTextClearance()
        composeRule.onNodeWithTag("library-folder-rename-name").performTextInput("Pyrenees")
        composeRule.onNodeWithTag("library-folder-rename-confirm").performClick()
        composeRule.onNodeWithText("Pyrenees").assertExists()
        composeRule.onNodeWithTag("library-folder-menu-folder-1").performClick()
        composeRule.onNodeWithTag("library-folder-delete").performClick()
        composeRule.onNodeWithText(label(R.string.common_action_cancel)).performClick()
        composeRule.onNodeWithText("Pyrenees").assertExists()
        composeRule.onNodeWithTag("library-folder-menu-folder-1").performClick()
        composeRule.onNodeWithTag("library-folder-delete").performClick()
        composeRule.onNodeWithTag("library-folder-delete-confirm").performClick()
        composeRule.onNodeWithText("Pyrenees").assertDoesNotExist()
    }

    @Test
    fun selectedRoutesMoveTogetherAndFoldersCountWhatIsOnTheMap() {
        val route = PhoneLibraryItem.Gpx(libraryTestRoute())
        val recording =
            PhoneLibraryItem.Gpx(
                libraryTestRoute().copy(id = "recording", displayName = "Coast ride", isRecording = true),
            )
        setContent(listOf(route, recording))
        createFolder("Alps")
        composeRule.onNodeWithTag("library-gpx-overflow-${route.key}").performClick()
        composeRule.onNodeWithTag("library-gpx-select").performClick()
        composeRule.onNodeWithTag("library-selection-header").assertIsDisplayed()
        composeRule.onNodeWithTag("library-item-${recording.key}").performClick()
        composeRule.onNodeWithTag("library-selection-move").performClick()
        composeRule.onNodeWithTag("library-move-to-folder-1").performClick()
        composeRule.runOnIdle {
            assertEquals("folder-1", organization.value.entry(route).folderId)
            assertEquals("folder-1", organization.value.entry(recording).folderId)
        }
        composeRule.onNodeWithTag("library-selection-header").assertDoesNotExist()
        composeRule.onNodeWithTag("library-folder-count-folder-1").assertTextEquals("0/1")
        composeRule.onNodeWithTag("library-folder-folder-1").performClick()
        composeRule.onNodeWithTag("library-folder-show-all").assertIsDisplayed()
    }

    @Test
    fun selectedRoutesAreSentTogetherAndBecomeBikeRoutesTogether() {
        val route = PhoneLibraryItem.Gpx(libraryTestRoute())
        val other = PhoneLibraryItem.Gpx(libraryTestRoute().copy(id = "other", displayName = "Coast ride"))
        setContent(listOf(route, other))
        composeRule.onNodeWithTag("library-gpx-overflow-${route.key}").performClick()
        composeRule.onNodeWithTag("library-gpx-select").performClick()
        composeRule.onNodeWithTag("library-item-${other.key}").performClick()

        composeRule.onNodeWithTag("library-selection-more").performClick()
        composeRule.onNodeWithTag("library-selection-bike").performClick()
        composeRule.runOnIdle {
            assertEquals(PhoneLibraryActivity.BIKE, organization.value.entry(route).activity)
            assertEquals(PhoneLibraryActivity.BIKE, organization.value.entry(other).activity)
        }
        // The selection stays for the next action, and ends when the routes go to Send to watch.
        composeRule.onNodeWithTag("library-selection-send-watch").performClick()
        composeRule.runOnIdle { assertEquals(setOf(route.key, other.key), sent.map { it.key }.toSet()) }
        composeRule.onNodeWithTag("library-selection-more").assertDoesNotExist()
    }

    private fun createFolder(name: String) {
        composeRule.onNodeWithTag("library-list-menu").performClick()
        composeRule.onNodeWithTag("library-new-folder").performClick()
        composeRule.onNodeWithTag("library-folder-name").performTextInput(name)
        composeRule.onNodeWithText(label(R.string.library_folder_create)).performClick()
    }

    private fun label(resource: Int) = composeRule.activity.getString(resource)

    private fun setContent(items: List<PhoneLibraryItem> = listOf(PhoneLibraryItem.Gpx(libraryTestRoute()))) {
        val mapState = mutableStateOf(libraryTestMapState(composeRule.activity))
        val menu = PhoneLibraryHeaderMenuSlot()
        composeRule.setContent {
            MaterialTheme {
                // The header draws the list menu in the app; here it sits above the list.
                Column {
                    menu.content?.invoke()
                    LibraryPanelContent(
                        PhoneLibraryListState(
                            items,
                            PhoneLibraryFilter.GPX,
                            organization = organization.value,
                            searchOpen = true,
                        ),
                        mapState.value,
                        libraryTestMapActions(mapState),
                        libraryTestActions().copy(
                            headerMenu = menu,
                            onSendGpx = { sent = it },
                            organization =
                                PhoneLibraryOrganizationActions(
                                    onCreateFolder = { parent, name, category ->
                                        organization.value =
                                            organization.value.createFolder("folder-${++folderSequence}", name, parent, category)
                                    },
                                    onRenameFolder = { id, name ->
                                        organization.value = organization.value.renameFolder(id, name)
                                    },
                                    onDeleteFolder = { id -> organization.value = organization.value.deleteFolder(id) },
                                    onMoveItem = { item, folder ->
                                        organization.value = organization.value.move(item, folder)
                                    },
                                    onActivity = { item, activity ->
                                        organization.value = organization.value.classify(item, activity)
                                    },
                                ),
                        ),
                    )
                }
            }
        }
    }
}
