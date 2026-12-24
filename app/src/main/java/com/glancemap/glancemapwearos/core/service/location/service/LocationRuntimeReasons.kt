package com.glancemap.glancemapwearos.core.service.location.service

import com.glancemap.glancemapwearos.core.service.location.policy.NavigationRuntimeDemandReason

internal fun String.isGuidanceRuntimeReason(): Boolean =
    this == NavigationRuntimeDemandReason.GUIDANCE_VISIBLE ||
        this == NavigationRuntimeDemandReason.GUIDANCE_AMBIENT ||
        this == NavigationRuntimeDemandReason.GUIDANCE_BACKGROUND ||
        this == NavigationRuntimeDemandReason.RECORDING_GUIDANCE

/**
 * Swiping the app away keeps GPS for a running recording only. Guidance alone stops, because its alerts run
 * with the app's screens and GPS would then only use battery.
 */
internal fun keepsGpsAfterTaskRemoval(
    trackingEnabled: Boolean,
    runtimeReason: String,
): Boolean = trackingEnabled && isRecordingRuntimeReason(runtimeReason)
