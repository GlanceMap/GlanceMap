package com.glancemap.glancemapcompanionapp.map.maplibre

import android.graphics.PointF
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapCenterShowingTargetAt
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapVisibleCenterYPx
import com.glancemap.glancemapcompanionapp.map.camera.phoneMapVisibleHeightPx
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapMarkerAnchor
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow

/**
 * Camera target for [command]: [target] itself, or for a visible-centre command the target that puts it mid-way
 * up the visible map, above the command's bar inset, while the marker-anchor padding keeps the camera centre lower.
 */
internal fun MapLibreMap.commandTarget(
    command: PhoneMapCameraCommand,
    target: LatLng,
    zoom: Double,
    mapView: MapView?,
): LatLng {
    val extraBottomInsetPx = command.visibleCenterBottomInsetPx ?: return target
    return visibleCenterTarget(target, zoom, extraBottomInsetPx, mapView)
}

/** The camera target that shows [target] mid-way up the visible map, above [extraBottomInsetPx] more pixels. */
@Suppress("DEPRECATION") // Reads the same immediate padding applyPhoneMapMarkerAnchor sets.
internal fun MapLibreMap.visibleCenterTarget(
    target: LatLng,
    zoom: Double,
    extraBottomInsetPx: Int,
    mapView: MapView?,
): LatLng {
    val rendererHeightPx = height.toInt()
    if (rendererHeightPx <= 0) return target
    val cameraPadding = padding
    val centerYPx = (cameraPadding[1] + rendererHeightPx - cameraPadding[3]) / 2.0
    // Ground scale at the current zoom, per screen pixel, then at the zoom the command applies.
    val metersPerPixel =
        projection.getMetersPerPixelAtLatitude(target.latitude) / (mapView?.pixelRatio?.toDouble() ?: 1.0) *
            2.0.pow(cameraPosition.zoom - zoom)
    val center =
        phoneMapCenterShowingTargetAt(
            target = PhoneMapCoordinate(target.latitude, target.longitude),
            bearingDegrees = cameraPosition.bearing.toFloat(),
            metersPerPixel = metersPerPixel,
            centerYPx = centerYPx,
            targetYPx =
                phoneMapVisibleCenterYPx(rendererHeightPx, phoneMapVisibleBottomInsetPx + extraBottomInsetPx)
                    .toDouble(),
        )
    return LatLng(center.latitude, center.longitude)
}

/** Where [this] command moves the camera: to [target] and [zoom], and to bearing 0 when it asks for north-up. */
internal fun PhoneMapCameraCommand.cameraPosition(
    current: CameraPosition,
    target: LatLng,
    zoom: Double,
): CameraPosition {
    val builder = CameraPosition.Builder(current).target(target).zoom(zoom)
    if (northUp) builder.bearing(0.0)
    return builder.build()
}

/**
 * The camera with the newest padding, to build the next camera move from. MapLibre keeps a padding that was just set
 * aside until the next move, while `cameraPosition` can still carry the old one until a frame is drawn. A move built
 * from that puts the old centre back and drops the new padding.
 */
@Suppress("DEPRECATION") // Reads the same padding applyPhoneMapMarkerAnchor sets.
internal fun MapLibreMap.cameraPositionWithNewestPadding(): CameraPosition =
    CameraPosition
        .Builder(cameraPosition)
        .padding(padding.map(Int::toDouble).toDoubleArray())
        .build()

/**
 * The screen point the newest padding makes the map's centre, shown yet or not. It is counted from where the map shows
 * its target now: MapLibre rounds the view's size up to whole dp, so its centre can be almost a pixel away from the
 * view's, which would add up to a visible slide over the many steps of a panel drag.
 */
@Suppress("DEPRECATION") // Reads the same immediate padding applyPhoneMapMarkerAnchor sets.
internal fun MapLibreMap.phoneMapPaddedCenterPx(): PointF {
    val insets = padding
    val camera = cameraPosition
    val shown = camera.target?.let(projection::toScreenLocation)
    val shownInsets = camera.padding
    if (shown == null || shownInsets == null) {
        return PointF((width + insets[0] - insets[2]) / 2f, (height + insets[1] - insets[3]) / 2f)
    }
    val across = (insets[0] - insets[2]) - (shownInsets[0] - shownInsets[2])
    val down = (insets[1] - insets[3]) - (shownInsets[1] - shownInsets[3])
    return PointF(shown.x + (across / 2).toFloat(), shown.y + (down / 2).toFloat())
}

/**
 * Shows a padding that still waits without moving the map: what is under the new centre becomes the camera target.
 * Otherwise a zoom that keeps the target would slide the old centre there. This is a move of its own because an
 * animated move would change padding and zoom at different rates, which bends the zoom.
 */
internal fun MapLibreMap.settleWaitingPadding() {
    if (!phoneMapPaddingWaits) return
    phoneMapPaddingWaits = false
    val target = projection.fromScreenLocation(phoneMapPaddedCenterPx())
    val settled = CameraPosition.Builder(cameraPositionWithNewestPadding()).target(target).build()
    moveCamera(CameraUpdateFactory.newCameraPosition(settled))
}

/**
 * Centres the map in what the panel and the marker anchor leave visible. While following the location the map moves
 * there at once; otherwise, a running camera animation must not be cut short, so the next camera move does it.
 */
@Suppress("DEPRECATION") // The replacement is a camera move, which would cut a running animation short.
internal fun MapLibreMap.applyPhoneMapMarkerAnchor(anchor: PhoneMapMarkerAnchor): Boolean {
    phoneMapLastMarkerAnchor = anchor
    val rendererHeightPx = height.toInt()
    if (rendererHeightPx <= 0) return false
    // Below a docked panel the full-height map is padded down to the visible area.
    val bottomPadding = phoneMapVisibleBottomInsetPx.coerceIn(0, rendererHeightPx - 1)
    // Beside a half-screen panel the window-wide map is padded in to the half the panel leaves.
    val sides = phoneMapVisibleSideInsets
    val rendererWidthPx = width.toInt()
    val leftPadding = sides.leftPx.coerceIn(0, (rendererWidthPx - 1).coerceAtLeast(0))
    val rightPadding = sides.rightPx.coerceIn(0, (rendererWidthPx - 1 - leftPadding).coerceAtLeast(0))
    val heightPx = phoneMapVisibleHeightPx(rendererHeightPx, bottomPadding)
    val topPadding =
        if (anchor == PhoneMapMarkerAnchor.LOWER) {
            (heightPx * 0.64f).toInt()
        } else {
            0
        }
    val wanted = intArrayOf(leftPadding, topPadding, rightPadding, bottomPadding)
    // MapLibre stores the padding in dp, so reading it back can be a pixel off.
    val paddingNeedsUpdate = padding.zip(wanted).any { (current, next) -> abs(current - next) > 1 }
    if (paddingNeedsUpdate) {
        setPadding(leftPadding, topPadding, rightPadding, bottomPadding)
        phoneMapPaddingWaits = !phoneMapFollowsLocation
        if (phoneMapFollowsLocation) {
            moveCamera(CameraUpdateFactory.newCameraPosition(cameraPositionWithNewestPadding()))
        }
    }
    return paddingNeedsUpdate
}

internal fun PhoneMapCameraSnapshot.toMapLibreCameraUpdate(
    activeMap: MapLibreMap? = null,
    pixelRatio: Double = 1.0,
): CameraUpdate {
    val targetZoom =
        groundResolutionMetersPerPixel?.let { resolution ->
            activeMap?.let { map ->
                val currentResolution =
                    map.projection.getMetersPerPixelAtLatitude(latitude) / pixelRatio
                map.cameraPosition.zoom + log2(currentResolution / resolution)
            }
        } ?: zoom
    val cameraPosition =
        CameraPosition
            .Builder()
            .target(LatLng(latitude, longitude))
            .zoom(targetZoom)
            .bearing(bearingDegrees.toDouble())
            .tilt(activeMap?.cameraPosition?.tilt ?: 0.0)
            .build()
    return CameraUpdateFactory.newCameraPosition(cameraPosition)
}

internal fun MapLibreMap.cameraSnapshotOrNull(pixelRatio: Double = 1.0): PhoneMapCameraSnapshot? =
    runCatching {
        val camera = cameraPosition
        val target = camera.target ?: return@runCatching null
        PhoneMapCameraSnapshot(
            latitude = target.latitude,
            longitude = target.longitude,
            zoom = camera.zoom,
            bearingDegrees = camera.bearing.toFloat(),
            groundResolutionMetersPerPixel =
                projection.getMetersPerPixelAtLatitude(target.latitude) / pixelRatio,
        )
    }.getOrNull()
