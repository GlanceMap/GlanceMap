package com.glancemap.glancemapcompanionapp.map.conditions

import com.glancemap.glancemapcompanionapp.map.layers.TyrolQuietZoneTiles
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneOnlineMapRequestTiming
import okhttp3.OkHttpClient

/**
 * Downloads the live overlays' tiles where MapLibre does not draw the map. Like MapLibre's client it leaves the
 * European radar to [OperaRadarTiles] and Tyrol's quiet zones to [TyrolQuietZoneTiles], so both share the parts
 * already in memory.
 */
internal val phoneConditionsHttp: OkHttpClient by lazy {
    OkHttpClient
        .Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
            chain.proceed(request.header("User-Agent", "GlanceMapCompanion/1").build())
        }.addInterceptor(OperaRadarTiles)
        .addInterceptor(TyrolQuietZoneTiles)
        .addInterceptor(PhoneOnlineMapRequestTiming)
        .build()
}
