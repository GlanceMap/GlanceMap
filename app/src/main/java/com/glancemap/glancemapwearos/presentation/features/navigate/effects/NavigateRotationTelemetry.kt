package com.glancemap.glancemapwearos.presentation.features.navigate.effects

import com.glancemap.glancemapwearos.core.service.diagnostics.CompassDeepTraceDiagnostics
import com.glancemap.glancemapwearos.core.service.diagnostics.CompassDeepTraceRenderSample
import com.glancemap.glancemapwearos.core.service.diagnostics.CompassHeadingDiagnostics
import com.glancemap.glancemapwearos.domain.sensors.CompassRenderState
import com.glancemap.glancemapwearos.presentation.features.navigate.NavigationRotationTarget
import com.glancemap.glancemapwearos.presentation.features.navigate.angleDeltaDeg

/** What the rotation loop drew for one frame, for the compass captures. */
internal fun recordRotationSample(
    target: NavigationRotationTarget,
    rendered: CompassRenderedAngles,
    renderState: CompassRenderState,
    coneSuppressed: Boolean,
    atElapsedMs: Long,
) {
    if (CompassDeepTraceDiagnostics.state.value.active) {
        CompassDeepTraceDiagnostics.recordRenderSample(
            CompassDeepTraceRenderSample(
                targetHeadingDeg = target.headingDeg,
                renderedHeadingDeg = rendered.headingDeg,
                mapRotationDeg = rendered.mapRotationDeg,
                continuityActive = target.relativeMotion,
                continuityOffsetDeg =
                    if (target.relativeMotion) {
                        angleDeltaDeg(target.headingDeg, renderState.headingDeg)
                    } else {
                        0f
                    },
                relativeMotionSample = target.relativeMotionSample,
                coneSuppressed = coneSuppressed,
                sourceSampleId = renderState.headingSampleSequenceId,
                heldOutput = renderState.headingSampleHeldOutput,
                provenance = renderState.headingProvenance,
                atElapsedMs = atElapsedMs,
            ),
        )
    }
    CompassHeadingDiagnostics.recordRenderSample(
        targetHeadingDeg = target.headingDeg,
        renderedHeadingDeg = rendered.headingDeg,
        mapRotationDeg = rendered.mapRotationDeg,
        provenance = renderState.headingProvenance,
        atElapsedMs = atElapsedMs,
    )
}
