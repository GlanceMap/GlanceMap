package com.glancemap.glancemapcompanionapp.map.routeanalysis

import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettings
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PhoneMapRouteAnalysisActions(
    val phase: () -> PhoneMapRouteAnalysisSelectionPhase,
    val analysis: () -> PhoneMapRouteAnalysis?,
    val trackRevision: () -> PhoneMapRouteAnalysisTrackRevision?,
    val items: () -> List<PhoneMapGpxItem>,
    val settings: () -> PhoneMapGpxSettings,
    val generalSettings: () -> PhoneGeneralSettings,
    val clear: () -> Unit,
    val invalidate: () -> Unit,
    val cancelJob: () -> Unit,
    val requestState: () -> PhoneMapRouteAnalysisRequestState,
    val setRequestState: (PhoneMapRouteAnalysisRequestState) -> Unit,
    val pendingRequest: () -> PhoneMapRouteAnalysisRequest?,
    val setPendingRequest: (PhoneMapRouteAnalysisRequest?) -> Unit,
    val setJob: (Job?) -> Unit,
    val publishIfCurrent: (
        PhoneMapRouteAnalysisRequest,
        PhoneMapRouteAnalysisRequestResult,
        PhoneMapRouteAnalysisSelectionPhase,
    ) -> Boolean,
)

internal fun startPhoneMapRouteAnalysis(
    scope: CoroutineScope,
    point: PhoneMapCoordinate,
    actions: PhoneMapRouteAnalysisActions,
) {
    val phase = actions.phase()
    val currentAnalysis = actions.analysis()
    val currentTrackRevision = actions.trackRevision()
    val candidates = phoneMapRouteAnalysisCandidates(phase, currentAnalysis, currentTrackRevision, actions.items())
    if (candidates.isEmpty()) {
        if (phase == PhoneMapRouteAnalysisSelectionPhase.POINT_B) actions.clear() else actions.invalidate()
        return
    }
    actions.cancelJob()
    val settingsSnapshot = actions.settings()
    val generalSettingsSnapshot = actions.generalSettings()
    val (requestState, request) =
        actions.requestState().begin(
            PhoneMapRouteAnalysisRequestInput(
                phase = phase,
                press = point,
                candidateItems = candidates,
                currentAnalysis = currentAnalysis,
                currentTrackRevision = currentTrackRevision,
                settings = settingsSnapshot,
                generalSettings = generalSettingsSnapshot,
            ),
        )
    actions.setRequestState(requestState)
    actions.setPendingRequest(request)
    val startedAtNanos = System.nanoTime()
    PhoneDebugCapture.log(
        "PhoneMapFeature",
        phoneMapRouteAnalysisDiagnosticLine(
            PhoneMapRouteAnalysisDiagnosticOutcome.STARTED,
            request,
            durationMillis = 0L,
        ),
    )
    val job = launchPhoneMapRouteAnalysis(scope, request, phase, startedAtNanos, actions)
    actions.setJob(job)
}

private fun launchPhoneMapRouteAnalysis(
    scope: CoroutineScope,
    request: PhoneMapRouteAnalysisRequest,
    phase: PhoneMapRouteAnalysisSelectionPhase,
    startedAtNanos: Long,
    actions: PhoneMapRouteAnalysisActions,
): Job =
    scope.launch {
        try {
            runPhoneMapRouteAnalysisRequest(
                request = request,
                startedAtNanos = startedAtNanos,
                isStale = { actions.requestState().generation != request.generation },
            ) { result -> actions.publishIfCurrent(request, result, phase) }
        } finally {
            if (actions.pendingRequest() === request) {
                actions.setPendingRequest(null)
                actions.setJob(null)
            }
        }
    }

private const val ROUTE_ANALYSIS_DIAGNOSTICS_TAG = "PhoneMapFeature"
private const val NANOS_PER_MILLISECOND = 1_000_000L

internal suspend fun runPhoneMapRouteAnalysisRequest(
    request: PhoneMapRouteAnalysisRequest,
    startedAtNanos: Long,
    isStale: () -> Boolean,
    publishIfCurrent: (PhoneMapRouteAnalysisRequestResult) -> Boolean,
) {
    val result =
        runCatching {
            withContext(Dispatchers.Default) { computePhoneMapRouteAnalysisRequest(request) }
        }.getOrElse { failure ->
            val outcome =
                if (failure is CancellationException) {
                    PhoneMapRouteAnalysisDiagnosticOutcome.CANCELLED
                } else {
                    PhoneMapRouteAnalysisDiagnosticOutcome.FAILED
                }
            PhoneDebugCapture.log(
                ROUTE_ANALYSIS_DIAGNOSTICS_TAG,
                phoneMapRouteAnalysisDiagnosticLine(
                    outcome,
                    request,
                    (System.nanoTime() - startedAtNanos) / NANOS_PER_MILLISECOND,
                    stale = isStale(),
                ) +
                    if (outcome == PhoneMapRouteAnalysisDiagnosticOutcome.FAILED) {
                        " category=analysis_error"
                    } else {
                        ""
                    },
            )
            throw failure
        }
    val canPublish = if (result != null) publishIfCurrent(result) else false
    val outcome = phoneMapRouteAnalysisDiagnosticOutcome(result, canPublish)
    PhoneDebugCapture.log(
        ROUTE_ANALYSIS_DIAGNOSTICS_TAG,
        phoneMapRouteAnalysisDiagnosticLine(
            outcome,
            request,
            (System.nanoTime() - startedAtNanos) / NANOS_PER_MILLISECOND,
        ),
    )
}

internal fun isPhoneMapRouteAnalysisAvailable(
    inspectionEnabled: Boolean,
    gpxTracksVisible: Boolean,
    routeToolsOpen: Boolean,
    poiCreationActive: Boolean,
    poiCreationPointSet: Boolean,
): Boolean =
    listOf(
        inspectionEnabled,
        gpxTracksVisible,
        !routeToolsOpen,
        !poiCreationActive,
        !poiCreationPointSet,
    ).all { condition -> condition }

internal fun phoneMapRouteAnalysisCandidates(
    phase: PhoneMapRouteAnalysisSelectionPhase,
    currentAnalysis: PhoneMapRouteAnalysis?,
    currentTrackRevision: PhoneMapRouteAnalysisTrackRevision?,
    items: List<PhoneMapGpxItem>,
): List<PhoneMapGpxItem> {
    val enabledItems = items.filter(PhoneMapGpxItem::enabled)
    return if (phase == PhoneMapRouteAnalysisSelectionPhase.POINT_B) {
        enabledItems.filter { item ->
            item.id == currentAnalysis?.trackId &&
                currentTrackRevision?.isAvailableIn(listOf(item), gpxTracksVisible = true) == true
        }
    } else {
        enabledItems
    }
}
