package com.glancemap.glancemapwearos.presentation.features.gpx

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.mapsforge.core.model.LatLong

/**
 * Long-press inspection of active tracks for [GpxViewModel]: point A, optional point B on the same
 * track, the delayed popup, the B-selection timeout and the A/AB popup state. Profiles and ETA come
 * from the ViewModel's caches.
 */
internal class GpxTrackInspection(
    private val scope: CoroutineScope,
    private val activeTracks: () -> List<GpxTrackDetails>,
    private val cachedProfile: (trackId: String) -> TrackProfile?,
    private val etaProjectionFor: (trackId: String, profile: TrackProfile) -> GpxEtaProjection?,
) {
    private val _inspectionUiState = MutableStateFlow<GpxInspectionUiState?>(null)
    val uiState: StateFlow<GpxInspectionUiState?> = _inspectionUiState.asStateFlow()

    private val _selectedPointA = MutableStateFlow<LatLong?>(null)
    val selectedPointA: StateFlow<LatLong?> = _selectedPointA.asStateFlow()

    private val _selectedPointB = MutableStateFlow<LatLong?>(null)
    val selectedPointB: StateFlow<LatLong?> = _selectedPointB.asStateFlow()

    private val _selectingPointB = MutableStateFlow(false)
    val selectingPointB: StateFlow<Boolean> = _selectingPointB.asStateFlow()

    private var aPos: TrackPosition? = null
    private var bPos: TrackPosition? = null
    private var selectingB: Boolean = false
    private var selectBTimeoutJob: Job? = null

    // ✅ Delay popup so user sees the yellow dot first
    private var popupDelayJob: Job? = null
    private val popupDelayMs = 1_000L

    // Require press to be close to route
    private val pressThresholdMeters = 30.0

    val inspectedTrackId: String?
        get() = aPos?.trackId

    /** Re-publishes the open A or AB popup, for example after the ETA settings changed. */
    fun refreshOpenPopup() {
        val a = aPos ?: return
        val b = bPos
        if (b != null && b.trackId == a.trackId) {
            publishAB(a.trackId, a, b)
        } else {
            publishA(a.trackId, a)
        }
    }

    suspend fun inspectMapLongPress(press: LatLong): Boolean =
        withContext(Dispatchers.Default) {
            val tracks = activeTracks()
            if (tracks.isEmpty()) return@withContext false

            val allowedTrackId = if (selectingB) aPos?.trackId else null

            val found =
                findClosestTrackPosition(
                    press = press,
                    tracks = tracks,
                    profileProvider = { id -> cachedProfile(id) },
                    allowedTrackId = allowedTrackId,
                ) ?: return@withContext false

            val pos = found.pos
            val snapped = found.snapped
            val distToLineMeters = found.distanceToLineMeters

            if (distToLineMeters > pressThresholdMeters) return@withContext false

            // Cancel any pending delayed popup (A or AB)
            popupDelayJob?.cancel()

            if (!selectingB) {
                aPos = pos
                bPos = null
                selectingB = false
                _selectingPointB.value = false
                selectBTimeoutJob?.cancel()

                _selectedPointB.value = null
                _selectedPointA.value = snapped

                popupDelayJob =
                    scope.launch(Dispatchers.Default) {
                        delay(popupDelayMs)
                        publishA(pos.trackId, pos)
                    }
            } else {
                val a = aPos ?: return@withContext false
                selectingB = false
                _selectingPointB.value = false
                selectBTimeoutJob?.cancel()
                bPos = pos

                _selectedPointB.value = snapped

                popupDelayJob =
                    scope.launch(Dispatchers.Default) {
                        delay(popupDelayMs)
                        publishAB(a.trackId, a, pos)
                    }
            }
            true
        }

    fun startSelectingB() {
        val a = aPos ?: return
        selectingB = true
        _selectingPointB.value = true
        bPos = null

        // Hide popup for B selection
        _inspectionUiState.value = null

        // Keep A visible; clear B while selecting
        _selectedPointB.value = null

        // Cancel any pending popup (A delayed)
        popupDelayJob?.cancel()

        selectBTimeoutJob?.cancel()
        selectBTimeoutJob =
            scope.launch {
                delay(15_000L)
                if (selectingB && aPos == a) {
                    selectingB = false
                    _selectingPointB.value = false
                    publishA(a.trackId, a)
                }
            }
    }

    fun cancelSelectingB() {
        val a = aPos ?: return
        selectingB = false
        _selectingPointB.value = false
        bPos = null
        selectBTimeoutJob?.cancel()
        popupDelayJob?.cancel()
        _selectedPointB.value = null
        publishA(a.trackId, a)
    }

    fun dismiss() {
        selectingB = false
        _selectingPointB.value = false
        aPos = null
        bPos = null
        selectBTimeoutJob?.cancel()
        popupDelayJob?.cancel()

        _inspectionUiState.value = null
        _selectedPointA.value = null
        _selectedPointB.value = null
    }

    private fun publishA(
        trackId: String,
        pos: TrackPosition,
    ) {
        val profile = cachedProfile(trackId) ?: return
        val title = activeTracks().firstOrNull { it.id == trackId }?.title
        val etaProjection = etaProjectionFor(trackId, profile)

        _inspectionUiState.value =
            buildInspectionAUiState(
                trackTitle = title,
                profile = profile,
                pos = pos,
                etaProjection = etaProjection,
            )
    }

    private fun publishAB(
        trackId: String,
        a: TrackPosition,
        b: TrackPosition,
    ) {
        if (a.trackId != b.trackId) return
        val profile = cachedProfile(trackId) ?: return
        val title = activeTracks().firstOrNull { it.id == trackId }?.title
        val etaProjection = etaProjectionFor(trackId, profile)

        _inspectionUiState.value =
            buildInspectionABUiState(
                trackTitle = title,
                profile = profile,
                a = a,
                b = b,
                etaProjection = etaProjection,
            )
    }
}
