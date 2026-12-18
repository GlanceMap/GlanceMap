package com.glancemap.glancemapwearos.presentation.features.maps

import com.glancemap.glancemapwearos.presentation.features.gpx.GpxTrackDetails
import org.mapsforge.core.model.LatLong

private data class OfflineViewportSnapshot(
    val contextKey: String,
    val center: LatLong,
    val zoomLevel: Int,
)

internal fun buildOfflineStartCenterContextKey(
    selectedMapPath: String?,
    activeGpxDetails: List<GpxTrackDetails>,
): String {
    val normalizedMapPath = selectedMapPath?.trim().orEmpty()
    val gpxIds =
        activeGpxDetails
            .asSequence()
            .map { it.id }
            .sorted()
            .joinToString(separator = "|")

    return when {
        normalizedMapPath.isEmpty() -> "gpx=$gpxIds"
        gpxIds.isEmpty() -> "map=$normalizedMapPath"
        else -> "map=$normalizedMapPath;gpx=$gpxIds"
    }
}

internal fun shouldForceOfflineStartCenterForContext(
    contextKey: String,
    hasActiveGpx: Boolean,
    appliedContextKey: String?,
    forcedContextKey: String?,
    savedViewportContextKey: String?,
): Boolean =
    when {
        savedViewportContextKey == contextKey -> false
        forcedContextKey == contextKey -> true
        else -> hasActiveGpx && appliedContextKey != contextKey
    }

/**
 * Remembers, for each map + active-GPX combination, whether the offline start center was applied, whether
 * it must be forced (a new map or track was chosen) and the last viewport to restore. Owned by
 * [MapViewModel] so it survives leaving and re-entering the map screen.
 */
internal class OfflineStartCenterTracker {
    private var offlineStartCenterContextKey: String? = null
    private var offlineStartCenterApplied: Boolean = false
    private var offlineViewportSnapshot: OfflineViewportSnapshot? = null
    private var lastObservedSelectedMapPath: String? = null
    private var forcedOfflineStartCenterContextKey: String? = null

    val savedCenter: LatLong?
        get() = offlineViewportSnapshot?.center

    fun shouldApply(
        selectedMapPath: String?,
        activeGpxDetails: List<GpxTrackDetails>,
    ): Boolean {
        val contextKey = buildOfflineStartCenterContextKey(selectedMapPath, activeGpxDetails)
        if (offlineStartCenterContextKey != contextKey) {
            offlineStartCenterContextKey = contextKey
            offlineStartCenterApplied = false
            if (activeGpxDetails.isNotEmpty()) {
                forcedOfflineStartCenterContextKey = contextKey
            }
        }
        return !offlineStartCenterApplied
    }

    fun markHandled(
        selectedMapPath: String?,
        activeGpxDetails: List<GpxTrackDetails>,
    ) {
        offlineStartCenterContextKey =
            buildOfflineStartCenterContextKey(selectedMapPath, activeGpxDetails)
        offlineStartCenterApplied = true
    }

    fun resetTracking() {
        offlineStartCenterContextKey = null
        offlineStartCenterApplied = false
    }

    fun clearViewportMemory() {
        offlineViewportSnapshot = null
        forcedOfflineStartCenterContextKey = null
        resetTracking()
    }

    fun shouldForce(
        selectedMapPath: String?,
        activeGpxDetails: List<GpxTrackDetails>,
    ): Boolean {
        val contextKey = buildOfflineStartCenterContextKey(selectedMapPath, activeGpxDetails)
        return shouldForceOfflineStartCenterForContext(
            contextKey = contextKey,
            hasActiveGpx = activeGpxDetails.isNotEmpty(),
            appliedContextKey = offlineStartCenterContextKey,
            forcedContextKey = forcedOfflineStartCenterContextKey,
            savedViewportContextKey = offlineViewportSnapshot?.contextKey,
        )
    }

    fun consumeForced(
        selectedMapPath: String?,
        activeGpxDetails: List<GpxTrackDetails>,
    ) {
        val contextKey = buildOfflineStartCenterContextKey(selectedMapPath, activeGpxDetails)
        if (forcedOfflineStartCenterContextKey == contextKey) {
            forcedOfflineStartCenterContextKey = null
        }
    }

    fun saveViewport(
        selectedMapPath: String?,
        activeGpxDetails: List<GpxTrackDetails>,
        center: LatLong?,
        zoomLevel: Int,
    ) {
        val canSave = offlineStartCenterApplied && center?.hasFiniteCoordinates() == true
        if (canSave) {
            offlineViewportSnapshot =
                OfflineViewportSnapshot(
                    contextKey = buildOfflineStartCenterContextKey(selectedMapPath, activeGpxDetails),
                    center = checkNotNull(center),
                    zoomLevel = zoomLevel,
                )
        }
    }

    fun restoreViewport(
        selectedMapPath: String?,
        activeGpxDetails: List<GpxTrackDetails>,
    ): Pair<LatLong, Int>? {
        val snapshot = offlineViewportSnapshot
        val contextKey = buildOfflineStartCenterContextKey(selectedMapPath, activeGpxDetails)
        return if (
            snapshot != null &&
            snapshot.contextKey == contextKey
        ) {
            snapshot.center to snapshot.zoomLevel
        } else {
            null
        }
    }

    fun onSelectedMapPathChanged(newPath: String?) {
        val normalizedPath = newPath?.trim()?.takeIf { it.isNotEmpty() }
        if (lastObservedSelectedMapPath == normalizedPath) return

        val hadMeaningfulMapSelection =
            lastObservedSelectedMapPath != null || normalizedPath != null
        lastObservedSelectedMapPath = normalizedPath

        if (hadMeaningfulMapSelection) {
            resetTracking()
        }
        forcedOfflineStartCenterContextKey = normalizedPath?.let { "map=$it" }
    }

    private fun LatLong.hasFiniteCoordinates(): Boolean = latitude.isFinite() && longitude.isFinite()
}
