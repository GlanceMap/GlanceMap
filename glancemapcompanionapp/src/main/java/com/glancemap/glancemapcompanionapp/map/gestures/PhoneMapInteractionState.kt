package com.glancemap.glancemapcompanionapp.map.gestures

import android.os.SystemClock
import androidx.compose.runtime.MutableState
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeCheckpoint
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapFullscreenTapRestore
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
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapUiState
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
    /** Full screen's tap restore: while the controls are hidden, only a tap that opens no popup restores them. */
    private val hiddenControlsTap: PhoneMapFullscreenTapRestore? = null,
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
        hiddenControlsTap?.popupOpened()
    }

    fun handleIdleTap(
        point: PhoneMapCoordinate,
        togglesToolbar: Boolean,
        toolbarHidden: MutableState<Boolean>,
        ui: MutableState<PhoneMapUiState>,
        nowMillis: () -> Long = SystemClock::uptimeMillis,
    ) {
        // With the controls hidden, the tap restores them only once it is known to open no popup.
        val deferred = togglesToolbar && toolbarHidden.value && hiddenControlsTap != null
        val toggles = togglesToolbar && !deferred
        if (deferred) hiddenControlsTap?.deferRestore()
        if (toggles) {
            toolbarHidden.value = !toolbarHidden.value
            if (toolbarHidden.value) ui.value = ui.value.copy(toolLauncherExpanded = false)
        }
        slots.idleTap.value = PhoneMapIdleTap(point, nowMillis(), toggles)
    }

    fun identifyFeature(
        scope: CoroutineScope,
        query: PhoneOfflineMapFeatureQuery,
        onRestoreToolbar: () -> Unit,
        nowMillis: () -> Long = SystemClock::uptimeMillis,
        identify: suspend (PhoneOfflineMapFeatureQuery) -> PhoneOfflineMapFeature? = ::identifyFeatureOnIo,
    ) {
        val tap = slots.idleTap.value
        slots.idleTap.value = null
        if (tap != null && tap.matches(query, nowMillis())) {
            slots.featureJob.value?.cancel()
            val restoreTap = hiddenControlsTap?.lookupStarted()
            slots.featureJob.value =
                scope.launch {
                    try {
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
                            hiddenControlsTap?.popupOpened()
                            if (tap.toggledToolbar) onRestoreToolbar()
                        }
                    } finally {
                        // No popup from this lookup: a tap waiting on it restores the hidden controls now.
                        hiddenControlsTap?.lookupFinished(restoreTap)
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
