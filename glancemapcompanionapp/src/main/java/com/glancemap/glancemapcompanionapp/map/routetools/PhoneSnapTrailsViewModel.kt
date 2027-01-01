package com.glancemap.glancemapcompanionapp.map.routetools

import android.net.Uri
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.library.pacing
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint
import com.glancemap.trailcore.routing.BRouterRoutePreset
import com.glancemap.trailcore.routing.BRouterRouteRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/**
 * The recording to snap: a Library route by [routeId], or a GPX from the chosen folder or received from the watch by
 * [uri]. [mustCheckRecording] asks to refuse a file that turns out to be a planned route.
 */
internal data class PhoneSnapTrailsSource(
    val name: String,
    val routeId: String? = null,
    val uri: Uri? = null,
    val mustCheckRecording: Boolean = false,
)

/** A file that holds a planned route, not a recording; Snap to trails only snaps recordings. */
internal class PhoneSnapNotRecordingException : IllegalArgumentException("Not a recording.")

/** What to snap, its Hike/Bike type and Library folder, and how to total it. */
internal data class PhoneSnapTrailsRequest(
    val source: PhoneSnapTrailsSource,
    val activity: PhoneLibraryActivity,
    val folderId: String?,
    val gpxSettings: PhoneMapGpxSettings,
)

/** A snapped route to write as a new Library route beside the recording. */
internal class PhoneSnapTrailsSave(
    val title: String,
    val gpxBytes: ByteArray,
    val points: List<TrailPoint>,
    val activity: PhoneLibraryActivity,
    val folderId: String?,
)

internal sealed interface PhoneSnapTrailsUiState {
    data object Idle : PhoneSnapTrailsUiState

    /** Routing leg [done] of [total]; [total] is 0 while the recording is read. */
    data class Routing(
        val done: Int,
        val total: Int,
    ) : PhoneSnapTrailsUiState

    data class MissingRoutingData(
        val request: PhoneSnapTrailsRequest,
    ) : PhoneSnapTrailsUiState

    data class Preview(
        val request: PhoneSnapTrailsRequest,
        val title: String,
        val recorded: List<TrailPoint>,
        val result: PhoneSnapResult,
        val summary: PhoneRouteSelectionPreview?,
        val isSaving: Boolean = false,
    ) : PhoneSnapTrailsUiState

    data class Saved(
        val title: String,
    ) : PhoneSnapTrailsUiState

    data class Failed(
        @param:StringRes val message: Int,
    ) : PhoneSnapTrailsUiState
}

/**
 * Snap to trails: turns a recording into a planned route that follows the trail network, routed leg by leg off the
 * main thread, previewed, and saved as a new GPX only when the hiker taps Save. The recording is never changed.
 */
internal class PhoneSnapTrailsViewModel(
    private val deps: PhoneSnapTrailsDependencies,
) : ViewModel() {
    private val mutableState = MutableStateFlow<PhoneSnapTrailsUiState>(PhoneSnapTrailsUiState.Idle)
    val state: StateFlow<PhoneSnapTrailsUiState> = mutableState.asStateFlow()
    private var job: Job? = null

    fun start(request: PhoneSnapTrailsRequest) {
        job?.cancel()
        mutableState.value = PhoneSnapTrailsUiState.Routing(0, 0)
        job = viewModelScope.launch { snap(request) }
    }

    /** After the download prompt: checks the routing files again and snaps. */
    fun continueAfterDownload() {
        val missing = mutableState.value as? PhoneSnapTrailsUiState.MissingRoutingData ?: return
        start(missing.request)
    }

    /** The user agreed to online routing, the same setting as for new routes: it stays on until turned off there. */
    fun goOnline() {
        val missing = mutableState.value as? PhoneSnapTrailsUiState.MissingRoutingData ?: return
        deps.routing.online.enable()
        start(missing.request)
    }

    /** Stops routing or leaves the preview; nothing is saved. */
    fun cancel() {
        job?.cancel()
        job = null
        mutableState.value = PhoneSnapTrailsUiState.Idle
    }

    fun dismiss() {
        val current = mutableState.value
        if (current is PhoneSnapTrailsUiState.Saved || current is PhoneSnapTrailsUiState.Failed) cancel()
    }

    @Suppress("TooGenericExceptionCaught") // Reading or writing a GPX fails with varied exception types.
    fun save() {
        val preview = mutableState.value as? PhoneSnapTrailsUiState.Preview ?: return
        if (preview.isSaving) return
        mutableState.value = preview.copy(isSaving = true)
        job =
            viewModelScope.launch {
                mutableState.value =
                    try {
                        val points = preview.result.points
                        val bytes = withContext(deps.compute) { encodePhoneRouteGpx(preview.title, points) }
                        val request = preview.request
                        val save = PhoneSnapTrailsSave(preview.title, bytes, points, request.activity, request.folderId)
                        deps.files.save(save)
                        PhoneSnapTrailsUiState.Saved(preview.title)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        PhoneSnapTrailsUiState.Failed(R.string.snap_trails_save_failed)
                    }
            }
    }

    @Suppress("TooGenericExceptionCaught") // A broken GPX or profile fails with varied exception types.
    private suspend fun snap(request: PhoneSnapTrailsRequest) {
        val log = PhoneSnapTrailsLog(deps.clock(), request.activity)
        try {
            val recorded = deps.files.loadRecording(request.source)
            log.pointsIn = recorded.size
            require(recorded.size >= 2)
            val locations = recorded.map { it.location }
            val online = deps.files.routingFilesMissing(locations)
            log.online = online
            if (online && !deps.routing.online.isEnabled()) {
                mutableState.value = PhoneSnapTrailsUiState.MissingRoutingData(request)
                deps.log(log.line("missing_data", deps.clock()))
                return
            }
            val vias = withContext(deps.compute) { phoneSnapViaIndices(locations) }
            val legs =
                if (online) routeLegsOnline(request, recorded, vias, log) else routeLegs(request, recorded, vias, log)
            val result = withContext(deps.compute) { phoneSnapResult(legs) }
            log.result = result
            if (result.snappedMeters <= 0.0 || result.points.size < 2) {
                mutableState.value = PhoneSnapTrailsUiState.Failed(R.string.snap_trails_failed)
                deps.log(log.line("no_trails", deps.clock()))
                return
            }
            val summary =
                withContext(deps.compute) {
                    buildPhoneRoutedRouteSelectionPreview(result.points, request.gpxSettings, request.activity.pacing())
                }
            val title = phoneSnappedRouteTitle(request.source.name, deps.text(R.string.snap_trails_route_name))
            mutableState.value = PhoneSnapTrailsUiState.Preview(request, title, recorded, result, summary)
            deps.log(log.line("ok", deps.clock()))
        } catch (cancelled: CancellationException) {
            deps.log(log.line("cancelled", deps.clock()))
            throw cancelled
        } catch (_: PhoneSnapNotRecordingException) {
            mutableState.value = PhoneSnapTrailsUiState.Failed(R.string.snap_trails_not_recording)
            deps.log(log.line("not_recording", deps.clock()))
        } catch (error: IOException) {
            fail(if (log.online) R.string.library_map_data_check_failed else R.string.snap_trails_failed, error, log)
        } catch (error: Exception) {
            fail(R.string.snap_trails_failed, error, log)
        }
    }

    private fun fail(
        @StringRes message: Int,
        error: Exception,
        log: PhoneSnapTrailsLog,
    ) {
        mutableState.value = PhoneSnapTrailsUiState.Failed(message)
        deps.log(log.line("failed error=${error.javaClass.simpleName}", deps.clock()))
    }

    /** One BRouter request per leg, in order; a leg BRouter cannot route is kept as recorded. */
    @Suppress("TooGenericExceptionCaught") // BRouter fails with varied exception types; the leg stays recorded.
    private suspend fun routeLegs(
        request: PhoneSnapTrailsRequest,
        recorded: List<TrailPoint>,
        vias: List<Int>,
        log: PhoneSnapTrailsLog,
    ): List<PhoneSnapLeg> {
        val options = phoneSnapRouteOptions(deps.routing.options(request.activity), request.activity)
        val pairs = vias.zipWithNext()
        log.legs = pairs.size
        return pairs.mapIndexed { index, (from, to) ->
            mutableState.value = PhoneSnapTrailsUiState.Routing(index, pairs.size)
            val leg = recorded.subList(from, to + 1)
            val started = deps.clock()
            val routed =
                try {
                    deps.routing.route(options.request(leg.first().location, leg.last().location))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
            log.routingMillis += deps.clock() - started
            PhoneSnapLeg(recorded = leg, routed = routed)
        }
    }

    /** The same legs from the hosted server, many in one request. */
    private suspend fun routeLegsOnline(
        request: PhoneSnapTrailsRequest,
        recorded: List<TrailPoint>,
        vias: List<Int>,
        log: PhoneSnapTrailsLog,
    ): List<PhoneSnapLeg> {
        val options = phoneSnapRouteOptions(deps.routing.options(request.activity), request.activity)
        val legs = vias.zipWithNext { from, to -> recorded.subList(from, to + 1) }
        log.legs = legs.size
        val started = deps.clock()
        val routed =
            phoneSnapOnlineLegs(
                vias = vias.map { recorded[it].location },
                recordedLegMeters = legs.map { leg -> leg.lengthMeters() },
                onDone = { done -> mutableState.value = PhoneSnapTrailsUiState.Routing(done, legs.size) },
            ) { stops ->
                log.requests++
                deps.routing.online.route(
                    options.request(stops.first(), stops.last(), stops.subList(1, stops.lastIndex)),
                )
            }
        log.routingMillis += deps.clock() - started
        return legs.zip(routed) { leg, line -> PhoneSnapLeg(recorded = leg, routed = line) }
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer {
                    PhoneSnapTrailsViewModel(phoneSnapTrailsDependencies(checkNotNull(this[APPLICATION_KEY])))
                }
            }
    }
}

/** What [PhoneSnapTrailsViewModel] reads or starts outside itself; tests pass stand-ins. */
internal class PhoneSnapTrailsDependencies(
    val files: PhoneSnapTrailsFiles,
    val routing: PhoneSnapTrailsRouting,
    val text: (Int) -> String,
    /** One `[PhoneSnap]` line for the debug capture. */
    val log: (String) -> Unit,
    /** Milliseconds, for durations only. */
    val clock: () -> Long,
    val compute: CoroutineDispatcher = Dispatchers.Default,
)

/** The files Snap to trails reads and writes. */
internal class PhoneSnapTrailsFiles(
    /** The recording's points, as its GPX holds them; throws [PhoneSnapNotRecordingException] for a planned route. */
    val loadRecording: suspend (PhoneSnapTrailsSource) -> List<TrailPoint>,
    /** True when a routing file the recording spans is not on the phone. */
    val routingFilesMissing: suspend (List<GeoPoint>) -> Boolean,
    /** Writes the new route into the Library, in the folder and with the activity given, and selects it. */
    val save: suspend (PhoneSnapTrailsSave) -> Unit,
)

/** How Snap to trails routes a leg. */
internal class PhoneSnapTrailsRouting(
    /** Routes one leg with the routing files on the phone. */
    val route: suspend (BRouterRouteRequest) -> List<TrailPoint>,
    /** Settings > GPX creation's choices for this activity. */
    val options: (PhoneLibraryActivity) -> PhoneRouteOptions,
    val online: PhoneSnapTrailsOnline,
)

/** Online routing, used only where a routing file is missing and only once the user turned it on. */
internal class PhoneSnapTrailsOnline(
    val isEnabled: () -> Boolean,
    val enable: () -> Unit,
    /** One request through every via-point of the request; throws when the server has no route or cannot be reached. */
    val route: suspend (BRouterRouteRequest) -> List<TrailPoint>,
)

private fun List<TrailPoint>.lengthMeters(): Double =
    zipWithNext { from, to ->
        haversineDistanceMeters(from.location, to.location)
    }.sum()

/** The activity's own routing style: a bike recording never routes with a hike style, nor the other way. */
internal fun phoneSnapRouteOptions(
    saved: PhoneRouteOptions,
    activity: PhoneLibraryActivity,
): PhoneRouteOptions {
    val isBikePreset = saved.preset in PHONE_BIKE_PRESETS
    return when {
        activity == PhoneLibraryActivity.BIKE && !isBikePreset ->
            saved.copy(preset = BRouterRoutePreset.BIKE_TOURING)
        activity == PhoneLibraryActivity.HIKE && isBikePreset ->
            saved.copy(preset = BRouterRoutePreset.BALANCED_HIKE)
        else -> saved
    }
}

private fun PhoneRouteOptions.request(
    origin: GeoPoint,
    destination: GeoPoint,
    via: List<GeoPoint> = emptyList(),
) = BRouterRouteRequest(
    origin = origin,
    destination = destination,
    viaPoints = via,
    preset = preset,
    useElevation = useElevation,
    allowFerries = allowFerries,
    customHikeParams = hike,
)

private val PHONE_BIKE_PRESETS =
    setOf(
        BRouterRoutePreset.BIKE_TOURING,
        BRouterRoutePreset.BIKE_ROAD,
        BRouterRoutePreset.BIKE_QUIET_ROAD,
        BRouterRoutePreset.BIKE_GRAVEL,
        BRouterRoutePreset.BIKE_MTB,
    )

/** Counts and durations for the one `[PhoneSnap]` summary line; never coordinates. */
private class PhoneSnapTrailsLog(
    private val startedAt: Long,
    private val activity: PhoneLibraryActivity,
) {
    var pointsIn = 0
    var legs = 0
    var routingMillis = 0L
    var online = false
    var requests = 0
    var result: PhoneSnapResult? = null

    fun line(
        outcome: String,
        now: Long,
    ): String {
        val counts = result?.let(::counts).orEmpty()
        val asked = if (online) "online_requests=$requests " else ""
        return "event=snap result=$outcome activity=${activity.name.lowercase()} points_in=$pointsIn legs=$legs " +
            asked + counts + "routing_ms=$routingMillis duration_ms=${now - startedAt}"
    }

    private fun counts(snapped: PhoneSnapResult): String =
        "snapped_legs=${snapped.count(PhoneSnapLegOutcome.SNAPPED)} " +
            "kept_far=${snapped.count(PhoneSnapLegOutcome.TOO_FAR)} " +
            "kept_long=${snapped.count(PhoneSnapLegOutcome.TOO_LONG)} " +
            "not_routed=${snapped.count(PhoneSnapLegOutcome.NOT_ROUTED)} " +
            "points_out=${snapped.points.size} snapped_pct=${snapped.snappedPercent} "
}
