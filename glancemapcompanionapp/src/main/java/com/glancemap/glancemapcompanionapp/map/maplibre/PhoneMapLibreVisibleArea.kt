package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapSideInsets
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerAnchor
import org.maplibre.android.maps.MapLibreMap
import java.util.WeakHashMap

// MapLibre maps are only touched on the main thread; weak keys let destroyed maps go.
private val bottomInsets = WeakHashMap<MapLibreMap, Int>()
private val sideInsets = WeakHashMap<MapLibreMap, PhoneMapSideInsets>()
private val markerAnchors = WeakHashMap<MapLibreMap, PhoneMapMarkerAnchor>()

/** Bottom part of this full-height map covered by the docked tool panel (see [PhoneMapVisibleArea]). */
internal var MapLibreMap.phoneMapVisibleBottomInsetPx: Int
    get() = bottomInsets[this] ?: 0
    set(value) {
        bottomInsets[this] = value
    }

/** Side of this window-wide map covered by a half-screen panel (see [PhoneMapVisibleArea]). */
internal var MapLibreMap.phoneMapVisibleSideInsets: PhoneMapSideInsets
    get() = sideInsets[this] ?: PhoneMapSideInsets.NONE
    set(value) {
        sideInsets[this] = value
    }

/** Last marker anchor applied, so the padding can be rebuilt when only the visible area changes. */
internal var MapLibreMap.phoneMapLastMarkerAnchor: PhoneMapMarkerAnchor?
    get() = markerAnchors[this]
    set(value) {
        if (value == null) markerAnchors.remove(this) else markerAnchors[this] = value
    }
