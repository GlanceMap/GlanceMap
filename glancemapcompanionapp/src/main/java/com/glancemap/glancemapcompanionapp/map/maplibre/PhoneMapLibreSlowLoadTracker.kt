package com.glancemap.glancemapcompanionapp.map.maplibre

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.delay
import org.maplibre.android.maps.MapView
import org.maplibre.android.tile.TileOperation

/**
 * Decides when a MapLibre map is slow enough to say so. A heavy style (Open Waters: Seamap on a Galaxy S8 Active)
 * can keep MapLibre's render thread inside one frame for 10 seconds or more, while the rest of the screen keeps
 * running: without a sign, the map just looks stuck.
 *
 * The map counts as slow once a style has been loading for [SLOW_AFTER_MS] without any tile of the map itself, or
 * once one frame has been drawing for [SLOW_AFTER_MS]. The first tile ends the wait: the map can be read and moved
 * from then on, while the rest, relief and overlays are still coming in. A style load stops counting after
 * [LOAD_GIVE_UP_MS], so a source that never finishes (no network) does not leave the indicator up for good. Every
 * member runs on the UI thread, where MapLibre calls its map view listeners.
 */
internal class PhoneMapLibreSlowLoadTracker {
    private var loadStartedAtMs: Long? = null
    private var frameStartedAtMs: Long? = null

    fun onStyleLoadStarted(nowMs: Long) {
        loadStartedAtMs = nowMs
    }

    fun onMapFullyRendered() {
        loadStartedAtMs = null
    }

    fun onTileReady(sourceId: String) {
        if (APP_SOURCE_PREFIXES.none(sourceId::startsWith)) loadStartedAtMs = null
    }

    fun onLoadFailed() {
        loadStartedAtMs = null
    }

    fun onFrameStarted(nowMs: Long) {
        if (frameStartedAtMs == null) frameStartedAtMs = nowMs
    }

    fun onFrameFinished() {
        frameStartedAtMs = null
    }

    fun isSlow(nowMs: Long): Boolean {
        val loadingMs = loadStartedAtMs?.let { nowMs - it }
        val frameMs = frameStartedAtMs?.let { nowMs - it }
        return (loadingMs != null && loadingMs in SLOW_AFTER_MS until LOAD_GIVE_UP_MS) ||
            (frameMs != null && frameMs >= SLOW_AFTER_MS)
    }

    fun install(
        mapView: MapView,
        nowMs: () -> Long = SystemClock::elapsedRealtime,
    ): () -> Unit {
        val loadStarted = MapView.OnWillStartLoadingMapListener { onStyleLoadStarted(nowMs()) }
        val loadFailed = MapView.OnDidFailLoadingMapListener { onLoadFailed() }
        val mapRendered =
            MapView.OnDidFinishRenderingMapListener { fullyRendered -> if (fullyRendered) onMapFullyRendered() }
        val tileAction =
            MapView.OnTileActionListener { operation, _, _, _, _, _, sourceId ->
                if (operation == TileOperation.EndParse) onTileReady(sourceId)
            }
        val frameStarted = MapView.OnWillStartRenderingFrameListener { onFrameStarted(nowMs()) }
        val frameFinished = MapView.OnDidFinishRenderingFrameListener { _, _, _ -> onFrameFinished() }
        mapView.addOnWillStartLoadingMapListener(loadStarted)
        mapView.addOnDidFailLoadingMapListener(loadFailed)
        mapView.addOnDidFinishRenderingMapListener(mapRendered)
        mapView.addOnTileActionListener(tileAction)
        mapView.addOnWillStartRenderingFrameListener(frameStarted)
        mapView.addOnDidFinishRenderingFrameListener(frameFinished)
        return {
            mapView.removeOnWillStartLoadingMapListener(loadStarted)
            mapView.removeOnDidFailLoadingMapListener(loadFailed)
            mapView.removeOnDidFinishRenderingMapListener(mapRendered)
            mapView.removeOnTileActionListener(tileAction)
            mapView.removeOnWillStartRenderingFrameListener(frameStarted)
            mapView.removeOnDidFinishRenderingFrameListener(frameFinished)
        }
    }

    companion object {
        const val SLOW_AFTER_MS = 2_000L
        const val LOAD_GIVE_UP_MS = 60_000L

        /** Sources the app adds over the map: tracks and POIs, overlays, and relief. */
        private val APP_SOURCE_PREFIXES =
            listOf(
                "companion-",
                "phone-",
                "online-terrain-",
                "online-provider-credits",
                "mbtiles-contours-",
                "mbtiles-local-dem-",
            )
    }
}

/**
 * "Loading map…" just under the centre of the visible map, clear of the map pointer, while [mapView] is slow to
 * draw (see [PhoneMapLibreSlowLoadTracker]).
 */
@Composable
internal fun PhoneMapLibreSlowLoadIndicator(
    mapView: MapView?,
    enabled: Boolean,
) {
    val tracker = remember(mapView) { PhoneMapLibreSlowLoadTracker() }
    var slow by remember(mapView) { mutableStateOf(false) }
    DisposableEffect(mapView, tracker) {
        val removeListeners = mapView?.let { tracker.install(it) }
        onDispose { removeListeners?.invoke() }
    }
    LaunchedEffect(tracker, enabled) {
        if (!enabled) {
            slow = false
            return@LaunchedEffect
        }
        while (true) {
            slow = tracker.isSlow(SystemClock.elapsedRealtime())
            delay(SLOW_LOAD_POLL_MS)
        }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = slow,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.offset(y = BELOW_POINTER_OFFSET),
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                shadowElevation = 3.dp,
                modifier =
                    Modifier
                        .semantics { liveRegion = LiveRegionMode.Polite }
                        .testTag("map-slow-load"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text(
                        text = stringResource(R.string.map_loading_slow),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

private const val SLOW_LOAD_POLL_MS = 250L
private val BELOW_POINTER_OFFSET = 48.dp
