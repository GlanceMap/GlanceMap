package com.glancemap.glancemapcompanionapp.hike

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryGpxPicker
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxViewModel
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUiState
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryViewModel

/** The Library GPX picker that the Activity panel and New > Route open for a new tab. */
@Stable
internal class PhoneHikeGpxPickState(
    showState: MutableState<Boolean>,
) {
    var show by showState
        private set
    private var onPicked: () -> Unit = {}

    /** Shows the picker. [onPicked] runs once a GPX is picked, and not when the picker is closed without one. */
    fun open(onPicked: () -> Unit = {}) {
        this.onPicked = onPicked
        show = true
    }

    fun close(picked: Boolean) {
        show = false
        val after = onPicked
        onPicked = {}
        if (picked) after()
    }
}

@Composable
internal fun rememberPhoneHikeGpxPickState(): PhoneHikeGpxPickState {
    val show = rememberSaveable { mutableStateOf(false) }
    return remember(show) { PhoneHikeGpxPickState(show) }
}

/** The Hike panel's tab row, whose buttons open the GPX picker or import a GPX. */
@Composable
internal fun PhoneHikeHeaderAction(
    hikeController: PhoneHikeViewModel,
    picker: PhoneHikeGpxPickState,
    onImport: (Uri) -> Unit,
    importing: Boolean,
    tripOnMap: PhoneHikeMapToggle? = null,
) {
    PhoneHikeTabRow(
        hikeController,
        PhoneHikeTabActions(
            onOpenNewTab = { picker.open() },
            onImport = onImport,
            importing = importing,
            onFindTrails = hikeController::openTrails,
            tripOnMap = tripOnMap,
        ),
    )
}

/** Shows the GPX picker while it is open and opens the picked GPX in the Hike panel. */
@Composable
internal fun PhoneHikeGpxPickerHost(
    picker: PhoneHikeGpxPickState,
    hikeController: PhoneHikeViewModel,
    routeLibraryViewModel: RouteLibraryViewModel,
    routeLibraryUiState: RouteLibraryUiState,
) {
    if (picker.show) {
        val gpxModel: PhoneMapGpxViewModel = viewModel(factory = PhoneMapGpxViewModel.Factory)
        val gpxState by gpxModel.uiState.collectAsStateWithLifecycle()
        PhoneLibraryGpxPicker(
            state = routeLibraryUiState,
            gpxItems = gpxState.items,
            onPick = { item ->
                (item as? PhoneLibraryItem.Gpx)?.route?.id?.let(routeLibraryViewModel::selectRoute)
                hikeController.openNewTab(item)
                picker.close(picked = true)
            },
            onDismiss = { picker.close(picked = false) },
        )
    }
}
