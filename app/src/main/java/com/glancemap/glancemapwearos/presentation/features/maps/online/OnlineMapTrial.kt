package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.content.Context
import com.glancemap.glancemapwearos.BuildConfig
import okhttp3.Cache
import okhttp3.OkHttpClient
import org.mapsforge.map.android.view.MapView
import java.io.File
import java.util.concurrent.TimeUnit

private const val STORED_TILE_BYTES = 48L * 1024L * 1024L
private const val CONNECT_TIMEOUT_SECONDS = 15L
private const val READ_TIMEOUT_SECONDS = 20L
private const val CALL_TIMEOUT_SECONDS = 45L

/** The one tile store and downloader, shared by the flat map and the 3D view. */
internal object OnlineMapTrial {
    private var sharedHttp: OnlineTileHttp? = null

    fun createLayerOwner(
        context: Context,
        mapView: MapView,
    ): OnlineMapLayerOwner? {
        if (!BuildConfig.WATCH_ONLINE_MAP_TRIAL) return null
        return OnlineMapLayerOwner(mapView, http(context))
    }

    @Synchronized
    fun http(context: Context): OnlineTileHttp {
        val http = sharedHttp ?: createHttp(context.applicationContext)
        sharedHttp = http
        return http
    }

    private fun createHttp(context: Context): OnlineTileHttp =
        OnlineTileHttp(
            onLoad = { OnlineMapDiagnostics.tile(context, it) },
            client =
                OkHttpClient
                    .Builder()
                    .cache(Cache(File(context.cacheDir, "online-map-tiles"), STORED_TILE_BYTES))
                    .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .callTimeout(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                    .build(),
        )
}
