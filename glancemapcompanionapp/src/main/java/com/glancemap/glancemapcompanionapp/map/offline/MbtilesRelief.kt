package com.glancemap.glancemapcompanionapp.map.offline

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapSurfaceState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineDemSource
import com.glancemap.glancemapcompanionapp.map.terrain.ContourTileCache
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationRepository
import com.glancemap.glancemapcompanionapp.map.terrain.PhoneElevationStore
import com.glancemap.glancemapcompanionapp.map.terrain.ReliefArea
import com.glancemap.glancemapcompanionapp.map.terrain.containsPhoneDemFile
import com.glancemap.glancemapcompanionapp.map.terrain.isPhoneDemFileName
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import java.io.File
import java.security.MessageDigest

/** Everything drawn from one set of DEM files; a new set (download, delete, other source) makes a new one. */
internal class MbtilesReliefSources(
    context: Context,
    dataKey: String,
    demSource: PhoneOfflineDemSource,
) {
    val counters = MbtilesReliefCounters()
    private val repository = PhoneElevationRepository(context)
    val contours = MbtilesContourProvider(repository, dataKey, ContourTileCache(), counters)
    val hillshade =
        MbtilesHillshadeTiles(
            directory = File(File(context.cacheDir, MBTILES_HILLSHADE_CACHE_DIRECTORY), dataKey),
            repository = repository,
            // About one DEM tile pixel per DEM sample: 3" data at zoom 11, 1" data at zoom 12; enlarged beyond.
            maxZoom = if (demSource == PhoneOfflineDemSource.DETAILED) 12 else 11,
        )
    val hillshadeLayers = MbtilesHillshadeLayers()
}

/**
 * Contour lines and hill shading over a vector MBTiles map, made on the phone from its `.hgt` files. They follow
 * the Contours setting, need elevation data and draw nothing without it; the A/B blend fades them with the map.
 */
@Composable
internal fun MbtilesRelief(
    runtime: MapRuntime,
    prepared: PreparedMbtiles,
    identity: String,
    state: PhoneOfflineMapSurfaceState,
) {
    val context = LocalContext.current.applicationContext
    val demSource = state.mapSettings.demSource
    val wanted = prepared.drawsRelief && state.mapSettings.contoursEnabled && state.hasTerrainData
    val dataKey by produceState<String?>(null, state.terrainDataVersion, demSource, wanted) {
        value = if (wanted) withContext(Dispatchers.IO) { mbtilesDemFingerprint(context) } else null
    }
    val relief = dataKey?.let { key -> remember(key, demSource) { MbtilesReliefSources(context, key, demSource) } }
    val enabled = wanted && relief != null
    val opacity = state.baseLayerOpacity
    val currentRuntime by rememberUpdatedState(runtime)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, enabled, relief, opacity) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, _, style ->
            style.setMbtilesContours(dataKey.orEmpty(), relief?.contours?.takeIf { enabled }, opacity)
            if (enabled && relief != null) {
                relief.hillshadeLayers.apply(style, relief.hillshade, opacity)
            } else {
                style.removeMbtilesHillshade()
            }
        }
    }
    if (enabled && relief != null) MbtilesReliefRefresh(runtime, relief, opacity)
    MbtilesReliefCredit(context, identity, prepared.credit, enabled)
}

/**
 * Each time the camera settles, writes the hillshade tiles of the visible area off the main thread. A new
 * settle cancels the work of the previous one, so panning never waits for tiles that left the screen.
 */
@Composable
private fun MbtilesReliefRefresh(
    runtime: MapRuntime,
    relief: MbtilesReliefSources,
    opacity: Float,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOpacity by rememberUpdatedState(opacity)
    LaunchedEffect(runtime.map, runtime.generation.renderer, relief) {
        val activeMap = runtime.map ?: return@LaunchedEffect
        cameraIdles(activeMap).collectLatest {
            if (!runtime.isRendererCurrentIn(currentRuntime)) return@collectLatest
            val area = activeMap.projection.visibleRegion.latLngBounds
            val visible = ReliefArea(area.latitudeSouth, area.longitudeWest, area.latitudeNorth, area.longitudeEast)
            val zoom = activeMap.cameraPosition.zoom
            val started = SystemClock.elapsedRealtime()
            val pass = withContext(Dispatchers.IO) { relief.hillshade.prepare(visible, zoom) }
            val millis = SystemClock.elapsedRealtime() - started
            if (pass.needsRefresh) {
                currentRuntime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, mapView, style ->
                    relief.hillshadeLayers.beginRefresh(style, relief.hillshade)
                    relief.hillshade.markSourceRefreshed()
                    mapView.finishHillshadeWhenIdle(relief) { currentRuntime to currentOpacity }
                }
            }
            relief.counters.log(pass, millis, refreshed = pass.needsRefresh)
        }
    }
}

private fun cameraIdles(map: MapLibreMap) =
    callbackFlow {
        val listener = MapLibreMap.OnCameraIdleListener { trySend(Unit) }
        map.addOnCameraIdleListener(listener)
        trySend(Unit)
        awaitClose { map.removeOnCameraIdleListener(listener) }
    }.conflate()

/** Swaps the new hillshade in once MapLibre has loaded and drawn its tiles. */
private fun MapView.finishHillshadeWhenIdle(
    relief: MbtilesReliefSources,
    latest: () -> Pair<MapRuntime, Float>,
) {
    addOnDidBecomeIdleListener(
        object : MapView.OnDidBecomeIdleListener {
            override fun onDidBecomeIdle() {
                removeOnDidBecomeIdleListener(this)
                val (runtime, opacity) = latest()
                runtime.withCurrentLoadedStyle(latestRuntime = { latest().first }) { _, _, style ->
                    relief.hillshadeLayers.finish(style, opacity)
                }
            }
        },
    )
}

/** Adds the elevation credit to the map's credit line while contours or hill shading are drawn. */
@Composable
private fun MbtilesReliefCredit(
    context: Context,
    identity: String,
    baseCredit: String,
    enabled: Boolean,
) {
    LaunchedEffect(identity, baseCredit, enabled) {
        val demCredit = if (enabled) withContext(Dispatchers.IO) { mbtilesDemCredit(context) } else null
        MbtilesCredits.record(identity, listOfNotNull(baseCredit.ifBlank { null }, demCredit).joinToString(" | "))
    }
}

/** The credit of each bundle DEM source with files on the phone; files imported by hand have no known source. */
private fun mbtilesDemCredit(context: Context): String? {
    val store = PhoneElevationStore(context)
    return PhoneOfflineDemSource.entries
        .filter { source -> store.directory(source).containsPhoneDemFile() }
        .joinToString(", ") { source ->
            when (source) {
                PhoneOfflineDemSource.STANDARD -> STANDARD_DEM_CREDIT
                PhoneOfflineDemSource.DETAILED -> DETAILED_DEM_CREDIT
            }
        }.ifBlank { null }
}

/**
 * Names the DEM files the relief is drawn from by path, size and date, so tiles kept on disk from other files
 * are never reused. The session's data version alone would not do: it starts again at every launch.
 */
private fun mbtilesDemFingerprint(context: Context): String {
    val files =
        PhoneElevationStore(context)
            .readDirectories()
            .distinct()
            .filter(File::isDirectory)
            .flatMap { root -> root.walkTopDown().maxDepth(DEM_SCAN_DEPTH).filter(File::isFile).toList() }
            .filter { it.name.isPhoneDemFileName() }
            .map { "${it.absolutePath}:${it.length()}:${it.lastModified()}" }
            .sorted()
    val digest = MessageDigest.getInstance("SHA-256").digest(files.joinToString("\n").toByteArray())
    return digest.take(FINGERPRINT_BYTES).joinToString("") { it.toUByte().toString(16).padStart(2, '0') }
}

private const val DEM_SCAN_DEPTH = 6
private const val FINGERPRINT_BYTES = 8
private const val STANDARD_DEM_CREDIT =
    "Elevation <a href=\"https://viewfinderpanoramas.org/dem3.html\">© Viewfinder Panoramas</a>"
private const val DETAILED_DEM_CREDIT =
    "Elevation <a href=\"https://github.com/tilezen/joerd/blob/master/docs/attribution.md\">Mapzen terrain tiles</a>"
