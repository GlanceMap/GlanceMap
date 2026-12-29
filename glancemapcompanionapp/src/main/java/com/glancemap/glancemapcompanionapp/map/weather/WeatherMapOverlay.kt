package com.glancemap.glancemapcompanionapp.map.weather

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikePlan
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeUiState
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeWeatherSample
import com.glancemap.glancemapcompanionapp.hike.routeZone
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapCameraSnapshot
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPointSelectionMarker
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings
import com.glancemap.trailcore.geo.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.ZoneId
import kotlin.math.roundToInt

/** The open activity, and its view model, which owns the graph's cursor. */
internal data class WeatherMapHike(
    val ui: PhoneHikeUiState,
    /** False while the activity's own line is hidden: its weather would hang in the air. */
    val onMap: Boolean,
    val controller: PhoneHikeViewModel?,
)

/** The map the weather is drawn on. */
internal data class WeatherMapView(
    val settings: MutableState<PhoneMapSettings>,
    val camera: () -> PhoneMapCameraSnapshot,
    val gpx: PhoneMapGpxSettings,
    /** The 2D map is on screen; the 3D view has no weather. */
    val active: Boolean,
)

/**
 * What the weather layer adds to the map; empty while it is off. Each part is read only where it is drawn, so sliding
 * through the hours, playback and moving the map do not compose the map screen again.
 */
@Stable
internal class WeatherMapLayer {
    var shapes by mutableStateOf<WeatherMapShapes?>(null)
        internal set
    var route by mutableStateOf<List<PhoneMapGpxOverlay>>(emptyList())
        internal set
    var markers by mutableStateOf<List<PhoneMapPointSelectionMarker>>(emptyList())
        internal set
    var bar by mutableStateOf<WeatherMapBarState?>(null)
        internal set
    var actions by mutableStateOf(WeatherMapBarActions())
        internal set
}

@Composable
internal fun rememberWeatherMapLayer(
    hike: WeatherMapHike,
    map: WeatherMapView,
): WeatherMapLayer {
    val layer = remember { WeatherMapLayer() }
    KeepWeatherMapLayer(layer, hike, map)
    return layer
}

/** The activity's walk once worked out; [pending] while that runs, so no other place is loaded meanwhile. */
private data class WalkState(
    val walk: WeatherMapWalk? = null,
    val pending: Boolean = false,
)

/** Loads the weather and fills [layer]. It composes on its own: its camera and clock must not reach the map screen. */
@Composable
private fun KeepWeatherMapLayer(
    layer: WeatherMapLayer,
    hike: WeatherMapHike,
    map: WeatherMapView,
) {
    val controller = viewModel<WeatherMapViewModel>(factory = WeatherMapViewModel.Factory).controller
    val state by controller.state.collectAsStateWithLifecycle()
    val enabled = map.settings.value.weatherOverlayEnabled
    val shown = enabled && map.active
    val now by rememberNowEpochSeconds(shown)
    val zone = remember(hike.ui.plan?.zoneId, hike.ui.weather) { hike.ui.routeZone() }
    val walkState = rememberWalk(hike, enabled, zone)
    val walk = walkState.walk
    val window = LocalWindowInfo.current

    fun target(): WeatherMapTarget {
        val time = System.currentTimeMillis() / MILLIS_PER_SECOND
        val camera = map.camera()
        // The whole window counts: a panel over the map closes again, and the map under it keeps its centre.
        val view = weatherMapSpan(window.containerSize, camera)
        return walk?.target(time) ?: weatherMapPlaceTarget(camera.place, time, view)
    }
    ShowRadarOrForecast(map.settings)
    // Turning the layer on or opening another activity asks for its weather; moving the map or waiting never does.
    LaunchedEffect(enabled, walk, walkState.pending) {
        if (!enabled) controller.hide()
        if (!enabled || walkState.pending) return@LaunchedEffect
        // A start being dragged changes the walk many times; only where it ends is worth a request.
        delay(SETTLE_MILLIS)
        controller.show(target())
    }
    val steps = rememberSteps(hike.ui.weather, state.forecast.takeIf { shown }, walk.takeIf { shown })
    val route = remember(walk, steps, map.gpx) { walk?.overlays(steps, map.gpx).orEmpty() }
    val playback = rememberWeatherMapPlayback(hike, walk)
    val cursor = if (playback == null) cursorEpochSeconds(hike.ui, walk) else null
    // A move on the activity's graph takes over from the slider, and so does playback.
    LaunchedEffect(cursor, playback != null) { if (cursor != null || playback != null) controller.pickTime(null) }
    val time = weatherMapTime(state, playback?.epochSeconds ?: cursor, walk, now)
    val shapes = rememberShapes(state.forecast.takeIf { shown }, time)
    val bar = if (shown) rememberBarState(state, BarPlace(walk, steps, map.camera, zone), time, now) else null
    val latestTarget by rememberUpdatedState(::target)
    val latestPlayback by rememberUpdatedState(playback)
    val actions =
        remember(controller, map.settings, hike.controller) {
            WeatherMapBarActions(
                onTimePicked = { picked ->
                    val playing = latestPlayback
                    if (playing == null) {
                        hike.controller?.stopInspecting()
                        controller.pickTime(picked)
                    } else {
                        playing.seek(picked)
                    }
                },
                onRefresh = { controller.refresh(latestTarget()) },
                onClose = { map.settings.value = map.settings.value.copy(weatherOverlayEnabled = false) },
            )
        }
    SideEffect {
        layer.shapes = shapes
        layer.route = if (shown) route else emptyList()
        // Playback and the graph's cursor have a marker of their own.
        layer.markers = pickedMarker(walk, state.pickedEpochSeconds.takeIf { shown })
        layer.bar = bar
        layer.actions = actions
    }
}

private val PhoneMapCameraSnapshot.place: GeoPoint get() = GeoPoint(latitude, longitude)

/** Ticks once a minute while the layer shows; nothing runs behind a hidden map. */
@Composable
private fun rememberNowEpochSeconds(running: Boolean): MutableState<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis() / MILLIS_PER_SECOND) }
    LaunchedEffect(running) {
        while (running) {
            now.longValue = System.currentTimeMillis() / MILLIS_PER_SECOND
            delay(NOW_TICK_MILLIS)
        }
    }
    return now
}

@Composable
private fun rememberWalk(
    hike: WeatherMapHike,
    enabled: Boolean,
    zone: ZoneId,
): WalkState {
    val model = hike.ui.model.takeIf { enabled && hike.onMap }
    val plan = hike.ui.plan?.withoutCursor()
    val departure = remember(plan, zone) { plan?.departureInstant(zone) }
    val loading = enabled && hike.ui.loading
    val state by produceState(WalkState(pending = true), model, plan, departure, zone, loading) {
        value = WalkState(pending = loading || (model != null && departure != null))
        if (model != null && plan != null && departure != null) {
            val walk = withContext(Dispatchers.Default) { WeatherMapWalk(model, plan, departure, zone) }
            // A walk that is over says nothing about the weather ahead.
            value = WalkState(walk.takeIf { it.arrivalEpochSeconds * MILLIS_PER_SECOND > System.currentTimeMillis() })
        }
    }
    return state
}

/** The plan holds the graph's cursor too, which moves many times a second and changes no time. */
private fun PhoneHikePlan.withoutCursor(): PhoneHikePlan {
    val still = copy(inspecting = false)
    return still.copy(cursorSegmentIndex = 0, cursorFraction = 0.0)
}

@Composable
private fun rememberSteps(
    samples: List<PhoneHikeWeatherSample>,
    forecast: WeatherMapForecast?,
    walk: WeatherMapWalk?,
): List<WeatherMapStep> {
    val computed by produceState<Pair<WeatherMapWalk, List<WeatherMapStep>>?>(null, walk, forecast, samples) {
        value = walk?.let { it to withContext(Dispatchers.Default) { it.steps(forecast, samples) } }
    }
    // Another activity's steps must not colour this one while its own are worked out.
    return computed?.takeIf { it.first === walk }?.second.orEmpty()
}

@Composable
private fun rememberShapes(
    forecast: WeatherMapForecast?,
    epochSeconds: Long,
): WeatherMapShapes? {
    val frame = forecast?.frameAt(epochSeconds)
    // The frame before stays up while the next is worked out, so sliding does not blink.
    val shapes by produceState<WeatherMapShapes?>(null, forecast, frame) {
        value = frame?.let { withContext(Dispatchers.Default) { forecast.shapes(it) } }
    }
    return shapes.takeIf { forecast != null }
}

/** What the time bar speaks about: the walk, or the middle of the map. */
private class BarPlace(
    val walk: WeatherMapWalk?,
    val steps: List<WeatherMapStep>,
    val camera: () -> PhoneMapCameraSnapshot,
    val zone: ZoneId,
)

@Composable
private fun rememberBarState(
    state: WeatherMapUiState,
    place: BarPlace,
    time: Long,
    now: Long,
): WeatherMapBarState {
    val forecast = state.forecast
    // Panning moves the centre every frame; a new outlook every few hundred metres is enough.
    val center by remember(place.camera) { derivedStateOf { place.camera().place.rounded() } }
    val stepsHere = remember(forecast, center) { forecast?.stepsAt(center).orEmpty() }
    val steps = if (place.walk != null) place.steps else stepsHere
    val outlook = remember(steps, now) { weatherMapOutlook(steps, fromEpochSeconds = now) }
    val here = place.walk?.placeAt(time) ?: center.takeIf { place.walk == null }
    return WeatherMapBarState(
        onRoute = place.walk != null,
        outlook = outlook,
        epochSeconds = time,
        condition = here?.let { forecast?.conditionAt(it, time) },
        forecast = forecast,
        loading = state.loading,
        failure = state.failure,
        outsideArea = place.walk == null && forecast != null && !forecast.grid.area.contains(center),
        nowEpochSeconds = now,
        zone = place.zone,
    )
}

private fun GeoPoint.rounded(): GeoPoint = GeoPoint(latitude.rounded(), longitude.rounded())

private fun Double.rounded(): Double = (this * CENTER_SCALE).roundToInt() / CENTER_SCALE

private const val CENTER_SCALE = 200.0
private const val MILLIS_PER_SECOND = 1_000L
private const val NOW_TICK_MILLIS = 60_000L
private const val SETTLE_MILLIS = 400L
