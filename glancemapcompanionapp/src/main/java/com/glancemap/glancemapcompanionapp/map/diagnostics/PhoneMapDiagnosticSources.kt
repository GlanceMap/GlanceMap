package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.opaqueDiagnosticId
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

internal data class PhoneMapDiagnosticOfflineMaps(
    val loaded: Boolean,
    val maps: List<PhoneOfflineMap>,
)

internal data class PhoneMapDiagnosticSourceInputs(
    val baseMap: PhoneOfflineMap?,
    val missingStartupOfflineMap: Boolean,
    val preferredOnlineSource: PhoneOnlineMapSource,
    val activeBaseProviderId: String,
    val comparison: PhoneMapComparisonLayer?,
    val activeComparisonProviderId: String?,
    val offlineMaps: PhoneMapDiagnosticOfflineMaps,
)

internal data class PhoneMapDiagnosticSources(
    val requestedBase: String,
    val effectiveBase: String,
    val baseFallback: String?,
    val requestedComparison: String,
    val effectiveComparison: String,
    val comparisonFallback: String?,
)

private data class PhoneMapDiagnosticSource(
    val requested: String,
    val effective: String,
    val fallback: String?,
)

internal fun phoneMapDiagnosticSources(inputs: PhoneMapDiagnosticSourceInputs): PhoneMapDiagnosticSources {
    val base = phoneMapDiagnosticBaseSource(inputs)
    val comparison = phoneMapDiagnosticComparisonSource(inputs)
    return PhoneMapDiagnosticSources(
        requestedBase = base.requested,
        effectiveBase = base.effective,
        baseFallback = base.fallback,
        requestedComparison = comparison.requested,
        effectiveComparison = comparison.effective,
        comparisonFallback = comparison.fallback,
    )
}

private fun phoneMapDiagnosticBaseSource(inputs: PhoneMapDiagnosticSourceInputs): PhoneMapDiagnosticSource {
    val baseMap = inputs.baseMap
    val offlineMaps = inputs.offlineMaps
    val requested =
        if (inputs.missingStartupOfflineMap) {
            "offline-preferred"
        } else {
            baseMap?.opaqueDiagnosticId() ?: inputs.preferredOnlineSource.diagnosticProviderId()
        }
    val effective =
        when {
            baseMap == null -> inputs.activeBaseProviderId
            !offlineMaps.loaded || baseMap in offlineMaps.maps -> baseMap.opaqueDiagnosticId()
            else -> "none"
        }
    val fallback =
        when {
            inputs.missingStartupOfflineMap -> "preferred_offline_map_missing"
            baseMap == null && requested != effective -> "provider_unavailable"
            baseMap != null && offlineMaps.loaded && baseMap !in offlineMaps.maps -> "offline_source_unavailable"
            else -> null
        }
    return PhoneMapDiagnosticSource(requested, effective, fallback)
}

private fun phoneMapDiagnosticComparisonSource(inputs: PhoneMapDiagnosticSourceInputs): PhoneMapDiagnosticSource {
    val comparison = inputs.comparison
    val offlineMaps = inputs.offlineMaps
    val requested =
        when (comparison) {
            null -> "none"
            is PhoneMapComparisonLayer.Online -> comparison.source.diagnosticProviderId()
            is PhoneMapComparisonLayer.Offline -> comparison.map.opaqueDiagnosticId()
        }
    val effective =
        when (comparison) {
            null -> "none"
            is PhoneMapComparisonLayer.Online -> inputs.activeComparisonProviderId ?: "none"
            is PhoneMapComparisonLayer.Offline ->
                comparison.map.opaqueDiagnosticId().takeIf {
                    !offlineMaps.loaded || comparison.map in offlineMaps.maps
                } ?: "none"
        }
    val fallback =
        when (comparison) {
            null -> null
            is PhoneMapComparisonLayer.Online ->
                "provider_unavailable".takeIf { inputs.activeComparisonProviderId == null }
            is PhoneMapComparisonLayer.Offline ->
                "offline_source_unavailable".takeIf { offlineMaps.loaded && comparison.map !in offlineMaps.maps }
        }
    return PhoneMapDiagnosticSource(requested, effective, fallback)
}
