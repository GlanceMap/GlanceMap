package com.glancemap.glancemapcompanionapp.map.maplibre

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.glancemap.glancemapcompanionapp.map.conditions.OperaRadarTiles
import com.glancemap.glancemapcompanionapp.map.conditions.SnowCoverTiles
import com.glancemap.glancemapcompanionapp.map.layers.TyrolQuietZoneTiles
import com.google.android.gms.location.LocationServices
import okhttp3.OkHttpClient
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

internal fun ensureMapLibreConfigured(context: Context) {
    if (MapLibreConfiguration.initialized) return
    synchronized(MapLibreConfiguration) {
        if (MapLibreConfiguration.initialized) return
        MapLibre.getInstance(context.applicationContext)
        // Tile URLs can contain provider credentials. Keep MapLibre's request diagnostics off
        // centrally; disabling only failure URL printing still leaks URLs on cancellation.
        HttpRequestUtil.setLogEnabled(false)
        HttpRequestUtil.setPrintRequestUrlOnFailure(false)
        val packageName = context.packageName
        HttpRequestUtil.setOkHttpClient(
            OkHttpClient
                .Builder()
                .addInterceptor { chain ->
                    chain.proceed(
                        chain
                            .request()
                            .newBuilder()
                            .header(
                                "User-Agent",
                                "GlanceMapCompanion/1 ($packageName)",
                            ).build(),
                    )
                }.addInterceptor(PhoneOnlineSlopeTiles)
                .addInterceptor(OperaRadarTiles)
                .addInterceptor(TyrolQuietZoneTiles)
                // After the slope tiles, whose elevation requests then get the same fallback.
                .addInterceptor(PhoneMapterhornFallbackTiles)
                .addInterceptor(PhoneSeamapIconSheets)
                .addInterceptor(PhoneOnlineMapRequestTiming)
                // After the timing, which then counts a snow tile once and not its many downloads.
                .addInterceptor(SnowCoverTiles)
                .build(),
        )
        MapLibreConfiguration.initialized = true
    }
}

private object MapLibreConfiguration {
    var initialized: Boolean = false
}

@SuppressLint("MissingPermission")
internal fun requestLastKnownLocation(
    context: Context,
    onLocation: (Location) -> Unit,
) {
    val hasPermission =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    if (!hasPermission) return
    LocationServices
        .getFusedLocationProviderClient(context)
        .lastLocation
        .addOnSuccessListener { location ->
            if (location != null) {
                onLocation(location)
            }
        }
}
