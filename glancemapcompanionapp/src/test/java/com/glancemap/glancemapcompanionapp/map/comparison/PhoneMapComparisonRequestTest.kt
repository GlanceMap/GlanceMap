package com.glancemap.glancemapcompanionapp.map.comparison

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PhoneMapComparisonRequestTest {
    @Test
    fun currentOfflineValidationSelectsValidMapAndReportsFailureWithoutReplacingIt() =
        runBlocking {
            val valid = PhoneOfflineMap(File("valid.map"), "valid")
            val invalid = PhoneOfflineMap(File("invalid.map"), "invalid")
            var state = PhoneMapUiState()
            var reportedError: PhoneOfflineMapError? = null
            val actions =
                PhoneMapComparisonRequestActions(
                    currentState = { state },
                    setState = { state = it },
                    persistOfflineTheme = {},
                    validateOffline = { if (it == invalid) PhoneOfflineMapError.INVALID else null },
                    currentOfflineMaps = { listOf(valid, invalid) },
                    onValidationError = { reportedError = it },
                )

            requestPhoneMapComparisonSelection(this, PhoneMapComparisonLayer.Offline(valid), actions)
            yield()
            assertEquals(PhoneMapComparisonLayer.Offline(valid), state.comparison.layer)
            assertNull(reportedError)

            requestPhoneMapComparisonSelection(this, PhoneMapComparisonLayer.Offline(invalid), actions)
            yield()
            assertEquals(PhoneMapComparisonLayer.Offline(valid), state.comparison.layer)
            assertEquals(PhoneOfflineMapError.INVALID, reportedError)
        }

    @Test
    fun outdatedOfflineValidationCannotReplaceANewerOnlineSelection() =
        runBlocking {
            val map = PhoneOfflineMap(File("fixture.map"), "fixture")
            val offline = PhoneMapComparisonLayer.Offline(map)
            val online = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP)
            val validation = CompletableDeferred<PhoneOfflineMapError?>()
            var state = PhoneMapUiState()
            var reportedError: PhoneOfflineMapError? = null
            var themeSaves = 0
            val actions =
                PhoneMapComparisonRequestActions(
                    currentState = { state },
                    setState = { state = it },
                    persistOfflineTheme = { themeSaves++ },
                    validateOffline = { validation.await() },
                    currentOfflineMaps = { listOf(map) },
                    onValidationError = { reportedError = it },
                )

            requestPhoneMapComparisonSelection(this, offline, actions)
            yield()
            requestPhoneMapComparisonSelection(this, online, actions)
            validation.complete(PhoneOfflineMapError.INVALID)
            yield()

            assertEquals(online, state.comparison.layer)
            assertNull(reportedError)
            assertEquals(1, themeSaves)
        }
}
