package com.glancemap.glancemapcompanionapp.map.maplibre

import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapSideInsets
import com.glancemap.glancemapcompanionapp.map.camera.PhoneMapVisibleArea
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerAnchor
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.maps.MapLibreMap
import java.util.WeakHashMap

// MapLibre maps are only touched on the main thread; weak keys let destroyed maps go.
private val bottomInsets = WeakHashMap<MapLibreMap, Int>()
private val sideInsets = WeakHashMap<MapLibreMap, PhoneMapSideInsets>()
private val markerAnchors = WeakHashMap<MapLibreMap, PhoneMapMarkerAnchor>()
private val followingMaps = WeakHashMap<MapLibreMap, Boolean>()
private val waitingPaddings = WeakHashMap<MapLibreMap, Boolean>()
private val animatedCommands = WeakHashMap<MapLibreMap, Long>()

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

/** Whether this map follows the location, so a new padding must re-centre it at once. */
internal var MapLibreMap.phoneMapFollowsLocation: Boolean
    get() = followingMaps[this] == true
    set(value) {
        followingMaps[this] = value
    }

/** A padding was set that no camera move of ours has shown yet. */
internal var MapLibreMap.phoneMapPaddingWaits: Boolean
    get() = waitingPaddings[this] == true
    set(value) {
        waitingPaddings[this] = value
    }

/** Id of the camera command whose animation is running on this map, or null. */
internal var MapLibreMap.phoneMapAnimatedCommandId: Long?
    get() = animatedCommands[this]
    set(value) {
        if (value == null) animatedCommands.remove(this) else animatedCommands[this] = value
    }

/**
 * Keeps a browsed map where it is on screen while a panel under it is resized. A followed location is centred again
 * instead, and a running camera command keeps its animation: [animatePhoneMapCommand] settles the padding after it.
 */
internal fun MapLibreMap.keepBrowsedMapInPlace() {
    if (!phoneMapFollowsLocation && phoneMapAnimatedCommandId == null) settleWaitingPadding()
}

/** Animates to camera command [id], then takes a panel size that changed while the map was moving. */
internal fun MapLibreMap.animatePhoneMapCommand(
    id: Long,
    update: CameraUpdate,
) {
    phoneMapAnimatedCommandId = id
    animateCamera(
        update,
        object : MapLibreMap.CancelableCallback {
            // A later command cancels this one after it has put its own id here.
            override fun onCancel() {
                if (phoneMapAnimatedCommandId == id) phoneMapAnimatedCommandId = null
            }

            override fun onFinish() {
                onCancel()
                keepBrowsedMapInPlace()
            }
        },
    )
}
