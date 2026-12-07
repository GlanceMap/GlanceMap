package com.glancemap.glancemapcompanionapp.map.guidance

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.brouter.PhoneBRouterRoutePlanner
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxOverlay
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.toRouteSegments
import com.glancemap.glancemapcompanionapp.map.layers.summary
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneRouteSelectionPreview
import com.glancemap.glancemapcompanionapp.map.routetools.buildPhoneRoutedRouteSelectionPreview
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.routing.BRouterMissingRoutingDataException
import com.glancemap.trailcore.routing.BRouterRouteOutput
import com.glancemap.trailcore.routing.BRouterRoutePreset
import com.glancemap.trailcore.routing.BRouterRouteRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import kotlin.coroutines.coroutineContext

private const val LIVE_ROUTE_SETTLE_MS = 150L
private const val LIVE_ROUTE_ONLINE_SETTLE_MS = 2_000L - LIVE_ROUTE_SETTLE_MS
private const val LIVE_ROUTE_ORIGIN_CHANGE_METERS = 15.0

internal data class PhoneLiveRouteInputs(
    val enabled: Boolean,
    val visible: Boolean,
    val location: PhoneMapLocation?,
    val target: PhoneMapCoordinate?,
    val routingDataVersion: Long,
    val gpx: PhoneMapGpxSettings,
    val general: PhoneGeneralSettings,
)

internal data class PhoneLiveRoutePreview(
    val output: BRouterRouteOutput,
    val summary: PhoneRouteSelectionPreview,
    val targetGapMeters: Double,
    val overlay: PhoneMapGpxOverlay,
)

internal data class PhoneLiveRouteCalculation(
    val request: BRouterRouteRequest,
    val preview: PhoneLiveRoutePreview? = null,
    @param:StringRes val error: Int? = null,
) {
    fun currentFor(other: BRouterRouteRequest?) = takeIf { sameLiveRouteRequest(request, other) }
}

internal data class PhoneLiveRouteUi(
    val preview: PhoneLiveRoutePreview?,
    @param:StringRes val status: Int?,
    val enableOnlineFallback: (() -> Unit)? = null,
    val isLocked: Boolean = false,
    val toggleLock: (() -> Unit)? = null,
    /** True while a route to the current pointer is being found. */
    val isCalculating: Boolean = false,
    /** The last route, kept on the card while the next one is found so the card keeps its place and size. */
    val previousPreview: PhoneLiveRoutePreview? = null,
)

internal data class PhoneLiveRouteLock(
    val preview: PhoneLiveRoutePreview? = null,
) {
    fun toggle(current: PhoneLiveRoutePreview) = PhoneLiveRouteLock(current.takeIf { preview == null })

    fun activeRequest(request: BRouterRouteRequest?): BRouterRouteRequest? = request.takeIf { preview == null }

    fun displayedPreview(current: PhoneLiveRoutePreview?): PhoneLiveRoutePreview? = preview ?: current
}

@Composable
internal fun rememberPhoneLiveRoute(inputs: PhoneLiveRouteInputs): PhoneLiveRouteUi? {
    var lock by remember(inputs.enabled) { mutableStateOf(PhoneLiveRouteLock()) }
    val context = LocalContext.current.applicationContext
    val planner = remember(context) { PhoneBRouterRoutePlanner(context) }
    val active = inputs.enabled && inputs.visible
    WarmUpPhoneLiveRoute(planner, active, inputs.general.liveRoutePreset())
    if (!active) return null
    // Read each time the preview opens, so a change in GPX creation settings applies to the next preview.
    val fallback = remember(context) { PhoneLiveRouteOnlineFallback(PhoneGeneralSettingsPreferences(context)) }
    val onlineFallbackEnabled = fallback.enabled
    val request = inputs.routeRequest()
    val currentRequest by rememberUpdatedState(lock.activeRequest(request))
    var calculation by remember(planner, inputs.routingDataVersion, inputs.gpx, inputs.general, onlineFallbackEnabled) {
        mutableStateOf<PhoneLiveRouteCalculation?>(null)
    }
    var lastRoute by remember(planner, inputs.routingDataVersion, inputs.gpx, inputs.general, onlineFallbackEnabled) {
        mutableStateOf<PhoneLiveRoutePreview?>(null)
    }
    LaunchedEffect(planner, inputs.routingDataVersion, inputs.gpx, inputs.general, onlineFallbackEnabled) {
        collectPhoneLiveRoutePreviews(
            snapshotFlow { currentRequest },
            route = { routeRequest ->
                calculatePhoneLiveRoutePreview(context, planner, routeRequest, inputs, fallback.active)
            },
            onCalculation = { result ->
                calculation = result
                lastRoute = lastRoute.keptFor(result)
            },
        )
    }
    val current = calculation?.currentFor(request)
    val preview = lock.displayedPreview(current?.preview)
    val offerFallback =
        preview == null &&
            fallback.canOffer &&
            current?.error == R.string.map_live_route_download_packs
    val status =
        when {
            preview != null -> null
            offerFallback -> R.string.map_live_route_online_fallback_description
            current?.error != null -> current.error
            inputs.location == null -> R.string.map_live_route_waiting_for_gps
            request == null -> R.string.map_live_route_aim
            else -> R.string.map_live_route_calculating
        }
    val isCalculating = status == R.string.map_live_route_calculating
    return PhoneLiveRouteUi(
        preview = preview,
        status = status,
        enableOnlineFallback = if (offerFallback) fallback::enable else null,
        isLocked = lock.preview != null,
        toggleLock = preview?.let { route -> { lock = lock.toggle(route) } },
        isCalculating = isCalculating,
        previousPreview = lastRoute.takeIf { isCalculating },
    )
}

/**
 * The saved live routing online fallback, read when the preview opens. It only goes online while Online routing
 * is on in Route Tools; the card offers to turn it on, which saves it for later previews.
 */
@Stable
internal class PhoneLiveRouteOnlineFallback(
    private val preferences: PhoneGeneralSettingsPreferences,
) {
    private val onlineRoutingAllowed = preferences.isOnlineRoutingEnabled()

    var enabled by mutableStateOf(preferences.isLiveRouteOnlineFallbackEnabled())
        private set

    /** A calculation may ask BRouter online where packs are missing. */
    val active: Boolean get() = onlineRoutingAllowed && enabled

    /** The card may offer to turn it on. */
    val canOffer: Boolean get() = onlineRoutingAllowed && !enabled

    fun enable() {
        preferences.setLiveRouteOnlineFallbackEnabled(true)
        enabled = true
    }
}

/**
 * The route to keep on the card: a new calculation starting (null) keeps the last route, a finished
 * one replaces it, and an error clears it so the card never shows figures of a route that failed.
 */
internal fun PhoneLiveRoutePreview?.keptFor(
    calculation: PhoneLiveRouteCalculation?,
): PhoneLiveRoutePreview? = if (calculation == null) this else calculation.preview

private suspend fun calculatePhoneLiveRoutePreview(
    context: Context,
    planner: PhoneBRouterRoutePlanner,
    request: BRouterRouteRequest,
    inputs: PhoneLiveRouteInputs,
    onlineFallbackEnabled: Boolean,
): PhoneLiveRoutePreview =
    withContext(Dispatchers.Default) {
        val date = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date())
        val title = context.getString(R.string.map_live_route_title, date)
        val output =
            routePhoneLivePreviewOfflineFirst(
                offline = { planner.createOfflinePreview(request, title) },
                online =
                    if (onlineFallbackEnabled) {
                        { planner.createOnlineRoute(request, title) }
                    } else {
                        null
                    },
            )
        buildPhoneLiveRoutePreview(output, request, inputs.gpx, inputs.general)
    }

internal suspend fun routePhoneLivePreviewOfflineFirst(
    offline: suspend () -> BRouterRouteOutput,
    online: (suspend () -> BRouterRouteOutput)? = null,
): BRouterRouteOutput =
    try {
        offline()
    } catch (missing: BRouterMissingRoutingDataException) {
        if (online == null) throw missing
        delay(LIVE_ROUTE_ONLINE_SETTLE_MS)
        online()
    }

internal suspend fun collectPhoneLiveRoutePreviews(
    requests: Flow<BRouterRouteRequest?>,
    route: suspend (BRouterRouteRequest) -> PhoneLiveRoutePreview,
    onCalculation: (PhoneLiveRouteCalculation?) -> Unit,
) {
    requests.distinctUntilChanged(::sameLiveRouteRequest).collectLatest { request ->
        onCalculation(null)
        if (request == null) return@collectLatest
        delay(LIVE_ROUTE_SETTLE_MS)
        val result =
            runCatching { route(request) }.fold(
                onSuccess = { PhoneLiveRouteCalculation(request, preview = it) },
                onFailure = { failure ->
                    if (failure is CancellationException || failure !is Exception) throw failure
                    val error =
                        if (failure is BRouterMissingRoutingDataException) {
                            R.string.map_live_route_download_packs
                        } else {
                            R.string.map_route_tools_preview_failed
                        }
                    PhoneLiveRouteCalculation(request, error = error)
                },
            )
        coroutineContext.ensureActive()
        onCalculation(result)
    }
}

internal fun buildPhoneLiveRoutePreview(
    output: BRouterRouteOutput,
    request: BRouterRouteRequest,
    gpx: PhoneMapGpxSettings,
    general: PhoneGeneralSettings,
): PhoneLiveRoutePreview {
    val summary = requireNotNull(buildPhoneRoutedRouteSelectionPreview(output.points, gpx, general))
    val track = PhoneMapGpxTrack("live-route-preview", output.points)
    return PhoneLiveRoutePreview(
        output = output,
        summary = summary,
        targetGapMeters = haversineDistanceMeters(output.points.last().location, request.destination),
        overlay = PhoneMapGpxOverlay(track.id, output.title, track.toRouteSegments(), settings = gpx),
    )
}

private fun PhoneLiveRouteInputs.routeRequest(): BRouterRouteRequest? {
    val fix = location
    val pointer = target
    if (fix == null || pointer == null) return null
    val origin = GeoPoint(fix.latitude, fix.longitude)
    val destination = GeoPoint(pointer.latitude, pointer.longitude)
    return BRouterRouteRequest(
        origin = origin,
        destination = destination,
        preset = general.liveRoutePreset(),
    ).takeIf { haversineDistanceMeters(origin, destination) >= LIVE_ROUTE_ORIGIN_CHANGE_METERS }
}

private fun PhoneGeneralSettings.liveRoutePreset(): BRouterRoutePreset =
    if (activityProfile == PhoneActivityProfile.BIKE) {
        BRouterRoutePreset.BIKE_TOURING
    } else {
        BRouterRoutePreset.BALANCED_HIKE
    }

/**
 * Prepares the routing profile as soon as the card shows, while the user still waits for GPS or picks
 * a destination, so the first route is not slowed by it. A storage move hides the card, so this never
 * writes profiles into storage being moved.
 */
@Composable
private fun WarmUpPhoneLiveRoute(
    planner: PhoneBRouterRoutePlanner,
    active: Boolean,
    preset: BRouterRoutePreset,
) {
    LaunchedEffect(planner, active, preset) {
        if (!active) return@LaunchedEffect
        // Only the preset and profile options matter; the points are never routed.
        val nowhere = GeoPoint(0.0, 0.0)
        val request = BRouterRouteRequest(origin = nowhere, destination = nowhere, preset = preset)
        // Best effort: the first route repeats this work and reports its own error.
        runCatching { planner.warmUpOfflinePreview(request) }.onFailure { failure ->
            if (failure is CancellationException || failure !is Exception) throw failure
        }
    }
}

private fun sameLiveRouteRequest(
    previous: BRouterRouteRequest?,
    current: BRouterRouteRequest?,
): Boolean =
    previous == current ||
        (
            previous != null &&
                current != null &&
                previous.copy(origin = current.origin) == current &&
                haversineDistanceMeters(previous.origin, current.origin) < LIVE_ROUTE_ORIGIN_CHANGE_METERS
        )
