package com.glancemap.glancemapcompanionapp.map.comparison

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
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
import org.junit.Test
import java.io.File

class PhoneMapComparisonSwapTest {
    @Test
    fun swapsOnlineLayerWithoutOfflineValidation() =
        runBlocking {
            val base = PhoneOfflineMap(File("base.map"))
            val upper = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.CYCLOSM)
            var state =
                PhoneMapUiState(source = PhoneMapSource.Offline(base)).selectComparisonLayer(upper).let {
                    it.copy(comparison = it.comparison.copy(swapRequested = true))
                }
            val theme = PhoneOfflineThemeConfig("theme", "style")
            val events = mutableListOf<String>()
            val actions =
                PhoneMapComparisonSwapActions(
                    currentState = { state },
                    setState = { state = it },
                    validateOffline = {
                        events += "validate"
                        null
                    },
                    onValidationError = { events += "error" },
                    currentBaseTheme = { theme },
                    currentComparisonTheme = { theme },
                    currentOnlineSource = { PhoneOnlineMapSource.OPEN_STREET_MAP },
                    selectOnline = { events += "online:$it" },
                    selectOffline = { events += "offline" },
                    changeBaseTheme = { events += "base" },
                    saveComparisonTheme = { events += "comparison" },
                )
            requestPhoneMapComparisonSwap(this, actions)
            yield()
            assertEquals(PhoneMapSource.Online, state.source)
            assertEquals(PhoneMapComparisonLayer.Offline(base), state.comparison.layer)
            assertEquals(listOf("online:${PhoneOnlineMapSource.CYCLOSM}", "base", "comparison"), events)
        }

    @Test
    fun swapsLayersAndThemesAfterSuccessfulValidation() =
        runBlocking {
            val map = PhoneOfflineMap(File("upper.map"))
            val upper = PhoneMapComparisonLayer.Offline(map)
            var state =
                PhoneMapUiState().selectComparisonLayer(upper).let {
                    it.copy(comparison = it.comparison.copy(swapRequested = true))
                }
            val baseTheme = PhoneOfflineThemeConfig("base", "base-style")
            val upperTheme = PhoneOfflineThemeConfig("upper", "upper-style")
            val events = mutableListOf<String>()
            val actions =
                PhoneMapComparisonSwapActions(
                    currentState = { state },
                    setState = { state = it },
                    validateOffline = {
                        events += "validate"
                        null
                    },
                    onValidationError = { events += "error" },
                    currentBaseTheme = { baseTheme },
                    currentComparisonTheme = { upperTheme },
                    currentOnlineSource = { PhoneOnlineMapSource.CYCLOSM },
                    selectOnline = { events += "online" },
                    selectOffline = { events += "offline" },
                    changeBaseTheme = { events += "base:${it.themeId}" },
                    saveComparisonTheme = { events += "comparison:${it.themeId}" },
                )
            requestPhoneMapComparisonSwap(this, actions)
            assertFalse(state.comparison.swapRequested)
            yield()
            assertEquals(PhoneMapSource.Offline(map), state.source)
            assertEquals(PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.CYCLOSM), state.comparison.layer)
            assertEquals(listOf("validate", "offline", "base:upper", "comparison:base"), events)
        }

    @Test
    fun outdatedOrInvalidValidationNeverSwapsOrChangesThemes() =
        runBlocking {
            val map = PhoneOfflineMap(File("upper.map"))
            val upper = PhoneMapComparisonLayer.Offline(map)
            var state =
                PhoneMapUiState().selectComparisonLayer(upper).let {
                    it.copy(comparison = it.comparison.copy(swapRequested = true))
                }
            var validation = CompletableDeferred<PhoneOfflineMapError?>()
            val events = mutableListOf<String>()
            val theme = PhoneOfflineThemeConfig("theme", "style")
            val actions =
                PhoneMapComparisonSwapActions(
                    currentState = { state },
                    setState = { state = it },
                    validateOffline = { validation.await() },
                    onValidationError = { events += "error:$it" },
                    currentBaseTheme = { theme },
                    currentComparisonTheme = { theme },
                    currentOnlineSource = { PhoneOnlineMapSource.OPEN_STREET_MAP },
                    selectOnline = { events += "online" },
                    selectOffline = { events += "offline" },
                    changeBaseTheme = { events += "base" },
                    saveComparisonTheme = { events += "comparison" },
                )
            requestPhoneMapComparisonSwap(this, actions)
            yield()
            state = state.selectComparisonLayer(PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.CYCLOSM))
            validation.complete(PhoneOfflineMapError.INVALID)
            yield()
            assertEquals(emptyList<String>(), events)

            state =
                state.selectComparisonLayer(upper).let {
                    it.copy(comparison = it.comparison.copy(swapRequested = true))
                }
            validation = CompletableDeferred()
            requestPhoneMapComparisonSwap(this, actions)
            yield()
            validation.complete(PhoneOfflineMapError.INVALID)
            yield()
            assertEquals(listOf("error:${PhoneOfflineMapError.INVALID}"), events)
            assertEquals(PhoneMapSource.Online, state.source)
            assertEquals(upper, state.comparison.layer)
        }
}
