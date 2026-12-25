package com.glancemap.glancemapwearos.presentation.features.maps.online

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapwearos.core.maps.isOnlineMapSelection
import com.glancemap.glancemapwearos.presentation.features.maps.terrain3d.WatchWorldWindRuntime
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.merge
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.map.android.view.MapView
import org.mapsforge.map.model.common.Observer

/** Half the side of the area around the centre that the 3D view shows sharply, about 11 km. */
private const val TERRAIN_3D_VIEW_DEGREES = 0.1
private const val FAILED_VISIBLE_MS = 6_000L
private const val VIEW_CHECK_PAUSE_MS = 250L
private val NOTE_BOTTOM = 72.dp

/** False while the elevation that the 3D view needs to start is on its way. */
@Composable
internal fun isElevationReady(elevation: OnlineElevation?): Boolean {
    val ready = elevation?.centerReady?.collectAsState() ?: return true
    return ready.value
}

/** Tells [elevation] what the map shows, flat or in 3D, and says on the map when elevation is on its way. */
@Composable
internal fun OnlineElevationEffect(
    elevation: OnlineElevation?,
    shownMap: String?,
    mapView: MapView,
    terrainRuntime: WatchWorldWindRuntime?,
) {
    if (elevation == null || !isOnlineMapSelection(shownMap)) return
    LaunchedEffect(elevation, mapView, terrainRuntime) {
        merge(mapView.centerChanges(), snapshotFlow { terrainRuntime?.session?.center }.filterNotNull())
            .conflate()
            .collect {
                val center3d = terrainRuntime?.session?.takeIf { it.view != null && !it.failed }?.center
                val center = center3d ?: mapView.model.mapViewPosition.center
                elevation.onViewChanged(if (center3d != null) center.surroundings() else mapView.boundingBox, center)
                delay(VIEW_CHECK_PAUSE_MS)
            }
    }
    val status by elevation.status.collectAsState()
    var failureVisible by remember { mutableStateOf(false) }
    LaunchedEffect(status) {
        failureVisible = status == OnlineElevationStatus.Failed
        delay(FAILED_VISIBLE_MS)
        failureVisible = false
    }
    val current = status
    when {
        current is OnlineElevationStatus.Loading ->
            OnlineMapNote("Elevation ${current.percent}%\n© Mapterhorn", NOTE_BOTTOM)
        failureVisible -> OnlineMapNote("Elevation not loaded", NOTE_BOTTOM)
    }
}

private fun MapView.centerChanges(): Flow<LatLong> =
    callbackFlow {
        val position = model.mapViewPosition
        val observer = Observer { trySend(position.center) }
        position.addObserver(observer)
        trySend(position.center)
        awaitClose { position.removeObserver(observer) }
    }

private fun LatLong.surroundings(): BoundingBox =
    BoundingBox(
        (latitude - TERRAIN_3D_VIEW_DEGREES).coerceAtLeast(-90.0),
        (longitude - TERRAIN_3D_VIEW_DEGREES).coerceAtLeast(-180.0),
        (latitude + TERRAIN_3D_VIEW_DEGREES).coerceAtMost(90.0),
        (longitude + TERRAIN_3D_VIEW_DEGREES).coerceAtMost(180.0),
    )
