package com.glancemap.glancemapcompanionapp.map.gestures

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapIdleTap
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureKind
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureQuery
import com.glancemap.glancemapcompanionapp.map.mapsforge.identifyPhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapSource
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.glancemapcompanionapp.map.tools.MapTool
import com.glancemap.glancemapcompanionapp.map.tools.MapToolPanelMode
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Picking a checkpoint with a map tap. On the offline map a tap on a named point the map draws (a summit,
 * saddle, hut, viewpoint, spring…) takes that point's place and name, and may be off the route like a POI.
 * Mapsforge confirms its single tap after the touch that reports the plain tap, so the plain tap waits for that
 * lookup and falls back to the tapped spot when nothing named is there or no lookup comes.
 */
@Stable
internal class PhoneMapCheckpointPick(
    private val scope: CoroutineScope,
    private val identify: suspend (PhoneOfflineMapFeatureQuery) -> PhoneOfflineMapFeature? = ::identifyOnIo,
    private val nowMillis: () -> Long = SystemClock::uptimeMillis,
) {
    /** Whether a checkpoint is being picked; a pick that settles after picking ended is dropped. */
    var picking: () -> Boolean = { false }

    /** Whether offline map features answer taps here; otherwise a tap picks its spot at once. */
    var featuresTappable: () -> Boolean = { false }
    var selectPoint: (GeoPoint) -> Unit = {}
    var selectNamed: (point: GeoPoint, name: String, placeId: String) -> Unit = { _, _, _ -> }
    private var pending: PhoneMapIdleTap? = null
    private var job: Job? = null

    fun tap(point: PhoneMapCoordinate) {
        job?.cancel()
        val spot = GeoPoint(point.latitude, point.longitude)
        if (!featuresTappable()) {
            pending = null
            selectPoint(spot)
        } else {
            val tap = PhoneMapIdleTap(point, nowMillis())
            pending = tap
            job =
                scope.launch {
                    delay(FEATURE_LOOKUP_WAIT_MS)
                    if (pending === tap) settle { selectPoint(spot) }
                }
        }
    }

    /** A POI marker took the tap: it wins over the plain tap under it. */
    fun pickPoi(
        point: GeoPoint,
        name: String,
        placeId: String,
    ) {
        job?.cancel()
        settle { selectNamed(point, name, placeId) }
    }

    /** The offline map's lookup for a tap; only one answering a pending checkpoint tap is used here. */
    fun featureTap(query: PhoneOfflineMapFeatureQuery) {
        val tap = pending?.takeIf { it.matches(query, nowMillis()) } ?: return
        job?.cancel()
        job =
            scope.launch {
                val feature = identify(query)?.takeIf { it.kind == PhoneOfflineMapFeatureKind.POINT }
                settle {
                    if (feature == null) {
                        selectPoint(GeoPoint(tap.point.latitude, tap.point.longitude))
                    } else {
                        selectNamed(feature.location, feature.name, phoneMapFeaturePlaceId(feature.location))
                    }
                }
            }
    }

    private fun settle(select: () -> Unit) {
        pending = null
        if (picking()) select()
    }
}

/** A map point's stable id, so picking the same summit twice is recognised as the same place. */
internal fun phoneMapFeaturePlaceId(location: GeoPoint): String {
    val format = "map/%.6f,%.6f"
    return String.format(Locale.ROOT, format, location.latitude, location.longitude)
}

/** Wires checkpoint picking to the Activity and the current map. */
@Composable
internal fun rememberCheckpointPick(
    controller: PhoneHikeViewModel?,
    hike: PhoneHikeUiState,
    source: PhoneMapSource,
    settings: PhoneMapSettings,
): PhoneMapCheckpointPick {
    val scope = rememberCoroutineScope()
    val pick = remember(scope) { PhoneMapCheckpointPick(scope) }
    val featuresTappable = source is PhoneMapSource.Offline && settings.offlineFeatureTapEnabled
    SideEffect {
        pick.picking = { hike.pickingCheckpoint }
        pick.featuresTappable = { featuresTappable }
        pick.selectPoint = { controller?.checkpointAt(it) }
        pick.selectNamed = { point, name, id -> controller?.checkpointAt(point, name, id, requireOnRoute = false) }
    }
    return pick
}

/** A pick needs the map beside the Hike panel: a full panel shrinks, and closing the panel ends the pick. */
@Composable
internal fun PhoneMapCheckpointPanelEffect(
    controller: PhoneHikeViewModel?,
    picking: Boolean,
    ui: MutableState<PhoneMapUiState>,
) {
    val panel = ui.value.toolPanel
    LaunchedEffect(picking, panel) {
        if (picking) {
            if (panel.activeTool != MapTool.HIKE || panel.mode == MapToolPanelMode.CLOSED) {
                controller?.cancelCheckpoint()
            } else if (panel.mode == MapToolPanelMode.EXPANDED) {
                ui.value = ui.value.copy(toolPanel = panel.collapse())
            }
        }
    }
}

private suspend fun identifyOnIo(query: PhoneOfflineMapFeatureQuery): PhoneOfflineMapFeature? =
    withContext(Dispatchers.IO) {
        runCatching { identifyPhoneOfflineMapFeature(query) }.getOrNull()
    }

/** Mapsforge confirms a single tap after the double-tap timeout (300 ms); a little more covers a slow frame. */
private const val FEATURE_LOOKUP_WAIT_MS = 600L
