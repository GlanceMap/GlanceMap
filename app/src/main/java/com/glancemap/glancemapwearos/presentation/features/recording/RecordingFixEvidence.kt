package com.glancemap.glancemapwearos.presentation.features.recording

import android.location.Location
import com.glancemap.glancemapwearos.core.service.location.model.gnssSatellitesUsed

/** Point-spacing accuracy of a new fix with this provenance; see the shared rule. */
internal fun RecordingAccuracyProvenance.spacingAccuracyMeters(location: Location): Float? =
    resolveRecordingSpacingAccuracyMeters(
        filterAccuracyMeters = effectiveAccuracyMeters,
        accuracyInterpretation = interpretation,
        satellitesUsed = location.gnssSatellitesUsed(),
    )

/** Point-spacing accuracy of the last saved point, from the evidence stored with it. */
internal fun RecordedTracePoint?.spacingAccuracyMeters(filterAccuracyMeters: Float?): Float? =
    resolveRecordingSpacingAccuracyMeters(
        filterAccuracyMeters = filterAccuracyMeters,
        accuracyInterpretation = this?.accuracyInterpretation,
        satellitesUsed = this?.locationQuality?.gnssSatellitesUsed,
    )

internal fun Location.validSpeedAccuracyMps(): Float? {
    if (!hasSpeedAccuracy()) return null
    return speedAccuracyMetersPerSecond.takeIf { it.isFinite() && it >= 0f }
}
