package com.glancemap.glancemapwearos.presentation.features.navigate

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.mapsforge.core.model.LatLong
import kotlin.math.cos
import kotlin.math.sqrt

/**
 * Keeps the last accepted GPS position across process death and force stop, only so that a cold start can
 * place the map camera there while the first fix is pending (GitHub issue #128).
 *
 * The saved position is never a location fix: it must not become the marker, `lastKnownLocation`, a
 * retained anchor, a live-distance origin, guidance input or a recorded point.
 */
internal class StartupSavedCenterStore(
    private val prefs: SharedPreferences,
) {
    private var lastSaved: LatLong? = null
    private var lastSavedLoaded = false

    /** True once this process has placed the startup camera on the saved position. */
    var startupCameraSeeded by mutableStateOf(false)
        private set

    fun onAcceptedFix(latLong: LatLong) {
        if (!latLong.isValidSavedCenter()) return
        val previous = savedCenter()
        if (!shouldPersistStartupCenter(previous, latLong)) return
        lastSaved = latLong
        prefs
            .edit()
            .putLong(KEY_LATITUDE_BITS, latLong.latitude.toRawBits())
            .putLong(KEY_LONGITUDE_BITS, latLong.longitude.toRawBits())
            .apply()
    }

    /** The saved position to seed the camera with, or null once seeded or when nothing valid is saved. */
    fun startupCameraSeedOrNull(): LatLong? = if (startupCameraSeeded) null else savedCenter()

    fun markStartupCameraSeeded() {
        startupCameraSeeded = true
    }

    private fun savedCenter(): LatLong? {
        if (!lastSavedLoaded) {
            lastSavedLoaded = true
            lastSaved =
                if (prefs.contains(KEY_LATITUDE_BITS) && prefs.contains(KEY_LONGITUDE_BITS)) {
                    decodeSavedCenter(
                        latitudeBits = prefs.getLong(KEY_LATITUDE_BITS, 0L),
                        longitudeBits = prefs.getLong(KEY_LONGITUDE_BITS, 0L),
                    )
                } else {
                    null
                }
        }
        return lastSaved
    }

    companion object {
        private const val PREFS_NAME = "navigate_startup_center"
        private const val KEY_LATITUDE_BITS = "latitude_bits"
        private const val KEY_LONGITUDE_BITS = "longitude_bits"

        @Volatile
        private var instance: StartupSavedCenterStore? = null

        fun getInstance(context: Context): StartupSavedCenterStore =
            instance ?: synchronized(this) {
                instance ?: StartupSavedCenterStore(
                    context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
                ).also { instance = it }
            }
    }
}

/** Movement below this is not worth a disk write: the saved position only places the startup camera. */
internal const val STARTUP_CENTER_MIN_SAVE_DISTANCE_M = 25.0

internal fun shouldPersistStartupCenter(
    previous: LatLong?,
    next: LatLong,
): Boolean =
    next.isValidSavedCenter() &&
        (previous == null || approximateDistanceMeters(previous, next) >= STARTUP_CENTER_MIN_SAVE_DISTANCE_M)

internal fun decodeSavedCenter(
    latitudeBits: Long,
    longitudeBits: Long,
): LatLong? {
    val latitude = Double.fromBits(latitudeBits)
    val longitude = Double.fromBits(longitudeBits)
    if (!isValidCoordinate(latitude, longitude)) return null
    return LatLong(latitude, longitude)
}

private fun LatLong.isValidSavedCenter(): Boolean = isValidCoordinate(latitude, longitude)

private fun isValidCoordinate(
    latitude: Double,
    longitude: Double,
): Boolean =
    latitude.isFinite() &&
        longitude.isFinite() &&
        latitude in -90.0..90.0 &&
        longitude in -180.0..180.0 &&
        !(latitude == 0.0 && longitude == 0.0)

/** Equirectangular approximation: accurate enough to throttle writes, and free of Android framework calls. */
private fun approximateDistanceMeters(
    a: LatLong,
    b: LatLong,
): Double {
    val meanLatRad = Math.toRadians((a.latitude + b.latitude) * 0.5)
    val dx = Math.toRadians(b.longitude - a.longitude) * cos(meanLatRad)
    val dy = Math.toRadians(b.latitude - a.latitude)
    return EARTH_RADIUS_M * sqrt(dx * dx + dy * dy)
}

private const val EARTH_RADIUS_M = 6_371_000.0
