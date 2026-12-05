package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.poi.PhonePoiCreationActions
import com.glancemap.glancemapcompanionapp.map.poi.PhonePoiCreationCoordinator
import com.glancemap.glancemapcompanionapp.map.poi.PhonePoiCreationSheet
import com.glancemap.glancemapcompanionapp.map.poi.PhonePoiCreationSlots
import com.glancemap.glancemapcompanionapp.map.poi.PhonePoiCreationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

@RunWith(AndroidJUnit4::class)
class PhonePoiCreationCoordinatorUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun choosingCoordinatesAndSavingUsesTheCoordinatorAndClosesTheSheet() {
        val saved = AtomicReference<Pair<PhoneMapCoordinate, String>?>(null)
        val completed = AtomicBoolean(false)
        val slots =
            PhonePoiCreationSlots(
                point = mutableStateOf(null),
                dialogVisible = mutableStateOf(true),
                active = mutableStateOf(false),
                name = mutableStateOf(""),
                busy = mutableStateOf(false),
                error = mutableStateOf(false),
            )
        compose.setContent {
            val scope = rememberCoroutineScope()
            val coordinator =
                PhonePoiCreationCoordinator(
                    slots = slots,
                    create = { point, name -> saved.set(point to name) },
                    onCreated = { completed.set(true) },
                    onCoordinatesSelected = {},
                )
            MaterialTheme {
                if (slots.dialogVisible.value) {
                    PhonePoiCreationSheet(
                        state =
                            PhonePoiCreationState(
                                slots.point.value,
                                slots.name.value,
                                slots.busy.value,
                                slots.error.value,
                            ),
                        coordinateSeed = PhoneMapCoordinate(45.0, 6.0),
                        actions =
                            PhonePoiCreationActions(
                                onPickMap = coordinator::pickMap,
                                onCoordinatesSelected = coordinator::selectCoordinates,
                                onNameChanged = coordinator::changeName,
                                onSave = { coordinator.save(scope) },
                                onDismiss = coordinator::dismiss,
                            ),
                    )
                }
            }
        }
        compose.onNodeWithText(compose.activity.getString(R.string.poi_creation_type_coordinates)).performClick()
        compose.onNodeWithTag("poi-use-coordinates").performScrollTo().performClick()
        compose.onNodeWithTag("poi-name").performTextReplacement("Camp")
        compose.onNodeWithTag("poi-save").performScrollTo().performClick()
        compose.waitUntil(5_000) { completed.get() }
        compose.runOnIdle {
            assertEquals(PhoneMapCoordinate(45.0, 6.0) to "Camp", saved.get())
            assertFalse(slots.dialogVisible.value)
        }
    }
}
