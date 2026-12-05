package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.opaqueDiagnosticId
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class PhoneMapDiagnosticSourcesTest {
    @Test
    fun missingPreferredOfflineMapTakesPrecedenceOverProviderFallback() {
        val result = phoneMapDiagnosticSources(inputs().copy(missingStartupOfflineMap = true))

        assertEquals("offline-preferred", result.requestedBase)
        assertEquals("fallback-provider", result.effectiveBase)
        assertEquals("preferred_offline_map_missing", result.baseFallback)
    }

    @Test
    fun unavailableOnlineProvidersAreReportedForEachMap() {
        val result =
            phoneMapDiagnosticSources(
                inputs().copy(comparison = PhoneMapComparisonLayer.Online(PhoneOnlineMapSource.OPEN_STREET_MAP)),
            )

        assertEquals("open_topo_map", result.requestedBase)
        assertEquals("provider_unavailable", result.baseFallback)
        assertEquals("none", result.effectiveComparison)
        assertEquals("provider_unavailable", result.comparisonFallback)
    }

    @Test
    fun offlineMapsAreNotReportedMissingUntilDiscoveryFinishes() {
        val map = PhoneOfflineMap(File("fixture.map"), "fixture")
        val result =
            phoneMapDiagnosticSources(
                inputs().copy(
                    baseMap = map,
                    comparison = PhoneMapComparisonLayer.Offline(map),
                    offlineMaps = PhoneMapDiagnosticOfflineMaps(loaded = false, maps = emptyList()),
                ),
            )

        assertEquals(map.opaqueDiagnosticId(), result.effectiveBase)
        assertEquals(map.opaqueDiagnosticId(), result.effectiveComparison)
        assertNull(result.baseFallback)
        assertNull(result.comparisonFallback)
    }

    @Test
    fun missingOfflineMapsAreReportedAfterDiscovery() {
        val map = PhoneOfflineMap(File("fixture.map"), "fixture")
        val result =
            phoneMapDiagnosticSources(
                inputs().copy(
                    baseMap = map,
                    comparison = PhoneMapComparisonLayer.Offline(map),
                    offlineMaps = PhoneMapDiagnosticOfflineMaps(loaded = true, maps = emptyList()),
                ),
            )

        assertEquals("none", result.effectiveBase)
        assertEquals("none", result.effectiveComparison)
        assertEquals("offline_source_unavailable", result.baseFallback)
        assertEquals("offline_source_unavailable", result.comparisonFallback)
    }

    private fun inputs() =
        PhoneMapDiagnosticSourceInputs(
            baseMap = null,
            missingStartupOfflineMap = false,
            preferredOnlineSource = PhoneOnlineMapSource.OPEN_TOPO,
            activeBaseProviderId = "fallback-provider",
            comparison = null,
            activeComparisonProviderId = null,
            offlineMaps = PhoneMapDiagnosticOfflineMaps(loaded = true, maps = emptyList()),
        )
}
