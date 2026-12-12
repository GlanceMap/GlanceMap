package com.glancemap.glancemapcompanionapp.map.compass

import android.hardware.SensorManager

internal enum class PhoneCompassPipeline {
    NONE,
    GOOGLE_FUSED,
    ROTATION_VECTOR,
    HEADING_SENSOR,
    MAG_ACCEL_FALLBACK,

    ;

    val label: String
        get() =
            when (this) {
                NONE -> "Unavailable"
                GOOGLE_FUSED -> "Google Fused"
                ROTATION_VECTOR -> "Rotation vector"
                HEADING_SENSOR -> "Heading sensor"
                MAG_ACCEL_FALLBACK -> "Magnetometer + accelerometer"
            }
}

internal data class PhoneCompassState(
    val headingDegrees: Float? = null,
    val isRenderable: Boolean = false,
    val sensorAvailable: Boolean = false,
    val accuracy: Int = SensorManager.SENSOR_STATUS_UNRELIABLE,
    val pipeline: PhoneCompassPipeline = PhoneCompassPipeline.NONE,
    val providerMode: PhoneCompassProviderMode = PhoneCompassProviderMode.GOOGLE_FUSED,
    val hasSample: Boolean = false,
    val sampleElapsedRealtimeMillis: Long? = null,
    val calibrationRecommended: Boolean = false,
    val magneticInterference: Boolean = false,
)

internal fun resolvePhoneCompassPipeline(
    hasRotationVector: Boolean,
    hasHeadingSensor: Boolean,
    hasMagAccelerometerFallback: Boolean,
): PhoneCompassPipeline =
    when {
        hasRotationVector -> PhoneCompassPipeline.ROTATION_VECTOR
        hasHeadingSensor -> PhoneCompassPipeline.HEADING_SENSOR
        hasMagAccelerometerFallback -> PhoneCompassPipeline.MAG_ACCEL_FALLBACK
        else -> PhoneCompassPipeline.NONE
    }

internal fun resolvePhoneCompassPipeline(
    mode: PhoneCompassHeadingSourceMode,
    hasRotationVector: Boolean,
    hasHeadingSensor: Boolean,
    hasMagAccelerometerFallback: Boolean,
): PhoneCompassPipeline =
    when (mode) {
        PhoneCompassHeadingSourceMode.AUTO ->
            resolvePhoneCompassPipeline(
                hasRotationVector = hasRotationVector,
                hasHeadingSensor = hasHeadingSensor,
                hasMagAccelerometerFallback = hasMagAccelerometerFallback,
            )
        PhoneCompassHeadingSourceMode.TYPE_HEADING ->
            if (hasHeadingSensor) PhoneCompassPipeline.HEADING_SENSOR else PhoneCompassPipeline.NONE
        PhoneCompassHeadingSourceMode.ROTATION_VECTOR ->
            if (hasRotationVector) PhoneCompassPipeline.ROTATION_VECTOR else PhoneCompassPipeline.NONE
        PhoneCompassHeadingSourceMode.MAGNETOMETER ->
            if (hasMagAccelerometerFallback) PhoneCompassPipeline.MAG_ACCEL_FALLBACK else PhoneCompassPipeline.NONE
    }

@Suppress("LongParameterList") // Explicit fields keep diagnostics and test fixtures readable.
internal fun phoneCompassStateForSample(
    pipeline: PhoneCompassPipeline,
    headingDegrees: Float?,
    accuracy: Int,
    providerMode: PhoneCompassProviderMode = PhoneCompassProviderMode.SENSOR_MANAGER,
    hasSample: Boolean = headingDegrees != null,
    sampleElapsedRealtimeMillis: Long? = null,
    calibrationRecommended: Boolean = false,
    magneticInterference: Boolean = false,
): PhoneCompassState {
    val available = pipeline != PhoneCompassPipeline.NONE
    val effectiveAccuracy =
        phoneCompassEffectiveAccuracy(
            pipeline = pipeline,
            accuracy = accuracy,
            hasSample = hasSample,
        )
    val normalizedHeading =
        headingDegrees
            ?.takeIf { available && it.isFinite() }
            ?.let(::normalizePhoneHeadingDegrees)
    return PhoneCompassState(
        headingDegrees = normalizedHeading,
        isRenderable =
            available &&
                normalizedHeading != null &&
                effectiveAccuracy != SensorManager.SENSOR_STATUS_UNRELIABLE,
        sensorAvailable = available,
        accuracy = effectiveAccuracy,
        pipeline = pipeline,
        providerMode = providerMode,
        hasSample = hasSample,
        sampleElapsedRealtimeMillis = sampleElapsedRealtimeMillis,
        calibrationRecommended = calibrationRecommended,
        magneticInterference = magneticInterference,
    )
}
