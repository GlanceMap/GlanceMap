package com.glancemap.glancemapcompanionapp.map.poi

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class PhonePoiCreationSlots(
    val point: MutableState<PhoneMapCoordinate?>,
    val dialogVisible: MutableState<Boolean>,
    val active: MutableState<Boolean>,
    val name: MutableState<String>,
    val busy: MutableState<Boolean>,
    val error: MutableState<Boolean>,
)

private val poiPointSaver =
    listSaver<PhoneMapCoordinate?, Double>(
        save = { point -> point?.let { listOf(it.latitude, it.longitude) }.orEmpty() },
        restore = { (latitude, longitude) -> PhoneMapCoordinate(latitude, longitude) },
    )

/** The place and the typed name stay when the phone rotates or folds; a save under way and its error do not. */
@Composable
internal fun rememberPhonePoiCreationSlots(active: MutableState<Boolean>): PhonePoiCreationSlots {
    val point = rememberSaveable(stateSaver = poiPointSaver) { mutableStateOf<PhoneMapCoordinate?>(null) }
    val dialogVisible = rememberSaveable { mutableStateOf(false) }
    val name = rememberSaveable { mutableStateOf("") }
    val busy = remember { mutableStateOf(false) }
    val error = remember { mutableStateOf(false) }
    return remember(active) { PhonePoiCreationSlots(point, dialogVisible, active, name, busy, error) }
}

internal class PhonePoiCreationCoordinator(
    private val slots: PhonePoiCreationSlots,
    private val create: suspend (PhoneMapCoordinate, String) -> Unit,
    private val onCreated: () -> Unit,
    private val onCoordinatesSelected: (PhoneMapCoordinate) -> Unit,
) {
    fun pickMap() {
        if (!slots.busy.value) {
            slots.point.value = null
            slots.dialogVisible.value = false
            slots.active.value = true
            slots.error.value = false
        }
    }

    fun selectCoordinates(point: PhoneMapCoordinate) {
        slots.active.value = false
        slots.point.value = point
        slots.dialogVisible.value = true
        slots.error.value = false
        onCoordinatesSelected(point)
    }

    fun changeName(name: String) {
        slots.name.value = name
        slots.error.value = false
    }

    fun dismiss() {
        if (!slots.busy.value) {
            slots.point.value = null
            slots.dialogVisible.value = false
            slots.error.value = false
        }
    }

    fun save(scope: CoroutineScope) {
        val point = slots.point.value
        if (point != null && !slots.busy.value) {
            slots.busy.value = true
            scope.launch {
                val result = runCatching { withContext(Dispatchers.IO) { create(point, slots.name.value) } }
                slots.busy.value = false
                result
                    .onFailure { if (it is CancellationException) throw it }
                    .onSuccess {
                        slots.point.value = null
                        slots.dialogVisible.value = false
                        slots.name.value = ""
                        slots.error.value = false
                        onCreated()
                    }.onFailure {
                        slots.error.value = true
                    }
            }
        }
    }
}
