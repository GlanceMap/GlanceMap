package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.controls.PHONE_MAP_DEFAULT_ZOOM
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot

internal val defaultPhoneMapCamera =
    PhoneMapCameraSnapshot(latitude = 20.0, longitude = 0.0, zoom = PHONE_MAP_DEFAULT_ZOOM)

internal const val PHONE_MAP_LIBRE_DIAGNOSTICS_TAG = "PhoneMapLibre"
