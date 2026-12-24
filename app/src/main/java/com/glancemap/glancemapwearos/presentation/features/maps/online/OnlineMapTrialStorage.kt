package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.util.Log
import com.glancemap.glancemapwearos.BuildConfig
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.mapsforge.map.android.view.MapView
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private const val TAG = "OnlineMapTrial"
private const val STORED_TILE_BYTES = 48L * 1024L * 1024L
private const val LOG_LIMIT_BYTES = 2_000_000L
private const val CONNECT_TIMEOUT_SECONDS = 15L
private const val READ_TIMEOUT_SECONDS = 20L
private const val CALL_TIMEOUT_SECONDS = 45L

/** The tile store and downloader of the Navigate map. Only one may use the folder at a time. */
internal object OnlineMapTrial {
    private var navigateHttp: OnlineTileHttp? = null

    fun createLayerOwner(
        context: Context,
        mapView: MapView,
    ): OnlineMapLayerOwner? {
        if (!BuildConfig.WATCH_ONLINE_MAP_TRIAL) return null
        val appContext = context.applicationContext
        val http =
            navigateHttp ?: run {
                val log = OnlineMapTrialLog(appContext)
                val created = onlineTileHttp(appContext, "online-map-tiles") { log.tile("navigate", null, it) }
                created.also { navigateHttp = it }
            }
        return OnlineMapLayerOwner(mapView, http)
    }
}

internal fun onlineTileHttp(
    context: Context,
    folder: String,
    onLoad: (OnlineTileLoad) -> Unit,
): OnlineTileHttp =
    OnlineTileHttp(
        baseClient =
            OkHttpClient
                .Builder()
                .cache(Cache(File(context.cacheDir, folder), STORED_TILE_BYTES))
                .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build(),
        onLoad = onLoad,
    )

/**
 * Writes measurements to `Android/data/<package>/files/online-map-trial`, where adb can copy them from.
 * Tile numbers are left out, because they would show where the wearer was.
 */
internal class OnlineMapTrialLog(
    private val context: Context,
) {
    private val writer = Executors.newSingleThreadExecutor()

    fun tile(
        source: String,
        network: Network?,
        load: OnlineTileLoad,
    ) = append(
        "tiles.csv",
        listOf(
            LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS),
            source,
            connectionName(context, network),
            load.zoom,
            if (load.fromStorage) "stored" else "network",
            load.firstByteMs,
            load.totalMs,
            load.bytes,
            load.serverCache.orEmpty(),
            load.error?.replace(',', ' ').orEmpty(),
        ).joinToString(","),
    )

    fun result(lines: List<String>) =
        append(
            "results.txt",
            (listOf("${LocalDateTime.now()} ${Build.MODEL} Android ${Build.VERSION.RELEASE}") + lines + "")
                .joinToString("\n"),
        )

    private fun append(
        name: String,
        text: String,
    ) {
        Log.i(TAG, text)
        writer.execute {
            val folder = context.getExternalFilesDir("online-map-trial") ?: return@execute
            val file = File(folder, name)
            try {
                if (file.length() < LOG_LIMIT_BYTES) file.appendText("$text\n")
            } catch (error: IOException) {
                Log.w(TAG, "Could not write $name", error)
            }
        }
    }
}

/** What [network] runs over, or the watch's own choice when it is null. */
internal fun connectionName(
    context: Context,
    network: Network?,
): String {
    val manager = context.getSystemService(ConnectivityManager::class.java)
    val capabilities = manager.getNetworkCapabilities(network ?: manager.activeNetwork) ?: return "none"
    return when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "bluetooth"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
        else -> "other"
    }
}
