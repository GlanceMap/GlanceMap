package com.glancemap.glancemapcompanionapp.map.routeanalysis

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import kotlinx.coroutines.Job

internal data class PhoneMapRouteAnalysisEnvironment(
    val items: () -> List<PhoneMapGpxItem>,
    val settings: () -> PhoneMapGpxSettings,
    val generalSettings: () -> PhoneGeneralSettings,
    val available: () -> Boolean,
    val gpxTracksVisible: () -> Boolean,
    val onPointASelected: () -> Unit,
)

internal data class PhoneMapRouteRestoreEnvironment(
    val sourcesReady: Boolean,
    val items: () -> List<PhoneMapGpxItem>,
    val latestItems: () -> List<PhoneMapGpxItem>,
    val settings: () -> PhoneMapGpxSettings,
    val generalSettings: () -> PhoneGeneralSettings,
    val gpxTracksVisible: () -> Boolean,
    val tracksStillCurrent: (List<PhoneMapGpxItem>) -> Boolean,
    val restore: suspend (
        PhoneMapRouteAnalysisSavedSelection,
        List<PhoneMapGpxItem>,
        PhoneMapGpxSettings,
        PhoneGeneralSettings,
    ) -> PhoneMapRouteAnalysisRequestResult?,
)

/** What the route analyser card can do: close, start point B selection or drop point B. */
internal data class PhoneMapRouteAnalysisCardActions(
    val onDismiss: () -> Unit,
    val onSelectPointB: () -> Unit,
    val onRemovePointB: () -> Unit,
)

internal data class PhoneMapRouteAnalysisSlots(
    val saved: MutableState<PhoneMapRouteAnalysisSavedSelection?>,
    val analysis: MutableState<PhoneMapRouteAnalysis?>,
    val selectingPointB: MutableState<Boolean>,
    val trackRevision: MutableState<PhoneMapRouteAnalysisTrackRevision?>,
    val requests: MutableState<PhoneMapRouteAnalysisRequestState>,
    val pending: MutableState<PhoneMapRouteAnalysisRequest?>,
    val job: MutableState<Job?>,
)

internal class PhoneMapRouteAnalysisState(
    val slots: PhoneMapRouteAnalysisSlots,
) {
    fun hasSelection(): Boolean =
        slots.analysis.value != null ||
            slots.saved.value != null ||
            slots.job.value != null ||
            slots.selectingPointB.value

    private val saved = slots.saved
    private val analysis = slots.analysis
    private val selectingPointB = slots.selectingPointB
    private val trackRevision = slots.trackRevision
    private val requests = slots.requests
    private val pending = slots.pending
    private val job = slots.job

    fun cancelJob() {
        job.value?.cancel()
        job.value = null
        pending.value = null
    }

    fun invalidate() {
        cancelJob()
        requests.value = requests.value.invalidate()
    }

    fun clear() {
        invalidate()
        analysis.value = null
        saved.value = null
        trackRevision.value = null
        selectingPointB.value = false
    }

    fun validatePending(
        currentItems: List<PhoneMapGpxItem>,
        available: Boolean,
        inspectionEnabled: () -> Boolean,
        gpxTracksVisible: () -> Boolean,
    ) {
        val pendingRequest = pending.value
        if (pendingRequest != null && (!available || !pendingRequest.hasSameCandidateTracks(currentItems))) {
            invalidate()
        }
        if (
            analysis.value != null &&
            (!inspectionEnabled() || trackRevision.value?.isAvailableIn(currentItems, gpxTracksVisible()) != true)
        ) {
            clear()
        }
    }

    suspend fun restoreIfReady(environment: PhoneMapRouteRestoreEnvironment) {
        val selection = saved.value
        when {
            selection == null -> Unit
            !environment.settings().inspectionEnabled || !environment.gpxTracksVisible() -> clear()
            !environment.sourcesReady || analysis.value != null || pending.value != null -> Unit
            else -> restoreSelection(selection, environment)
        }
    }

    private suspend fun restoreSelection(
        selection: PhoneMapRouteAnalysisSavedSelection,
        environment: PhoneMapRouteRestoreEnvironment,
    ) {
        val generation = requests.value.generation
        val itemsSnapshot = environment.items()
        val settingsSnapshot = environment.settings()
        val generalSettingsSnapshot = environment.generalSettings()
        val restored = environment.restore(selection, itemsSnapshot, settingsSnapshot, generalSettingsSnapshot)
        val settingsStillCurrent =
            settingsSnapshot == environment.settings() && generalSettingsSnapshot == environment.generalSettings()
        val tracksStillCurrent = environment.tracksStillCurrent(itemsSnapshot)
        if (
            phoneMapRouteAnalysisRestoreIsCurrent(selection, saved.value, generation, requests.value) &&
            settingsStillCurrent &&
            tracksStillCurrent
        ) {
            if (restored == null) {
                clear()
            } else if (
                restored.trackRevision.isAvailableIn(environment.latestItems(), environment.gpxTracksVisible())
            ) {
                analysis.value = restored.analysis
                trackRevision.value = restored.trackRevision
            }
        }
    }

    fun actions(environment: PhoneMapRouteAnalysisEnvironment): PhoneMapRouteAnalysisActions =
        PhoneMapRouteAnalysisActions(
            phase = ::phase,
            analysis = { analysis.value },
            trackRevision = { trackRevision.value },
            items = environment.items,
            settings = environment.settings,
            generalSettings = environment.generalSettings,
            clear = ::clear,
            invalidate = ::invalidate,
            cancelJob = ::cancelJob,
            requestState = { requests.value },
            setRequestState = { requests.value = it },
            pendingRequest = { pending.value },
            setPendingRequest = { pending.value = it },
            setJob = { job.value = it },
            publishIfCurrent = { request, result, phase -> publishIfCurrent(request, result, phase, environment) },
        )

    private fun phase(): PhoneMapRouteAnalysisSelectionPhase =
        if (selectingPointB.value) {
            PhoneMapRouteAnalysisSelectionPhase.POINT_B
        } else {
            PhoneMapRouteAnalysisSelectionPhase.POINT_A
        }

    private fun publishIfCurrent(
        request: PhoneMapRouteAnalysisRequest,
        result: PhoneMapRouteAnalysisRequestResult,
        phase: PhoneMapRouteAnalysisSelectionPhase,
        environment: PhoneMapRouteAnalysisEnvironment,
    ): Boolean {
        val currentItems = environment.items()
        val available = environment.available()
        val canPublish =
            requests.value.canPublish(
                request = request,
                result = result,
                current =
                    PhoneMapRouteAnalysisRequestCurrentState(
                        phase = phase(),
                        analysis = analysis.value,
                        trackRevision = trackRevision.value,
                        items = currentItems,
                        routeAnalysisAvailable = available,
                        gpxTracksVisible = environment.gpxTracksVisible(),
                        settings = environment.settings(),
                        generalSettings = environment.generalSettings(),
                    ),
            )
        if (canPublish) {
            if (phase == PhoneMapRouteAnalysisSelectionPhase.POINT_A) environment.onPointASelected()
            analysis.value = result.analysis
            saved.value = result.savedSelection()
            trackRevision.value = result.trackRevision
            selectingPointB.value = false
        }
        return canPublish
    }
}

@Composable
internal fun rememberPhoneMapRouteAnalysisState(): PhoneMapRouteAnalysisState {
    val saved =
        rememberSaveable(stateSaver = phoneMapRouteAnalysisSelectionSaver) {
            mutableStateOf<PhoneMapRouteAnalysisSavedSelection?>(null)
        }
    val analysis = remember { mutableStateOf<PhoneMapRouteAnalysis?>(null) }
    val selectingPointB = rememberSaveable { mutableStateOf(false) }
    val trackRevision = remember { mutableStateOf<PhoneMapRouteAnalysisTrackRevision?>(null) }
    val requests = remember { mutableStateOf(PhoneMapRouteAnalysisRequestState()) }
    val pending = remember { mutableStateOf<PhoneMapRouteAnalysisRequest?>(null) }
    val job = remember { mutableStateOf<Job?>(null) }
    return remember {
        PhoneMapRouteAnalysisState(
            PhoneMapRouteAnalysisSlots(saved, analysis, selectingPointB, trackRevision, requests, pending, job),
        )
    }
}
