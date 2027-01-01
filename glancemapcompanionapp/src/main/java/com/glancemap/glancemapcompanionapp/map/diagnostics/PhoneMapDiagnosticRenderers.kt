package com.glancemap.glancemapcompanionapp.map.diagnostics

import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMap
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRef
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererRole
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapRendererStatus
import com.glancemap.glancemapcompanionapp.map.offline.opaqueDiagnosticId
import org.maplibre.android.maps.MapView

internal fun offlineMapDiagnosticRenderer(
    map: PhoneOfflineMap,
    role: PhoneOfflineMapRendererRole,
    rendererRefs: Map<PhoneOfflineMapRendererRole, PhoneOfflineMapRendererRef>,
): PhoneMapDiagnosticRenderer {
    val offlineMapId = map.opaqueDiagnosticId()
    val renderer = rendererRefs[role]?.takeIf { ref -> ref.identity.offlineMapId == offlineMapId }
    return if (renderer == null) {
        PhoneMapDiagnosticRenderer("mapsforge-$offlineMapId", 0L, PhoneMapDiagnosticRendererStatus.PENDING)
    } else {
        PhoneMapDiagnosticRenderer(
            identity = "mapsforge-${renderer.identity.rendererId}",
            generation = renderer.identity.generation,
            status =
                when (renderer.status) {
                    PhoneOfflineMapRendererStatus.ACTIVE -> PhoneMapDiagnosticRendererStatus.ACTIVE
                    PhoneOfflineMapRendererStatus.DISPOSED -> PhoneMapDiagnosticRendererStatus.DISPOSED
                },
        )
    }
}

internal fun mapLibreDiagnosticRenderer(
    identity: String,
    generation: Long,
    mapView: MapView?,
): PhoneMapDiagnosticRenderer =
    PhoneMapDiagnosticRenderer(
        identity = identity,
        generation = generation,
        status =
            when {
                mapView == null -> PhoneMapDiagnosticRendererStatus.PENDING
                mapView.isDestroyed -> PhoneMapDiagnosticRendererStatus.DISPOSED
                else -> PhoneMapDiagnosticRendererStatus.ACTIVE
            },
    )
