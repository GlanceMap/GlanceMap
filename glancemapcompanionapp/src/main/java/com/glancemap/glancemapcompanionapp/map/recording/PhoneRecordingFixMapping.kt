package com.glancemap.glancemapcompanionapp.map.recording

import android.location.Location
import com.glancemap.glancemapcompanionapp.map.location.PhoneMapLocation
import com.glancemap.glancemapcompanionapp.map.location.bearingAccuracyOrNull
import com.glancemap.glancemapcompanionapp.map.location.speedAccuracyOrNull
import com.glancemap.glancemapcompanionapp.map.location.verticalAccuracyOrNull
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.recording.RecordingPoint
import com.glancemap.trailcore.recording.recordingAccuracyProvenance

/** The map fix the recording service publishes for one platform location; unusable optional values become null. */
internal fun phoneRecordingMapLocation(
    location: Location,
    elapsedMillis: Long,
): PhoneMapLocation =
    PhoneMapLocation(
        latitude = location.latitude,
        longitude = location.longitude,
        accuracyMeters = location.accuracy.takeIf { location.hasAccuracy() && it.isFinite() && it >= 0f },
        fixElapsedRealtimeMillis = elapsedMillis,
        altitudeMeters = location.altitude.takeIf { location.hasAltitude() && it.isFinite() },
        speedMetersPerSecond = location.speed.takeIf { location.hasSpeed() && it.isFinite() && it >= 0f },
        bearingDegrees = location.bearing.takeIf { location.hasBearing() && it.isFinite() },
        speedAccuracyMetersPerSecond =
            location.speedAccuracyOrNull()?.takeIf { it.isFinite() && it >= 0f },
        bearingAccuracyDegrees =
            location.bearingAccuracyOrNull()?.takeIf { it.isFinite() && it >= 0f },
    )

/** The point a fix would add before smoothing, elevation and the movement gate run. */
internal fun phoneRecordingPreliminaryPoint(
    location: Location,
    fix: PhoneMapLocation,
    timeMillis: Long,
    elapsedMillis: Long,
    receivedElapsedMillis: Long,
): RecordingPoint {
    val accuracyProvenance = recordingAccuracyProvenance(fix.accuracyMeters, watchGpsAccuracyFloorEligible = false)
    return RecordingPoint(
        location = GeoPoint(location.latitude, location.longitude),
        elevationMeters = fix.altitudeMeters,
        timeMillis = timeMillis,
        accuracyMeters = fix.accuracyMeters,
        speedMps = location.speed.takeIf { location.hasSpeed() && it.isFinite() && it >= 0f },
        effectiveAccuracyMeters = accuracyProvenance.effectiveAccuracyMeters,
        accuracyInterpretation = accuracyProvenance.interpretation,
        locationProvider = location.provider,
        locationSourceMode = "PHONE_FUSED",
        gpsVerticalAccuracyMeters =
            location.verticalAccuracyOrNull()?.takeIf { it.isFinite() && it >= 0f },
        gpsSpeedAccuracyMps =
            location.speedAccuracyOrNull()?.takeIf { it.isFinite() && it >= 0f },
        locationAgeMillis = (receivedElapsedMillis - elapsedMillis).takeIf { it >= 0L },
    )
}
