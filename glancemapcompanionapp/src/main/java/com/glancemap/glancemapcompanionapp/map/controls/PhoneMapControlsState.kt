package com.glancemap.glancemapcompanionapp.map.controls

import com.glancemap.glancemapcompanionapp.map.compass.normalizePhoneHeadingDegrees
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.search.isValidSearchPoint
import com.glancemap.glancemapcompanionapp.map.settings.PHONE_MAP_DEFAULT_SCALE_METERS

/** Orientation and location follow remain independent map-control state. */
internal enum class PhoneMapOrientation {
    NORTH_UP,
    HEADING_UP,
}

internal enum class PhoneMapFollowMode {
    FREE,
    FOLLOW_LOCATION,
}

internal const val PHONE_MAP_DEFAULT_ZOOM = 14.0

/** Each SDK resolves search targets to the configured scale using its own tile units. */
internal fun PhoneMapCameraCommand.requestedZoom(
    currentZoom: Double,
    viewportWidthPx: Double,
    tileSizePx: Double,
): Double =
    restoredZoom ?: target?.takeUnless { keepZoom }?.let {
        phoneMapZoomForScale(it.latitude, PHONE_MAP_DEFAULT_SCALE_METERS, viewportWidthPx, tileSizePx) ?: currentZoom
    } ?: (currentZoom + zoomDelta)

internal data class PhoneMapMode(
    val orientation: PhoneMapOrientation = PhoneMapOrientation.NORTH_UP,
    val follow: PhoneMapFollowMode = PhoneMapFollowMode.FOLLOW_LOCATION,
    val manualBearingDegrees: Float? = null,
    val isOffline: Boolean = false,
    /** The user's north lock while it is in effect: nothing turns the map away from north. */
    val northLocked: Boolean = false,
) {
    val isDetachedFromLocation: Boolean
        get() = isOffline || follow == PhoneMapFollowMode.FREE

    val canAutoRecenter: Boolean
        get() = isDetachedFromLocation && !isOffline

    val allowsManualRotation: Boolean
        get() =
            !northLocked &&
                (isOffline || follow == PhoneMapFollowMode.FREE || orientation != PhoneMapOrientation.HEADING_UP)

    /** The map keeps the mode's bearing even while free, whatever turned the renderer's camera. */
    val holdsBearing: Boolean
        get() = isOffline || northLocked

    fun toggleOfflineMode(): PhoneMapMode =
        if (isOffline) {
            PhoneMapMode(northLocked = northLocked)
        } else {
            PhoneMapMode(follow = PhoneMapFollowMode.FREE, isOffline = true, northLocked = northLocked)
        }

    fun toggleOrientation(): PhoneMapMode =
        if (northLocked) {
            this
        } else if (isOffline) {
            copy(orientation = PhoneMapOrientation.NORTH_UP, manualBearingDegrees = null)
        } else {
            copy(
                orientation =
                    when (orientation) {
                        PhoneMapOrientation.NORTH_UP -> PhoneMapOrientation.HEADING_UP
                        PhoneMapOrientation.HEADING_UP -> PhoneMapOrientation.NORTH_UP
                    },
                manualBearingDegrees = null,
            )
        }

    /** North-up, without a hand-turned bearing; follow and offline modes stay as they are. */
    fun faceNorth(): PhoneMapMode = copy(orientation = PhoneMapOrientation.NORTH_UP, manualBearingDegrees = null)

    /** Locking turns the map north-up; unlocking leaves it there, free to turn again. */
    fun withNorthLock(locked: Boolean): PhoneMapMode = (if (locked) faceNorth() else this).copy(northLocked = locked)

    fun detachFromLocation(currentBearingDegrees: Float? = null): PhoneMapMode =
        if (isOffline) {
            this
        } else {
            copy(
                follow = PhoneMapFollowMode.FREE,
                manualBearingDegrees =
                    (currentBearingDegrees?.let(::normalizePhoneHeadingDegrees) ?: manualBearingDegrees)
                        .takeUnless { northLocked },
            )
        }

    fun withManualBearing(bearingDegrees: Float): PhoneMapMode =
        if (allowsManualRotation) {
            copy(
                follow = if (isOffline) follow else PhoneMapFollowMode.FREE,
                manualBearingDegrees = normalizePhoneHeadingDegrees(bearingDegrees),
            )
        } else {
            this
        }

    fun detachAfterManualRotation(bearingDegrees: Float): PhoneMapMode =
        if (isOffline) {
            withManualBearing(bearingDegrees)
        } else {
            copy(
                follow = PhoneMapFollowMode.FREE,
                manualBearingDegrees = normalizePhoneHeadingDegrees(bearingDegrees).takeUnless { northLocked },
            )
        }

    fun recenterOnLocation(): PhoneMapMode =
        if (isOffline) {
            this
        } else {
            copy(
                follow = PhoneMapFollowMode.FOLLOW_LOCATION,
                manualBearingDegrees = null,
            )
        }
}

/** One renderer-neutral request from the map controls; the active renderer consumes it once. */
internal data class PhoneMapCameraCommand(
    val id: Long,
    val zoomDelta: Int = 0,
    val target: PhoneMapCoordinate? = null,
    /** Startup centering moves only the camera target, like the watch `MapView.setCenter`. */
    val keepZoom: Boolean = false,
    /** Canonical MapLibre zoom saved with an offline viewport. */
    val restoredZoom: Double? = null,
    /** Applied without animation, so a panel resize never shows the map sliding. */
    val instant: Boolean = false,
    /**
     * When set, the target lands in the middle of the visible map with this many more pixels covered at its
     * bottom (the tool bar), instead of at the location-marker anchor the renderer keeps its camera centre on.
     */
    val visibleCenterBottomInsetPx: Int? = null,
    /** Turns the map to bearing 0, keeping the centre, zoom and tilt; a free camera has no other way back north. */
    val northUp: Boolean = false,
) {
    init {
        require(id > 0L)
        require(visibleCenterBottomInsetPx == null || (target != null && visibleCenterBottomInsetPx >= 0))
        require(
            when {
                target != null -> zoomDelta == 0 && target.isValidSearchPoint()
                northUp -> zoomDelta in setOf(-1, 0, 1)
                else -> zoomDelta in setOf(-1, 1)
            },
        )
    }

    /** Without a place of its own, such as a zoom button's command, it keeps the centre of the map. */
    val keepsCentre: Boolean get() = target == null
}
