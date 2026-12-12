package com.glancemap.glancemapcompanionapp.map

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineThemeConfig
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneMapLayerPanelActionsTest {
    @Test
    fun baseSelectionThemeSwapAndTransparencyUseTheExistingActions() =
        runBlocking {
            val fixture = Fixture()
            val actions = fixture.actions(this)
            val offline = PhoneOfflineMap(File("base.map"))
            actions.selectBase(PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.CYCLOSM))
            actions.selectBase(PhoneMapComparisonLayer.Offline(offline))
            val theme = PhoneOfflineThemeConfig("theme", "style")
            actions.changeComparisonTheme(theme)
            actions.requestSwap()
            actions.setTransparency(25f)

            assertEquals(listOf("online:CYCLOSM", "offline:base.map", "theme:theme"), fixture.events)
            assertEquals(theme, fixture.theme.value)
            assertTrue(fixture.ui.value.comparison.swapRequested)
            assertEquals(25f, fixture.ui.value.comparison.transparencyPercent, 0f)
        }

    @Test
    fun newerSelectionRejectsAnOlderOfflineValidationAndKeepsThemeSaveOrder() =
        runBlocking {
            val fixture = Fixture()
            val validation = CompletableDeferred<PhoneOfflineMapError?>()
            fixture.validate = { validation.await() }
            val actions = fixture.actions(this)
            val map = PhoneOfflineMap(File("upper.map"))
            val offline = PhoneMapComparisonLayer.Offline(map)
            val online = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.CYCLOSM)

            actions.selectComparison(offline)
            assertEquals(listOf("theme:initial"), fixture.events)
            yield()
            actions.selectComparison(online)
            validation.complete(PhoneOfflineMapError.INVALID)
            yield()

            assertEquals(online, fixture.ui.value.comparison.layer)
            assertNull(fixture.error)
            assertFalse(fixture.ui.value.comparison.swapRequested)
            assertEquals(listOf("theme:initial"), fixture.events)
        }

    private class Fixture {
        val ui = mutableStateOf(PhoneMapUiState())
        val theme = mutableStateOf(PhoneOfflineThemeConfig("initial", "style"))
        val events = mutableListOf<String>()
        var error: PhoneOfflineMapError? = null
        var validate: suspend (PhoneOfflineMap) -> PhoneOfflineMapError? = { null }

        fun actions(scope: kotlinx.coroutines.CoroutineScope) =
            PhoneMapLayerPanelActions(
                scope = scope,
                dependencies =
                    PhoneMapLayerPanelDependencies(
                        ui = ui,
                        comparisonTheme = theme,
                        saveComparisonTheme = {
                            events += "theme:${it.themeId}"
                            it
                        },
                        validateOffline = { validate(it) },
                        currentOfflineMaps = { emptyList() },
                        onValidationError = { error = it },
                        selectOnline = { events += "online:$it" },
                        selectOffline = { events += "offline:${it.displayName}" },
                    ),
            )
    }
}
