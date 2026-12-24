package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import android.os.SystemClock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.MapPosition
import org.mapsforge.map.android.view.MapView
import java.util.concurrent.CopyOnWriteArrayList

private const val NETWORK_WAIT_MS = 30_000
private const val VIEW_LIMIT_MS = 60_000L
private const val PAUSE_BETWEEN_VIEWS_MS = 1_500L
private const val POLL_MS = 50L
private const val BATTERY_READING_MS = 1_000L
private val WORLD_VIEW = TrialView(0.0, 0.0, 0)

internal enum class TrialConnection(
    val label: String,
    val transport: Int,
) {
    BLUETOOTH("Bluetooth (phone)", NetworkCapabilities.TRANSPORT_BLUETOOTH),
    WIFI("Wi-Fi", NetworkCapabilities.TRANSPORT_WIFI),
    MOBILE("Watch mobile data", NetworkCapabilities.TRANSPORT_CELLULAR),
}

/** Moves [mapView] through a fixed script and measures how the online map keeps up. Call on the main thread. */
internal class OnlineMapTrialRun(
    private val context: Context,
    private val mapView: MapView,
    private val onProgress: (String) -> Unit,
) {
    private val log = OnlineMapTrialLog(context.applicationContext)
    private val tiles = CopyOnWriteArrayList<OnlineTileLoad>()
    private var network: Network? = null
    private val http =
        onlineTileHttp(context.applicationContext, "online-map-trial-tiles") { load ->
            tiles += load
            log.tile("test", network, load)
        }
    private val owner = OnlineMapLayerOwner(mapView, http)

    suspend fun loadingTest(connection: TrialConnection): List<String> =
        withConnection(connection) {
            startFresh()
            val views = timeViews(connection.label)
            val downloads = tiles.toList()
            // The same views from storage show how much of the time is the watch's own work.
            http.storedTilesOnly = true
            restartLayer()
            loadingReport(connection.label, views, timeViews("Stored tiles"), downloads)
        }

    private suspend fun timeViews(title: String): List<ViewLoad> =
        LOADING_TEST_VIEWS.mapIndexed { index, view ->
            onProgress("$title\nview ${index + 1} of ${LOADING_TEST_VIEWS.size}")
            timeView(view).also { delay(PAUSE_BETWEEN_VIEWS_MS) }
        }

    suspend fun batteryTest(connection: TrialConnection): List<String> {
        val battery = context.getSystemService(BatteryManager::class.java)
        if (battery.isCharging) return listOf("Take the watch off its charger first.")
        var online: BatteryPhase? = null
        val failure =
            withConnection(connection) {
                startFresh()
                online = walk("${connection.label}\ndownloading", battery)
                emptyList()
            }
        return online?.let { compareWithStoredTiles(connection, it, battery) } ?: failure
    }

    /** The same path again from the watch's own storage, with the connection given back. */
    private suspend fun compareWithStoredTiles(
        connection: TrialConnection,
        online: BatteryPhase,
        battery: BatteryManager,
    ): List<String> {
        val downloaded = tiles.toList()
        http.storedTilesOnly = true
        restartLayer()
        val stored = walk("Stored tiles", battery)
        return batteryReport(connection.label, online, stored, downloaded).also(log::result)
    }

    fun close() {
        owner.show(false)
        http.close()
    }

    private suspend fun startFresh() {
        withContext(Dispatchers.IO) { http.clearStoredTiles() }
        tiles.clear()
        restartLayer()
    }

    private suspend fun restartLayer() {
        while (mapView.width == 0) delay(POLL_MS)
        owner.show(false)
        // Otherwise the new layer starts with the tiles of the previous test's last view.
        mapView.moveTo(WORLD_VIEW)
        owner.show(true)
    }

    private suspend fun timeView(view: TrialView): ViewLoad {
        val startedMs = SystemClock.elapsedRealtime()
        mapView.moveTo(view)
        var firstTileMs: Long? = null
        val completeMs =
            withTimeoutOrNull(VIEW_LIMIT_MS) {
                var (ready, needed) = owner.readyTiles()
                while (needed == 0 || ready < needed) {
                    if (firstTileMs == null && ready > 0) firstTileMs = SystemClock.elapsedRealtime() - startedMs
                    delay(POLL_MS)
                    owner.readyTiles().let { (nowReady, nowNeeded) ->
                        ready = nowReady
                        needed = nowNeeded
                    }
                }
                SystemClock.elapsedRealtime() - startedMs
            }
        return ViewLoad(firstTileMs ?: completeMs, completeMs)
    }

    private suspend fun walk(
        title: String,
        battery: BatteryManager,
    ): BatteryPhase =
        coroutineScope {
            val readings = mutableListOf(battery.reading())
            val reader =
                launch {
                    while (isActive) {
                        delay(BATTERY_READING_MS)
                        readings += battery.reading()
                    }
                }
            val incomplete =
                BATTERY_TEST_PATH.withIndex().count { (step, view) ->
                    onProgress("$title\n${(BATTERY_TEST_STEPS - step) * BATTERY_TEST_STEP_MS / 1000 / 60 + 1} min left")
                    mapView.moveTo(view)
                    delay(BATTERY_TEST_STEP_MS)
                    owner.readyTiles().let { (ready, needed) -> ready < needed }
                }
            reader.cancel()
            readings += battery.reading()
            BatteryPhase(readings.toList(), incomplete)
        }

    private suspend fun withConnection(
        connection: TrialConnection,
        test: suspend () -> List<String>,
    ): List<String> {
        onProgress("${connection.label}\nconnecting")
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val found = CompletableDeferred<Network?>()
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    found.complete(network)
                }

                override fun onUnavailable() {
                    found.complete(null)
                }
            }
        val request =
            NetworkRequest
                .Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addTransportType(connection.transport)
                .build()
        manager.requestNetwork(request, callback, NETWORK_WAIT_MS)
        try {
            network = found.await() ?: return listOf("${connection.label}: no connection found")
            http.useNetwork(network)
            return test().also { if (it.isNotEmpty()) log.result(it) }
        } finally {
            network = null
            http.useNetwork(null)
            manager.unregisterNetworkCallback(callback)
        }
    }
}

private fun MapView.moveTo(view: TrialView) {
    val position = MapPosition(LatLong(view.latitude, view.longitude), view.zoom.toByte())
    model.mapViewPosition.setMapPosition(position, false)
    layerManager.redrawLayers()
}

private fun BatteryManager.reading(): BatteryReading =
    BatteryReading(
        atMs = SystemClock.elapsedRealtime(),
        currentUa = getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW).takeIf { it != Int.MIN_VALUE },
        chargeUah = getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER).takeIf { it != Int.MIN_VALUE },
    )
