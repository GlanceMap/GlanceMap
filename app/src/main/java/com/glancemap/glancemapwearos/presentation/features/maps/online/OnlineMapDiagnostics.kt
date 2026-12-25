package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import com.glancemap.glancemapwearos.BuildConfig
import com.glancemap.glancemapwearos.core.maps.OnlineMap
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import java.io.File
import java.io.IOException

/** One tile request. [error] is null when the tile arrived. Holds no tile numbers: they show where the wearer is. */
internal data class OnlineTileLoad(
    val host: String,
    val zoom: Int,
    val fromStorage: Boolean,
    val firstByteMs: Long,
    val totalMs: Long,
    val bytes: Int,
    val error: String?,
)

internal fun OnlineTileLoad.telemetryLine(connection: String): String =
    "event=tile host=$host zoom=$zoom connection=$connection source=${if (fromStorage) "stored" else "network"} " +
        "firstByteMs=$firstByteMs totalMs=$totalMs bytes=$bytes error=${error ?: "none"}"

/** Adds online map loading to a full diagnostics capture (Settings, Debugging). Costs nothing without one. */
internal object OnlineMapDiagnostics {
    private const val TAG = "OnlineMap"

    fun tile(
        context: Context,
        load: OnlineTileLoad,
    ) = DebugTelemetry.log(TAG) { load.telemetryLine(connectionName(context)) }

    fun mapShown(map: OnlineMap?) = DebugTelemetry.log(TAG) { "event=map_shown map=${map?.id ?: "none"}" }

    fun viewReady(
        map: OnlineMap,
        zoom: Byte,
        tiles: Int,
        waitedMs: Long,
    ) = DebugTelemetry.log(TAG) { "event=view_ready map=${map.id} zoom=$zoom tiles=$tiles waitedMs=$waitedMs" }

    /**
     * The phone app cannot receive files from the trial app, which has another application id. This copy is in the
     * folder that adb may read. Returns false when nothing was copied.
     */
    fun copyExportForComputer(
        context: Context,
        export: File,
    ): Boolean {
        val folder = if (BuildConfig.WATCH_ONLINE_MAP_TRIAL) context.getExternalFilesDir("diagnostics") else null
        return try {
            folder != null && export.copyTo(File(folder, export.name), overwrite = true).exists()
        } catch (error: IOException) {
            Log.w(TAG, "Could not copy the diagnostics file", error)
            false
        }
    }

    private fun connectionName(context: Context): String {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return "none"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "wifi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_BLUETOOTH) -> "bluetooth"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "mobile"
            else -> "other"
        }
    }
}

/** Measures how long a view stays incomplete, from the first missing tile until every tile can be drawn. */
internal class OnlineViewTimer(
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
) {
    private var incompleteSinceMs: Long? = null

    /** The wait in milliseconds when this view has just become complete, otherwise null. */
    fun update(missingTiles: Int): Long? {
        val since = incompleteSinceMs
        if (missingTiles > 0) {
            if (since == null) incompleteSinceMs = nowMs()
            return null
        }
        incompleteSinceMs = null
        return since?.let { nowMs() - it }
    }
}
