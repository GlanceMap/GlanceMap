package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.location.toAndroidLocationMetadata

internal fun PhoneMapLocation.toAndroidLocation(): android.location.Location =
    android.location.Location("phone-map").apply {
        latitude = this@toAndroidLocation.latitude
        longitude = this@toAndroidLocation.longitude
        val metadata = this@toAndroidLocation.toAndroidLocationMetadata()
        metadata.accuracyMeters?.let(::setAccuracy)
        metadata.altitudeMeters?.let(::setAltitude)
        metadata.elapsedRealtimeNanos?.let { elapsedRealtimeNanos = it }
    }
