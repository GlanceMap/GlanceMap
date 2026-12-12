package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.runtime.mutableStateOf
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PhoneMapOfflineRendererErrorsTest {
    @Test
    fun baseErrorSwitchesSourceBeforePublishingTheError() {
        val f = Fixture()
        f.actions.onBaseError(PhoneOfflineMapError.INVALID)
        assertEquals(listOf(null), f.errorsDuringSwitch)
        assertEquals(PhoneOfflineMapError.INVALID, f.error.value)
    }

    @Test
    fun comparisonErrorsIgnoreOlderSelectionsAndClearOnlyTheCurrentLayer() {
        val f = Fixture()
        val first = f.ui.value.selectComparisonLayer(f.layer)
        f.ui.value = first
        val actions = f.actionsFor(first.comparison.selectionGeneration)
        val newer = first.selectComparisonLayer(PhoneMapComparisonLayer.Offline(PhoneOfflineMap(File("other.map"))))
        f.ui.value = newer
        actions.onComparisonError(PhoneOfflineMapError.INVALID)
        assertEquals(newer, f.ui.value)
        assertNull(f.error.value)
        val reselected = newer.selectComparisonLayer(f.layer)
        f.ui.value = reselected
        actions.onComparisonError(PhoneOfflineMapError.INVALID)
        assertEquals(reselected, f.ui.value)
        assertNull(f.error.value)
        f.ui.value = first
        actions.onComparisonError(PhoneOfflineMapError.INVALID)
        assertNull(f.ui.value.comparison.layer)
        assertEquals(PhoneOfflineMapError.INVALID, f.error.value)
    }

    @Test
    fun unavailableFollowDetachesAndSetsTheExistingMessage() {
        val f = Fixture()
        val current = f.ui.value
        val expected = current.copy(mapMode = current.mapMode.detachFromLocation())
        f.actions.onFollowUnavailable()
        assertEquals(expected, f.ui.value)
        assertEquals(R.string.map_location_outside_offline_map, f.locationMessage.value)
    }

    private class Fixture {
        val ui = mutableStateOf(PhoneMapUiState())
        val error = mutableStateOf<PhoneOfflineMapError?>(null)
        val locationMessage = mutableStateOf<Int?>(null)
        val layer = PhoneMapComparisonLayer.Offline(PhoneOfflineMap(File("base.map")))
        val errorsDuringSwitch = mutableListOf<PhoneOfflineMapError?>()
        val actions = actionsFor(0L)

        fun actionsFor(generation: Long) =
            PhoneMapOfflineRendererErrors(
                ui = ui,
                error = error,
                locationMessage = locationMessage,
                comparison = layer,
                comparisonSelectionGeneration = generation,
                switchToOnline = { errorsDuringSwitch.add(error.value) },
            )
    }
}
