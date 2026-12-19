package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.trailcore.geo.GeoPoint

internal data class PhoneHikeCheckpointDraft(
    val position: PhoneHikePosition,
    val name: String,
    val placeId: String,
    val location: GeoPoint,
    val checkpointId: String? = null,
    val stopMinutes: Int = 0,
    /** A break is a timed stop at the cursor; it is saved as a checkpoint with a stop. */
    val isBreak: Boolean = false,
)

/**
 * A close waiting for confirmation because phone guidance follows the Active activity; a null [routeId] closes all
 * tabs.
 */
internal data class PhoneHikePendingClose(
    val routeId: String?,
)

/**
 * Making [routeId] the Active activity waits for "Stop phone guidance?" because guidance follows another route;
 * [startGuidance] starts phone guidance on it once the old session has stopped.
 */
internal data class PhoneHikePendingActive(
    val routeId: String,
    val startGuidance: Boolean = false,
)

/** The state [PhoneHikeViewModel] exposes to the Hike panel and the map. */
internal data class PhoneHikeUiState(
    val data: PhoneHikeWorkspaceData = PhoneHikeWorkspaceData(),
    val model: PhoneHikeRouteModel? = null,
    val ready: Boolean = false,
    val loading: Boolean = true,
    val weatherLoading: Boolean = false,
    val weather: List<PhoneHikeWeatherSample> = emptyList(),
    val message: Int? = null,
    val pendingActive: PhoneHikePendingActive? = null,
    /** After a confirmed switch: phone guidance starts on this route once the old session has stopped. */
    val guidanceStartRequest: String? = null,
    val pendingClose: PhoneHikePendingClose? = null,
    val checkpointDraft: PhoneHikeCheckpointDraft? = null,
    val pickingCheckpoint: Boolean = false,
    /** A short notice the map shows on top while picking, such as a tap too far from the GPX. */
    val mapNotice: Int? = null,
    val currentPosition: PhoneHikePosition? = null,
    val cursorPlannedSeconds: Double? = null,
    val currentFixElapsedMillis: Long? = null,
    /** The map's expected GPS interval; a fix is fresh by the map marker's rule for it. */
    val currentExpectedIntervalMillis: Long = PHONE_HIKE_DEFAULT_GPS_INTERVAL_MILLIS,
    /** A one-shot camera move asked for by a user action; the map consumes it by token. */
    val cameraRequest: PhoneHikeCameraRequest? = null,
    val revealOnMap: Boolean = false,
) {
    val routeTitles: Map<String, String> get() = data.routeTitles
    val plan: PhoneHikePlan? get() = data.selectedPlan
    val cursor: PhoneHikePosition? get() = plan?.let { model?.position(it.cursorSegmentIndex, it.cursorFraction) }
}

/** The map's own fallback when it knows no GPS interval yet. */
internal const val PHONE_HIKE_DEFAULT_GPS_INTERVAL_MILLIS = 10_000L
