package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.controls.labelResource
import com.glancemap.glancemapcompanionapp.map.maplibre.MapRuntime
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreStyleReplayPart
import com.glancemap.glancemapcompanionapp.map.maplibre.poiIdAt
import com.glancemap.glancemapcompanionapp.map.maplibre.recordStyleReplayPartApplied
import com.glancemap.glancemapcompanionapp.map.maplibre.renderPois
import com.glancemap.glancemapcompanionapp.map.mapsforge.phoneMapViewportOrNull
import com.glancemap.glancemapcompanionapp.map.offline.bundle.labelResource
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupStat
import com.glancemap.glancemapcompanionapp.map.recording.elevationLabel
import com.glancemap.glancemapcompanionapp.map.storage.labelResource
import com.glancemap.trailcore.poi.PoiType
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.roundToInt

@Composable
internal fun SynchronizePoiOverlay(
    runtime: MapRuntime,
    pois: List<PhoneMapPoi>,
    isVisible: Boolean,
    settings: PhoneMapPoiSettings,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentPois by rememberUpdatedState(pois)
    val currentIsVisible by rememberUpdatedState(isVisible)
    val currentSettings by rememberUpdatedState(settings)
    LaunchedEffect(runtime.map, runtime.generation.styleReplayKey, pois, isVisible, settings) {
        runtime.withCurrentLoadedStyle(latestRuntime = { currentRuntime }) { _, mapView, style ->
            style.renderPois(
                pois = currentPois,
                isVisible = currentIsVisible,
                settings = currentSettings,
                context = mapView.context,
            )
            currentRuntime.recordStyleReplayPartApplied(PhoneMapLibreStyleReplayPart.POI)
        }
    }
}

@Composable
internal fun ObservePoiViewport(
    runtime: MapRuntime,
    isVisible: Boolean,
    onViewportChanged: (PhoneMapViewport) -> Unit,
) {
    val currentRuntime by rememberUpdatedState(runtime)
    val currentOnViewportChanged by rememberUpdatedState(onViewportChanged)
    DisposableEffect(runtime.map, runtime.generation.renderer, isVisible) {
        val activeMap = runtime.map
        if (activeMap == null || !isVisible) return@DisposableEffect onDispose {}

        val listener =
            MapLibreMap.OnCameraIdleListener {
                if (runtime.isRendererCurrentIn(currentRuntime)) {
                    activeMap.phoneMapViewportOrNull()?.let(currentOnViewportChanged)
                }
            }
        activeMap.addOnCameraIdleListener(listener)
        listener.onCameraIdle()
        onDispose { activeMap.removeOnCameraIdleListener(listener) }
    }
}

@Composable
internal fun ObservePoiSelection(
    runtime: MapRuntime,
    pois: List<PhoneMapPoi>,
    isVisible: Boolean,
    onPoiSelected: (PhoneMapPoi) -> Unit,
) {
    val poiById = remember(pois) { pois.associateBy(PhoneMapPoi::id) }
    val currentRuntime by rememberUpdatedState(runtime)
    val currentPois by rememberUpdatedState(poiById)
    val currentOnPoiSelected by rememberUpdatedState(onPoiSelected)
    DisposableEffect(runtime.map, runtime.generation.renderer, isVisible) {
        val activeMap = runtime.map
        if (activeMap == null || !isVisible) return@DisposableEffect onDispose {}

        val listener =
            MapLibreMap.OnMapClickListener { point ->
                if (!runtime.isRendererCurrentIn(currentRuntime)) {
                    false
                } else {
                    val poi =
                        activeMap
                            .poiIdAt(activeMap.projection.toScreenLocation(point))
                            ?.let(currentPois::get)
                    if (poi == null) {
                        false
                    } else {
                        currentOnPoiSelected(poi)
                        true
                    }
                }
            }
        activeMap.addOnMapClickListener(listener)
        onDispose { activeMap.removeOnMapClickListener(listener) }
    }
}

@Composable
internal fun BoxScope.PhoneMapPoiDetailsCard(
    poi: PhoneMapPoi,
    isMetric: Boolean,
    onDismiss: () -> Unit,
    onUseAsCheckpoint: (() -> Unit)? = null,
    stack: PhoneMapPoiStackPosition? = null,
) {
    val details = poi.details
    val kinds = poi.cardKinds()
    val kindLabels =
        listOfNotNull(
            kinds.activity?.let { stringResource(it.label) },
            kinds.type?.let { stringResource(it.labelResource()) },
            kinds.category,
        )
    val elevationLabel = stringResource(R.string.map_popup_stat_elevation)
    val sleepingPlacesLabel = stringResource(R.string.map_popup_stat_sleeping_places)
    val statusLabel = stringResource(R.string.map_popup_stat_status)
    val elevation = details?.elevationMeters?.let { phoneMapPopupElevation(it, isMetric) }
    val stats =
        listOfNotNull(
            elevation?.let { PhoneMapPopupStat(elevationLabel, it) },
            details?.sleepingPlaces?.let { PhoneMapPopupStat(sleepingPlacesLabel, it.toString()) },
            details?.state?.let { PhoneMapPopupStat(statusLabel, it) },
        )
    PhoneMapPoiPlaceCard(
        poi = poi,
        texts =
            PhoneMapPoiCardTexts(
                title = poi.label ?: kindLabels.first(),
                kinds = kindLabels.joinToString(" · "),
                facts = stats.joinToString(" · ") { "${it.label} ${it.value}" }.takeIf(String::isNotEmpty),
            ),
        onDismiss = onDismiss,
        primaryAction =
            onUseAsCheckpoint?.let { onUse ->
                PhoneMapPopupAction(stringResource(R.string.hike_add_checkpoint), onUse)
            },
        content = phoneMapPoiCardContent(poi, stack),
    )
}

/** The POI's notes or short description, then "1 of N" when other POIs share its place. */
private fun phoneMapPoiCardContent(
    poi: PhoneMapPoi,
    stack: PhoneMapPoiStackPosition?,
): (@Composable ColumnScope.() -> Unit)? {
    val notes = poi.notes
    val description = poi.details?.shortDescription
    if (notes == null && description == null && stack == null) return null
    return {
        if (notes != null) {
            PhoneMapPoiNotesContent(notes)
        } else if (description != null) {
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        stack?.let { PhoneMapPoiStackStepper(it) }
    }
}

/** Whole metres, or feet when imperial units are selected. */
@Composable
internal fun phoneMapPopupElevation(
    elevationMeters: Int,
    isMetric: Boolean,
): String =
    if (isMetric) {
        stringResource(R.string.map_popup_value_meters, elevationMeters)
    } else {
        stringResource(R.string.map_popup_value_feet, (elevationMeters * METERS_TO_FEET).roundToInt())
    }

private const val METERS_TO_FEET = 3.28084

internal fun PoiType.labelResource(): Int =
    when (this) {
        PoiType.PEAK -> R.string.map_poi_type_peak
        PoiType.WATER -> R.string.map_poi_type_water
        PoiType.HUT -> R.string.map_poi_type_hut
        PoiType.CAMP -> R.string.map_poi_type_camp
        PoiType.FOOD -> R.string.map_poi_type_food
        PoiType.TOILET -> R.string.map_poi_type_toilet
        PoiType.TRANSPORT -> R.string.map_poi_type_transport
        PoiType.BIKE -> R.string.map_poi_type_bike
        PoiType.VIEWPOINT -> R.string.map_poi_type_viewpoint
        PoiType.PARKING -> R.string.map_poi_type_parking
        PoiType.SHOP -> R.string.map_poi_type_shop
        PoiType.GENERIC -> R.string.map_poi_type_generic
        PoiType.CUSTOM -> R.string.map_poi_type_custom
    }

private fun MapLibreMap.phoneMapViewportOrNull(): PhoneMapViewport? =
    runCatching {
        val bounds = projection.visibleRegion.latLngBounds
        PhoneMapViewport(
            minLat = bounds.latitudeSouth,
            maxLat = bounds.latitudeNorth,
            minLon = bounds.longitudeWest,
            maxLon = bounds.longitudeEast,
            zoom = cameraPosition.zoom,
        )
    }.getOrNull()
