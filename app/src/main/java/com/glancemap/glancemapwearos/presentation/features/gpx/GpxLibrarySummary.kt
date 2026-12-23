package com.glancemap.glancemapwearos.presentation.features.gpx

import com.glancemap.glancemapwearos.core.gpx.GpxElevationFilterConfig
import com.glancemap.glancemapwearos.core.service.diagnostics.DebugTelemetry
import java.io.File

// List summaries remain useful after the much larger profiles and ETA projections are evicted.
internal data class GpxLibrarySummary(
    val sig: FileSig,
    val elevationFilterConfig: GpxElevationFilterConfig,
    val etaModelConfig: GpxEtaModelConfig,
    val fileState: GpxFileState,
    // DEM-derived elevations can change without the GPX file changing.
    val requiresDemRecovery: Boolean,
)

internal suspend fun GpxLibrarySummary?.loadOrReuseGpxFileState(
    sig: FileSig,
    elevationFilterConfig: GpxElevationFilterConfig,
    etaModelConfig: GpxEtaModelConfig,
    isActive: Boolean,
    load: suspend () -> GpxFileState,
): GpxFileState {
    val cached =
        this?.takeIf { summary ->
            summary.sig == sig &&
                summary.elevationFilterConfig == elevationFilterConfig &&
                summary.etaModelConfig == etaModelConfig &&
                !summary.requiresDemRecovery
        }
    return if (cached == null) {
        load()
    } else {
        val state = cached.fileState
        if (state.isActive == isActive) state else state.copy(isActive = isActive)
    }
}

/** Keeps a GPX that could not be loaded in the list, so it can still be seen and deleted. */
internal fun unreadableGpxFileState(
    file: File,
    isActive: Boolean,
): GpxFileState =
    GpxFileState(
        name = normalizeUserFacingGpxText(file.nameWithoutExtension) ?: file.nameWithoutExtension,
        path = file.absolutePath,
        title = null,
        distance = 0.0,
        elevationGain = 0.0,
        estimatedDurationSec = null,
        isActive = isActive,
        isActivity = file.name.startsWith("Recording-", ignoreCase = true),
    )

/** Names neither the file nor its content: only which step failed and how. */
internal fun logGpxFileFailure(
    step: String,
    error: Throwable,
) = DebugTelemetry.log(
    "GpxViewModel",
    "event=gpx_file_failed step=$step error=${error.javaClass.simpleName}",
)
