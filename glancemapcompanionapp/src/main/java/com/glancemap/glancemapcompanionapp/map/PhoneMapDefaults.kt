package com.glancemap.glancemapcompanionapp.map

import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot

/** Where a map without any place starts: a zoomed-out world view. */
internal val defaultPhoneMapCamera =
    PhoneMapCameraSnapshot(latitude = 20.0, longitude = 0.0, zoom = 1.0)

internal const val PHONE_MAP_LIBRE_DIAGNOSTICS_TAG = "PhoneMapLibre"
