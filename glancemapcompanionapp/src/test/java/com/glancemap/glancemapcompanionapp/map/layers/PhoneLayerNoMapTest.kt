package com.glancemap.glancemapcompanionapp.map.layers

import com.glancemap.glancemapcompanionapp.map.comparison.swapComparison
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsLayerState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonState
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** No map is a base-only choice: offered for A, never for B, and choosing it turns Compare off. */
class PhoneLayerNoMapTest {
    private val alps = PhoneOfflineMap(File("/maps/alps.map"), contentRevision = "r")
    private val topo = PhoneOnlineMapSource.OPEN_TOPO
    private val comparisons =
        listOf(PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.CYCLOSM), PhoneMapComparisonLayer.Offline(alps))

    @Test
    fun onlyTheBasePickerOffersNoMap() {
        assertTrue(layerPickerOffersNoMap(LayerMapRole.BASE))
        assertFalse(layerPickerOffersNoMap(LayerMapRole.COMPARISON))
    }

    @Test
    fun noMapIsNeverAComparisonLayerOrARecentMap() {
        assertNull(PhoneMapSource.NoMap.asComparisonLayer(topo))

        val state = layerState(PhoneMapSource.NoMap)
        assertNull(layerSelected(state, LayerMapRole.BASE))
        // With no pinned base, the map used before No map stays first in the quick-switch row.
        val quick =
            phoneLayerQuickMaps(
                recentMapKeys = listOf(PhoneMapComparisonLayer.Offline(alps).recentMapKey()),
                offlineMaps = listOf(alps),
                onlineSources = listOf(topo),
                limit = 4,
                pinnedFirst = layerSelected(state, LayerMapRole.BASE),
            )
        assertEquals(listOf(PhoneMapComparisonLayer.Offline(alps), PhoneMapComparisonLayer.Online(topo)), quick)
    }

    @Test
    fun choosingNoMapTurnsCompareOffForEveryComparisonLayer() {
        comparisons.forEach { layer ->
            val comparing = PhoneMapUiState(source = PhoneMapSource.Offline(alps)).selectComparisonLayer(layer)
            assertTrue(comparing.comparison.isAvailableFor(comparing.source, listOf(alps)))

            val noMap = comparing.changeBaseSource(PhoneMapSource.NoMap).clearUnavailableComparison(listOf(alps))

            assertEquals(PhoneMapSource.NoMap, noMap.source)
            assertNull(noMap.comparison.layer)
        }
    }

    @Test
    fun noMapWithoutAComparisonKeepsItsStateAndHasNothingToSwap() {
        val noMap = PhoneMapUiState(source = PhoneMapSource.NoMap)

        assertTrue(PhoneMapComparisonState().isAvailableFor(PhoneMapSource.NoMap, listOf(alps)))
        assertSame(noMap, noMap.clearUnavailableComparison(listOf(alps)))
        assertSame(noMap, noMap.swapComparison(topo))
    }

    private fun layerState(base: PhoneMapSource) =
        MapToolsLayerState(
            base = base,
            baseOnlineSource = topo,
            offlineMaps = listOf(alps),
            onlineSources = listOf(topo),
            comparison = PhoneMapComparisonState(),
            hasElevationData = true,
            mapSettings = PhoneMapSettings(),
        )
}
