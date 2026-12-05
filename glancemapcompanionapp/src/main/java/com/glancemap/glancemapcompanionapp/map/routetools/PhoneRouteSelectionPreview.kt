package com.glancemap.glancemapcompanionapp.map.routetools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteSegment
import com.glancemap.glancemapcompanionapp.map.gpx.toRouteSegments
import com.glancemap.glancemapcompanionapp.map.gpx.toTrailPacingConfig
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.profile.buildTrailRouteProfile

internal const val PHONE_ROUTE_TOOLS_PREVIEW_OVERLAY_ID = "route-tools-preview"

/** Distance, elevation, and time of a routed preview. */
internal data class PhoneRouteSelectionPreview(
    val distanceMeters: Double,
    val elevationGainMeters: Double?,
    val elevationLossMeters: Double?,
    val estimatedDurationSeconds: Double,
)

/** The sections to draw: routed where known, a straight line while a section is still being routed. */
internal fun PhoneRouteDraft.previewSegments(): List<PhoneMapRouteSegment> =
    legs.flatMapIndexed { index, leg ->
        if (leg != null) {
            PhoneMapGpxTrack(PHONE_ROUTE_TOOLS_PREVIEW_OVERLAY_ID, leg).toRouteSegments()
        } else {
            listOf(PhoneMapRouteSegment(waypoints.subList(index, index + 2)))
        }
    }

@Composable
internal fun rememberPhoneRouteToolsPreviewOverlay(
    state: PhoneRouteToolsUiState,
    settings: PhoneMapGpxSettings,
): PhoneMapGpxOverlay? {
    val legs = state.draft?.legs
    val waypoints = state.draft?.waypoints
    val name = stringResource(R.string.map_route_tools_route_preview)
    // Totals and progress change more often than the line; only the line redraws the overlay.
    return remember(legs, waypoints, name, settings) {
        state.draft?.previewSegments()?.takeIf { it.isNotEmpty() }?.let {
            PhoneMapGpxOverlay(PHONE_ROUTE_TOOLS_PREVIEW_OVERLAY_ID, name, it, settings = settings)
        }
    }
}

/** True while a route is built directly on the map, with no panel needed. */
internal fun PhoneRouteToolsUiState.isMapBuilder(): Boolean =
    isOpen &&
        when (mode) {
            PhoneRouteCreationMode.CURRENT_TO_DESTINATION,
            PhoneRouteCreationMode.POINT_A_TO_B,
            PhoneRouteCreationMode.MULTI_POINT_CHAIN,
            -> true

            PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION -> selectedRouteId != null
            PhoneRouteCreationMode.COORDINATES,
            PhoneRouteCreationMode.MODIFY_ROUTE,
            null,
            -> false
        }

internal fun PhoneRouteToolsUiState.canSaveFromMap(): Boolean = isMapBuilder() && !isRouting && draft?.isReady == true

/** Closing, deleting or switching mode asks first once there is a real route to lose. */
internal fun PhoneRouteToolsUiState.hasDraftToLose(): Boolean = isMapBuilder() && mapRouteCreationPoints().size >= 2

internal fun PhoneRouteToolsUiState.mapRouteCreationPoints(): List<GeoPoint> =
    when (mode) {
        PhoneRouteCreationMode.CURRENT_TO_DESTINATION ->
            destination?.let { listOfNotNull(origin, it) }.orEmpty()
        PhoneRouteCreationMode.POINT_A_TO_B -> listOfNotNull(pointA, pointB)
        PhoneRouteCreationMode.MULTI_POINT_CHAIN -> chainPoints
        PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION ->
            destination?.let { listOfNotNull(extendedRoutePoints().lastOrNull()?.location, it) }.orEmpty()

        PhoneRouteCreationMode.COORDINATES,
        PhoneRouteCreationMode.MODIFY_ROUTE,
        null,
        -> emptyList()
    }

/** The GPX being continued, or nothing for a new route. */
internal fun PhoneRouteToolsUiState.extendedRoutePoints(): List<TrailPoint> =
    if (mode == PhoneRouteCreationMode.EXTEND_ROUTE_TO_DESTINATION) {
        editableRoutes
            .firstOrNull { it.id == selectedRouteId }
            ?.track
            ?.points
            .orEmpty()
    } else {
        emptyList()
    }

internal fun buildPhoneRoutedRouteSelectionPreview(
    points: List<TrailPoint>,
    settings: PhoneMapGpxSettings,
    generalSettings: PhoneGeneralSettings,
): PhoneRouteSelectionPreview? =
    buildPhoneTrackSelectionPreview(
        trailPoints =
            if (points.all { it.elevationMeters != null }) {
                points
            } else {
                points.map { it.copy(elevationMeters = null) }
            },
        settings = settings,
        generalSettings = generalSettings,
    )

private fun buildPhoneTrackSelectionPreview(
    trailPoints: List<TrailPoint>,
    settings: PhoneMapGpxSettings,
    generalSettings: PhoneGeneralSettings,
): PhoneRouteSelectionPreview? {
    if (trailPoints.size < 2) return null
    val elevationAvailableForEveryPoint = trailPoints.all { it.elevationMeters != null }
    val profile =
        buildTrailRouteProfile(
            trailPoints,
            settings.toTrailPacingConfig(trailPoints, generalSettings),
        )
    return PhoneRouteSelectionPreview(
        distanceMeters = profile.totalDistanceMeters,
        elevationGainMeters = profile.totalAscentMeters.takeIf { elevationAvailableForEveryPoint },
        elevationLossMeters = profile.totalDescentMeters.takeIf { elevationAvailableForEveryPoint },
        estimatedDurationSeconds = profile.estimatedDurationSeconds,
    )
}
