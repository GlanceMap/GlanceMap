package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapInteractionSlots
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapInteractionState
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureType
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoiSettings
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupEffectActions
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupEffectInputs
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupEffectSlots
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupEffects
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.poi.PoiType
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneMapPopupEffectsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun selectedPoiTimeoutRestartsAndVisibilityClearsSelection() {
        val first = PhoneMapPoi("first", "source", GeoPoint(46.0, 6.0), PoiType.GENERIC, "First", null)
        val second = first.copy(id = "second")
        val selected = mutableStateOf<PhoneMapPoi?>(null)
        var visible by mutableStateOf(true)
        val visibilityChanges = mutableListOf<Boolean>()
        val fixture = PopupFixture(selected)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            fixture.effects(
                pois = listOf(first, second),
                visible = visible,
                currentVisibility = { visible },
                onVisibility = { visibilityChanges += it },
            )
        }
        composeRule.runOnUiThread { selected.value = first }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.runOnUiThread { selected.value = second }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.runOnIdle { assertEquals(second, selected.value) }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.runOnIdle { assertNull(selected.value) }
        composeRule.runOnUiThread {
            selected.value = first
            visible = false
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.runOnIdle {
            assertNull(selected.value)
            assertEquals(listOf(true, false), visibilityChanges)
        }
    }

    @Test
    fun changingPointRestartsPreviewAndChangingSourceClearsFeatureAndPin() {
        val fixture = PopupFixture()
        var source: PhoneMapSource by mutableStateOf(PhoneMapSource.Online)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { fixture.effects(source = source) }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.runOnUiThread { fixture.point.value = PhoneMapCoordinate(46.0, 6.0) }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.runOnUiThread { fixture.point.value = PhoneMapCoordinate(47.0, 7.0) }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.runOnIdle { assertFalse(fixture.dialog.value) }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.runOnIdle { assertTrue(fixture.dialog.value) }
        composeRule.runOnUiThread {
            fixture.feature.value =
                PhoneOfflineMapFeature(
                    PhoneOfflineMapFeatureKind.POINT,
                    PhoneOfflineMapFeatureType.PEAK,
                    "Peak",
                    GeoPoint(46.0, 6.0),
                    1_000,
                )
            fixture.pin.value = PhoneMapCoordinate(46.0, 6.0)
            source = PhoneMapSource.Offline(PhoneOfflineMap(File("map.map")))
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.runOnIdle {
            assertNull(fixture.feature.value)
            assertNull(fixture.pin.value)
        }
    }

    @Test
    fun featureTimeoutKeepsPinUntilSettingRequestsItsRemoval() {
        val fixture = PopupFixture()
        var settings by mutableStateOf(PhoneMapPoiSettings(popupTimeoutSeconds = 1, tapPinClosesWithPopup = false))
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { fixture.effects(settings = settings) }
        composeRule.mainClock.advanceTimeByFrame()
        val pin = PhoneMapCoordinate(46.0, 6.0)
        composeRule.runOnUiThread {
            fixture.feature.value =
                PhoneOfflineMapFeature(
                    PhoneOfflineMapFeatureKind.POINT,
                    PhoneOfflineMapFeatureType.PEAK,
                    "Peak",
                    GeoPoint(46.0, 6.0),
                    1_000,
                )
            fixture.pin.value = pin
        }
        composeRule.mainClock.advanceTimeBy(1_200)
        composeRule.runOnIdle {
            assertNull(fixture.feature.value)
            assertEquals(pin, fixture.pin.value)
            settings = settings.copy(tapPinClosesWithPopup = true)
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.runOnIdle { assertNull(fixture.pin.value) }
    }
}

private class PopupFixture(
    val selected: androidx.compose.runtime.MutableState<PhoneMapPoi?> = mutableStateOf(null),
) {
    val feature = mutableStateOf<PhoneOfflineMapFeature?>(null)
    val pin = mutableStateOf<PhoneMapCoordinate?>(null)
    val point = mutableStateOf<PhoneMapCoordinate?>(null)
    val dialog = mutableStateOf(false)
    private val interaction =
        PhoneMapInteractionState(
            PhoneMapInteractionSlots(
                selected,
                feature,
                mutableStateOf(null),
                pin,
                mutableStateOf(null),
                mutableStateOf<Job?>(null),
            ),
        )

    @androidx.compose.runtime.Composable
    fun effects(
        pois: List<PhoneMapPoi> = emptyList(),
        visible: Boolean = true,
        currentVisibility: () -> Boolean = { visible },
        onVisibility: (Boolean) -> Unit = {},
        source: PhoneMapSource = PhoneMapSource.Online,
        settings: PhoneMapPoiSettings = PhoneMapPoiSettings(popupAutoCloseEnabled = true, popupTimeoutSeconds = 1),
    ) {
        PhoneMapPopupEffects(
            inputs = PhoneMapPopupEffectInputs(visible, pois, 0, false, source, settings),
            slots = PhoneMapPopupEffectSlots(selected, feature, pin, point, dialog),
            actions =
                PhoneMapPopupEffectActions(
                    currentVisibility = currentVisibility,
                    currentSettings = { settings },
                    currentCaptureActive = { false },
                    onVisibilityChanged = onVisibility,
                    onSourceChanged = interaction::clearForSourceChange,
                ),
        )
    }
}
