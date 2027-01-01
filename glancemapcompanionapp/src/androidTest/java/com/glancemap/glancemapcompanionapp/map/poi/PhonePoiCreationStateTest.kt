package com.glancemap.glancemapcompanionapp.map.poi

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhonePoiCreationStateTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun activityRecreationKeepsThePlaceAndTypedNameAndActionsUseNewSlots() {
        lateinit var slots: PhonePoiCreationSlots
        lateinit var coordinator: PhonePoiCreationCoordinator
        val content: @Composable () -> Unit = {
            val active = rememberSaveable { mutableStateOf(false) }
            slots = rememberPhonePoiCreationSlots(active)
            coordinator =
                PhonePoiCreationCoordinator(
                    slots,
                    create = { _, _ -> },
                    onCreated = {},
                    onCoordinatesSelected = {},
                )
        }
        compose.setContent(content)
        val point = PhoneMapCoordinate(46.0, 7.0)
        compose.runOnIdle {
            slots.active.value = true
            slots.point.value = point
            slots.dialogVisible.value = true
            slots.name.value = "Typed name"
            slots.busy.value = true
            slots.error.value = true
        }
        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.onActivity { activity -> activity.setContent(content = content) }
        compose.runOnIdle {
            assertTrue(slots.active.value)
            assertEquals(point, slots.point.value)
            assertTrue(slots.dialogVisible.value)
            assertEquals("Typed name", slots.name.value)
            assertFalse(slots.busy.value)
            assertFalse(slots.error.value)
            val moved = PhoneMapCoordinate(46.5, 7.5)
            coordinator.selectCoordinates(moved)
            assertFalse(slots.active.value)
            assertEquals(moved, slots.point.value)
            assertTrue(slots.dialogVisible.value)
        }
    }

    @Test
    fun recompositionRetainsTemporaryStateAndRebindsWhenActiveSlotChanges() {
        val first = mutableStateOf(false)
        val replacement = mutableStateOf(false)
        val currentActive = mutableStateOf(first)
        val counter = mutableStateOf(0)
        lateinit var slots: PhonePoiCreationSlots
        compose.setContent {
            slots = rememberPhonePoiCreationSlots(currentActive.value)
            key(counter.value) { }
        }
        compose.runOnIdle {
            slots.name.value = "Kept"
            counter.value++
        }
        compose.runOnIdle {
            assertEquals("Kept", slots.name.value)
            assertSame(first, slots.active)
            currentActive.value = replacement
        }
        compose.runOnIdle {
            assertSame(replacement, slots.active)
            assertEquals("Kept", slots.name.value)
        }
    }
}
