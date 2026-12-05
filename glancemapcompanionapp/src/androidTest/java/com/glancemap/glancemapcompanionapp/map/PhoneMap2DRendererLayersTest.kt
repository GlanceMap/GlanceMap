package com.glancemap.glancemapcompanionapp.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneMap2DRendererLayers
import com.glancemap.glancemapcompanionapp.map.render.PhoneMap2DRendererSlots
import com.glancemap.glancemapcompanionapp.map.render.PhoneMap2DRendererState
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PhoneMap2DRendererLayersTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun onlineBaseDrawsBeforeOfflineComparison() {
        val events = mutableListOf<String>()
        val map = PhoneOfflineMap(File("comparison.map"))
        compose.setContent {
            PhoneMap2DRendererLayers(
                state =
                    PhoneMap2DRendererState(
                        PhoneMapSource.Online,
                        false,
                        null,
                        PhoneMapComparisonLayer.Offline(map),
                    ),
                slots = slots(events),
            )
        }
        compose.runOnIdle { assertEquals(listOf("online-base", "offline-comparison"), events) }
    }

    @Test
    fun offlineBaseDrawsBeforeOnlineComparisonAndMarksItsOwnership() {
        val events = mutableListOf<String>()
        val base = PhoneOfflineMap(File("base.map"))
        val comparison = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP)
        compose.setContent {
            PhoneMap2DRendererLayers(
                state = PhoneMap2DRendererState(PhoneMapSource.Offline(base), false, comparison, null),
                slots = slots(events),
            )
        }
        compose.runOnIdle { assertEquals(listOf("offline-base", "online-comparison-offline-base"), events) }
    }

    @Test
    fun hiddenMapsDisposeBothRenderersAndDoNotCreateOthers() {
        val events = mutableListOf<String>()
        var hidden by mutableStateOf(false)
        val comparison = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP)
        compose.setContent {
            PhoneMap2DRendererLayers(
                state = PhoneMap2DRendererState(PhoneMapSource.Online, hidden, comparison, null),
                slots = slots(events),
            )
        }
        compose.runOnIdle {
            assertEquals(listOf("online-base", "online-comparison-online-base"), events)
            events.clear()
            hidden = true
        }
        compose.runOnIdle {
            assertEquals(setOf("dispose-online-base", "dispose-online-comparison-online-base"), events.toSet())
        }
    }

    @Composable
    private fun slots(events: MutableList<String>) =
        PhoneMap2DRendererSlots(
            onlineBase = { record("online-base", events) },
            offlineBase = { record("offline-base", events) },
            onlineComparison = { _, onlineBase ->
                record(if (onlineBase) "online-comparison-online-base" else "online-comparison-offline-base", events)
            },
            offlineComparison = { record("offline-comparison", events) },
        )

    @Composable
    private fun record(
        name: String,
        events: MutableList<String>,
    ) {
        DisposableEffect(Unit) {
            events += name
            onDispose { events += "dispose-$name" }
        }
    }
}
