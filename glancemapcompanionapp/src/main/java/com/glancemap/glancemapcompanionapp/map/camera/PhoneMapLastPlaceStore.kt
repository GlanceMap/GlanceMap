package com.glancemap.glancemapcompanionapp.map.camera

import android.content.Context
import androidx.core.content.edit
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot

/** Where the map was when the app was left. It stays on this phone: the app is not part of Android's backup. */
internal class PhoneMapLastPlaceStore(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences("phone_map_last_place", Context.MODE_PRIVATE)

    fun load(): PhoneMapCameraSnapshot? = preferences.getString(KEY, null)?.let(::phoneMapLastPlaceOf)

    fun save(camera: PhoneMapCameraSnapshot) {
        if (phoneMapHasPlace(camera)) preferences.edit { putString(KEY, phoneMapLastPlaceText(camera)) }
    }

    private companion object {
        const val KEY = "camera"
    }
}

internal fun phoneMapLastPlaceText(camera: PhoneMapCameraSnapshot): String =
    listOf(camera.latitude, camera.longitude, camera.zoom, camera.groundResolutionMetersPerPixel ?: "")
        .joinToString(" ")

internal fun phoneMapLastPlaceOf(text: String): PhoneMapCameraSnapshot? {
    val values = text.split(" ")
    return runCatching {
        PhoneMapCameraSnapshot(
            latitude = values[0].toDouble(),
            longitude = values[1].toDouble(),
            zoom = values[2].toDouble(),
            groundResolutionMetersPerPixel = values[3].toDoubleOrNull(),
        )
    }.getOrNull()
}
