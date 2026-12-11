package com.glancemap.glancemapcompanionapp.map.measure

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.glancemap.glancemapcompanionapp.map.settings.PhoneMapSettings

/** What the measure gestures of every map, 2D and 3D, change. Nothing is placed while Measure is off. */
@Stable
internal class PhoneMapMeasureInput(
    private val settings: MutableState<PhoneMapSettings>,
    private val slot: MutableState<PhoneMapDistanceMeasurement?>,
) {
    val enabled: Boolean get() = settings.value.distanceMeasurementEnabled
    val measurement: PhoneMapDistanceMeasurement? get() = slot.value

    /** 0 for A or 1 for B while a finger drags it. */
    var draggedEndpoint by mutableStateOf<Int?>(null)
        private set

    fun place(
        first: PhoneMapCoordinate,
        second: PhoneMapCoordinate,
    ) {
        if (enabled) slot.value = PhoneMapDistanceMeasurement(first, second)
    }

    fun movePoint(
        index: Int,
        point: PhoneMapCoordinate,
    ) {
        if (enabled) slot.value = slot.value?.moveEndpoint(index, point)
    }

    fun onDragChanged(endpoint: Int?) {
        draggedEndpoint = endpoint
    }

    fun clear() {
        slot.value = null
    }
}

@Composable
internal fun rememberPhoneMapMeasureInput(
    settings: MutableState<PhoneMapSettings>,
    measurement: MutableState<PhoneMapDistanceMeasurement?>,
): PhoneMapMeasureInput {
    val input = remember(settings, measurement) { PhoneMapMeasureInput(settings, measurement) }
    LaunchedEffect(input, input.measurement == null) {
        if (input.measurement == null) input.onDragChanged(null)
    }
    return input
}
