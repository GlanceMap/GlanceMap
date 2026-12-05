package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapCameraState
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPanelSlots
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewCurrentValues
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewEffect
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneMapTerrainPreviewInputs
import com.glancemap.glancemapcompanionapp.map.worldwind.PHONE_WORLDWIND_DEFAULT_TILT_DEGREES
import com.glancemap.glancemapcompanionapp.map.worldwind.PhoneWorldWindPreview
import com.glancemap.trailcore.geo.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneMapTerrainPreviewEffectTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun recreationRestoresTheRequestedPreviewWithSavedCameraAndTilt() {
        val restoration = StateRestorationTester(composeRule)
        lateinit var slots: PhoneMapTerrainPanelSlots
        lateinit var camera: MutableState<PhoneMapCameraState>
        restoration.setContent {
            val preview = remember { mutableStateOf<PhoneWorldWindPreview?>(null) }
            val requested = rememberSaveable { mutableStateOf(false) }
            val center = remember { arrayOfNulls<GeoPoint>(1) }
            val tilt = rememberSaveable { doubleArrayOf(PHONE_WORLDWIND_DEFAULT_TILT_DEGREES) }
            camera =
                rememberSaveable(stateSaver = phoneMapCameraStateSaver) {
                    mutableStateOf(PhoneMapCameraState(defaultPhoneMapCamera))
                }
            slots = PhoneMapTerrainPanelSlots(preview, requested, center, tilt)
            PhoneMapTerrainPreviewEffect(
                PhoneMapTerrainPreviewInputs(
                    source = PhoneMapSource.Online,
                    onlineSource = PhoneOnlineMapSource.OPEN_TOPO,
                    onlineProvider = PhoneMapRendererCatalog.mainOnlineRasterProvider,
                    theme = PhoneOfflineThemeCatalog.defaultConfig,
                    settings = PhoneMapSettings(onlineElevationEnabled = false),
                    terrainDataVersion = 0L,
                    camera = camera.value.camera,
                ),
                slots,
                PhoneMapTerrainPreviewCurrentValues(
                    source = { PhoneMapSource.Online },
                    settings = { PhoneMapSettings(onlineElevationEnabled = false) },
                    theme = { PhoneOfflineThemeCatalog.defaultConfig },
                    terrainDataVersion = { 0L },
                ),
            )
        }
        val expected =
            defaultPhoneMapCamera.copy(latitude = 47.0, longitude = 8.0, zoom = 13.0, bearingDegrees = 31f)
        composeRule.runOnIdle {
            camera.value = PhoneMapCameraState(expected)
            slots.requested.value = true
            slots.tilt[0] = 72.0
        }
        restoration.emulateSavedInstanceStateRestore()
        composeRule.runOnIdle {
            assertTrue(slots.requested.value)
            assertEquals(expected, slots.preview.value?.camera)
            assertEquals(72.0, requireNotNull(slots.preview.value).tiltDegrees, 0.0)
        }
    }

    @Test
    fun sourceChangesRebuildTheRequestedPreviewWithSavedCenterAndTilt() {
        val preview = mutableStateOf<PhoneWorldWindPreview?>(null)
        val requested = mutableStateOf(false)
        val center = arrayOfNulls<GeoPoint>(1)
        val tilt = doubleArrayOf(55.0)
        val slots = PhoneMapTerrainPanelSlots(preview, requested, center, tilt)
        val recompose = mutableIntStateOf(0)
        val initialCamera = defaultPhoneMapCamera.copy(latitude = 46.0, longitude = 7.0)
        val inputs =
            mutableStateOf(
                PhoneMapTerrainPreviewInputs(
                    source = PhoneMapSource.Online,
                    onlineSource = PhoneOnlineMapSource.OPEN_TOPO,
                    onlineProvider = PhoneMapRendererCatalog.mainOnlineRasterProvider,
                    theme = PhoneOfflineThemeCatalog.defaultConfig,
                    settings = PhoneMapSettings(onlineElevationEnabled = false),
                    terrainDataVersion = 0L,
                    camera = initialCamera,
                ),
            )
        val current =
            PhoneMapTerrainPreviewCurrentValues(
                source = { inputs.value.source },
                settings = { inputs.value.settings },
                theme = { inputs.value.theme },
                terrainDataVersion = { inputs.value.terrainDataVersion },
            )
        composeRule.setContent {
            if (recompose.intValue >= 0) PhoneMapTerrainPreviewEffect(inputs.value, slots, current)
        }
        composeRule.runOnIdle {
            assertNull(preview.value)
            requested.value = true
            recompose.intValue++
        }
        composeRule.runOnIdle {
            // Opening the layer is handled separately; changing only the request is not an effect key.
            assertNull(preview.value)
            inputs.value = inputs.value.copy(settings = inputs.value.settings.copy(onlineElevationEnabled = true))
        }
        composeRule.runOnIdle {
            val online = requireNotNull(preview.value)
            assertEquals(initialCamera, online.camera)
            assertEquals(inputs.value.onlineProvider, online.onlineProvider)
            assertTrue(online.onlineElevationEnabled)
            center[0] = GeoPoint(47.0, 8.0)
            tilt[0] = 72.0
            val latestCamera = initialCamera.copy(latitude = 45.0, longitude = 6.0, zoom = 13.0, bearingDegrees = 31f)
            inputs.value =
                inputs.value.copy(
                    source = PhoneMapSource.Offline(PhoneOfflineMap(File("offline.map"))),
                    terrainDataVersion = 7L,
                    camera = latestCamera,
                )
        }
        composeRule.runOnIdle {
            val offline = requireNotNull(preview.value)
            assertEquals((inputs.value.source as PhoneMapSource.Offline).map, offline.map)
            assertNull(offline.onlineProvider)
            assertEquals(inputs.value.camera.copy(latitude = 47.0, longitude = 8.0), offline.camera)
            assertEquals(72.0, offline.tiltDegrees, 0.0)
            assertEquals(7L, offline.terrainDataVersion)
            requested.value = false
            inputs.value = inputs.value.copy(terrainDataVersion = 8L)
        }
        composeRule.runOnIdle { assertEquals(7L, preview.value?.terrainDataVersion) }
    }
}
