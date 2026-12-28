package com.glancemap.glancemapwearos.presentation.features.navigate

import android.hardware.SensorManager
import com.glancemap.glancemapwearos.domain.sensors.CompassHeadingProvenance
import com.glancemap.glancemapwearos.domain.sensors.CompassMagneticQuality
import com.glancemap.glancemapwearos.domain.sensors.CompassProviderType
import com.glancemap.glancemapwearos.domain.sensors.CompassRelativeMotionSample
import com.glancemap.glancemapwearos.domain.sensors.CompassRenderState
import com.glancemap.glancemapwearos.domain.sensors.CompassTrackingState
import com.glancemap.glancemapwearos.domain.sensors.FusedAbsoluteHeadingSample
import com.glancemap.glancemapwearos.domain.sensors.FusedHeadingIntegrityConfig
import com.glancemap.glancemapwearos.domain.sensors.FusedHeadingIntegrityEngine
import com.glancemap.glancemapwearos.domain.sensors.FusedHeadingIntegritySnapshot
import com.glancemap.glancemapwearos.domain.sensors.HeadingSource
import com.glancemap.glancemapwearos.domain.sensors.initialCompassRenderState

/** Feeds timed sensor samples to the production heading engine for wake and recovery tests. */
internal class WakeReplay(
    relativeSensorAvailable: Boolean,
    integrityConfig: FusedHeadingIntegrityConfig = FusedHeadingIntegrityConfig(),
) {
    private val engine =
        FusedHeadingIntegrityEngine(
            relativeSensorAvailable = relativeSensorAvailable,
            magnetometerAvailable = true,
            config = integrityConfig,
        )
    var nowElapsedMs = 1_000L
        private set

    fun reset(seedHeadingDeg: Float?) {
        engine.reset(
            seedHeadingDeg = seedHeadingDeg,
            atElapsedMs = nowElapsedMs,
            clearSensorEvidence = true,
        )
    }

    fun advance(durationMs: Long) {
        nowElapsedMs += durationMs
    }

    fun warmMagneticField() {
        magnetic(42f)
        advance(200L)
        magnetic(42f)
    }

    fun magnetic(strengthUt: Float) {
        engine.onMagneticField(strengthUt = strengthUt, atElapsedMs = nowElapsedMs)
    }

    fun relative(headingDeg: Float) {
        engine.onRelativeHeading(
            headingDeg = headingDeg,
            horizontalProjection = 0.9f,
            atElapsedMs = nowElapsedMs,
        )
    }

    fun witnessUnavailable(horizontalProjection: Float) {
        engine.onRelativeWitnessUnavailable(horizontalProjection)
    }

    fun absolute(
        headingDeg: Float,
        liveErrorDeg: Float = 8f,
        conservativeErrorDeg: Float = 30f,
    ): FusedHeadingIntegritySnapshot =
        engine.onAbsoluteHeading(
            FusedAbsoluteHeadingSample(
                headingDeg = headingDeg,
                liveErrorDeg = liveErrorDeg,
                conservativeErrorDeg = conservativeErrorDeg,
                atElapsedMs = nowElapsedMs,
                sourceSampleId = nowElapsedMs,
            ),
        )

    fun acquireStableHeading(headingDeg: Float): FusedHeadingIntegritySnapshot {
        var latest = absolute(headingDeg)
        repeat(20) {
            if (latest.state == CompassTrackingState.TRACKING &&
                latest.magneticQuality == CompassMagneticQuality.GOOD
            ) {
                return latest
            }
            advance(100L)
            magnetic(42f)
            latest = absolute(headingDeg)
        }
        return latest
    }
}

internal fun NavigateRotationSettleGate.resolveFromIntegrity(
    snapshot: FusedHeadingIntegritySnapshot,
    nowElapsedMs: Long,
): NavigationRotationTarget? {
    val heading = snapshot.renderHeadingDeg ?: return null
    return resolve(
        renderState = snapshot.toRenderState(nowElapsedMs),
        compassHeadingDeg = heading,
        headingSampleElapsedRealtimeMs = nowElapsedMs,
        nowElapsedMs = nowElapsedMs,
    )
}

internal fun FusedHeadingIntegritySnapshot.toRenderState(
    sampleAtElapsedMs: Long,
): CompassRenderState =
    initialCompassRenderState(providerType = CompassProviderType.GOOGLE_FUSED).copy(
        headingDeg = requireNotNull(renderHeadingDeg),
        accuracy = SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM,
        headingSampleElapsedRealtimeMs = sampleAtElapsedMs,
        headingSampleSequenceId = sampleAtElapsedMs,
        headingSampleHeldOutput = heldOutput,
        headingProvenance = CompassHeadingProvenance(CompassProviderType.GOOGLE_FUSED, 1L),
        headingSource = HeadingSource.FUSED_ORIENTATION,
        headingRenderable = renderable,
        headingTrusted = trusted,
        trackingState = state,
        trackingReason = reason,
        magneticQuality = magneticQuality,
        magneticFieldUt = magneticFieldUt,
        severeMagneticInterference = severeMagneticInterference,
        quarantineActive = quarantineActive,
        headingJumpHeld = headingJumpHeld,
        unresolvedIndependentDisagreement = unresolvedIndependentDisagreement,
        relativeHeadingDeg = relativeHeadingDeg,
        relativeMotionSample =
            relativeHeadingDeg?.let { heading ->
                CompassRelativeMotionSample(
                    headingDeg = heading,
                    horizontalProjection = relativeHorizontalProjection ?: 0f,
                    atElapsedMs = sampleAtElapsedMs,
                    provenance = CompassHeadingProvenance(CompassProviderType.GOOGLE_FUSED, 1L),
                )
            },
    )
