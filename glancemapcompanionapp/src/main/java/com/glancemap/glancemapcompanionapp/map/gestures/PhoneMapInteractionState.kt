package com.glancemap.glancemapcompanionapp.map.gestures

import android.os.SystemClock
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpoint
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneMapIdleTap
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.PhoneOfflineMapFeatureQuery
import com.glancemap.glancemapcompanionapp.map.mapsforge.identifyPhoneOfflineMapFeature
import com.glancemap.glancemapcompanionapp.map.mapsforge.matches
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCheckpointPoi
import com.glancemap.glancemapcompanionapp.map.overlays.PhoneMapCheckpointSelection
import com.glancemap.glancemapcompanionapp.map.overlays.holds
import com.glancemap.glancemapcompanionapp.map.poi.PhoneMapPoi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val NANOS_PER_MILLISECOND = 1_000_000L

internal data class PhoneMapInteractionSlots(
    val selectedPoi: MutableState<PhoneMapPoi?>,
    val feature: MutableState<PhoneOfflineMapFeature?>,
    val checkpoint: MutableState<String?>,
    val pin: MutableState<PhoneMapCoordinate?>,
    val idleTap: MutableState<PhoneMapIdleTap?>,
    val featureJob: MutableState<Job?>,
)

internal class PhoneMapInteractionState(
    private val slots: PhoneMapInteractionSlots,
) {
    /** The open checkpoint callout and the POI folded into it. */
    val checkpointSelection = PhoneMapCheckpointSelection(slots.checkpoint)

    fun clearForMapTap() {
        slots.idleTap.value = null
        slots.featureJob.value?.cancel()
        slots.feature.value = null
        slots.pin.value = null
        slots.checkpoint.value = null
    }

    /** Closes an open address popup for a map tap; the caller then skips every other tap action. */
    fun dismissFeatureForMapTap(): Boolean {
        if (slots.feature.value == null) return false
        clearForMapTap()
        return true
    }

    fun clearForSourceChange() {
        slots.featureJob.value?.cancel()
        slots.feature.value = null
        slots.pin.value = null
        slots.checkpoint.value = null
    }

    /**
     * A POI marker tap. When it lands with the flag of an open checkpoint that is this POI's place or next to
     * it (the offline map reports the marker just after the flag's map tap), the POI joins that callout
     * instead of opening a second popup.
     */
    fun showPoi(
        poi: PhoneMapPoi,
        checkpoints: List<PhoneHikeCheckpoint>,
    ) {
        val checkpoint = checkpoints.firstOrNull { it.id == slots.checkpoint.value }
        if (checkpoint != null && checkpoint.holds(poi)) {
            checkpointSelection.poi.value = PhoneMapCheckpointPoi(checkpoint.id, poi)
        } else {
            selectPoi(poi)
        }
    }

    fun selectPoi(poi: PhoneMapPoi) {
        slots.featureJob.value?.cancel()
        slots.feature.value = null
        slots.pin.value = null
        slots.selectedPoi.value = poi
    }

    /** A plain map tap that no tool claimed, kept so the offline renderer's later feature tap can match it. */
    fun handleIdleTap(
        point: PhoneMapCoordinate,
        nowMillis: () -> Long = SystemClock::uptimeMillis,
    ) {
        slots.idleTap.value = PhoneMapIdleTap(point, nowMillis())
    }

    fun identifyFeature(
        scope: CoroutineScope,
        query: PhoneOfflineMapFeatureQuery,
        nowMillis: () -> Long = SystemClock::uptimeMillis,
        identify: suspend (PhoneOfflineMapFeatureQuery) -> PhoneOfflineMapFeature? = ::identifyFeatureOnIo,
    ) {
        val tap = slots.idleTap.value
        slots.idleTap.value = null
        if (tap != null && tap.matches(query, nowMillis())) {
            slots.featureJob.value?.cancel()
            slots.featureJob.value =
                scope.launch {
                    val startedAtNanos = System.nanoTime()
                    val feature = identify(query)
                    PhoneDebugCapture.log(
                        "PhoneMapFeature",
                        "event=map_feature_identify found=${feature != null} " +
                            "kind=${feature?.kind?.name?.lowercase() ?: "none"} zoom=${query.zoom} " +
                            "durationMs=${(System.nanoTime() - startedAtNanos) / NANOS_PER_MILLISECOND}",
                    )
                    if (feature != null && slots.selectedPoi.value == null) {
                        slots.feature.value = feature
                        slots.pin.value = PhoneMapCoordinate(feature.location.latitude, feature.location.longitude)
                    }
                }
        }
    }
}

private suspend fun identifyFeatureOnIo(
    query: PhoneOfflineMapFeatureQuery,
): PhoneOfflineMapFeature? =
    withContext(Dispatchers.IO) {
        runCatching { identifyPhoneOfflineMapFeature(query) }.getOrNull()
    }
