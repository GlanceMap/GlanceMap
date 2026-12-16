package com.glancemap.glancemapcompanionapp.hike

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture

/** A step slower than this on the main thread is named in the capture; quicker ones stay out of it. */
internal const val PHONE_HIKE_SLOW_STEP_MS = 16L

/**
 * Runs one Activity building step and names it in the capture when it takes longer than a frame, so a freeze
 * on opening a long trip points at its step. Only the duration is logged, never the route.
 */
internal inline fun <T> phoneHikeTimed(
    step: String,
    block: () -> T,
): T {
    val start = System.nanoTime()
    val result = block()
    val ms = (System.nanoTime() - start) / PHONE_HIKE_NANOS_PER_MS
    if (ms >= PHONE_HIKE_SLOW_STEP_MS) {
        PhoneDebugCapture.log("PhoneHike", "event=slow_step step=$step duration_ms=$ms")
    }
    return result
}

/**
 * Logs how long an opened activity took to reach its first drawn frame, with its size, so the capture shows the
 * whole wait beside the slow steps that make it up.
 */
@Composable
internal fun PhoneHikeOpenTimingEffect(
    routeId: String?,
    model: PhoneHikeRouteModel?,
) {
    if (routeId == null || model == null) return
    val openedAt = remember(routeId) { System.nanoTime() }
    LaunchedEffect(routeId) {
        withFrameNanos { }
        val ms = (System.nanoTime() - openedAt) / PHONE_HIKE_NANOS_PER_MS
        PhoneDebugCapture.log(
            "PhoneHike",
            "event=open_frame duration_ms=$ms points=${model.graphPoints.size} " +
                "distance_m=${model.totalDistanceMeters.toLong()}",
        )
    }
}

@PublishedApi
internal const val PHONE_HIKE_NANOS_PER_MS = 1_000_000L
