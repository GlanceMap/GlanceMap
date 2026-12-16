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

/** The Library GPX picker the Hike panel header opens: for today's route, or for a new tab. */
@Stable
internal class PhoneHikeGpxPickState(
    showState: MutableState<Boolean>,
    forNewTabState: MutableState<Boolean>,
) {
    var show by showState
    var forNewTab by forNewTabState
}

@Composable
internal fun rememberPhoneHikeGpxPickState(): PhoneHikeGpxPickState {
    val show = rememberSaveable { mutableStateOf(false) }
    val forNewTab = rememberSaveable { mutableStateOf(false) }
    return remember(show, forNewTab) { PhoneHikeGpxPickState(show, forNewTab) }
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
            onOpenAsToday = {
                picker.forNewTab = false
                picker.show = true
            },
            onOpenNewTab = {
                picker.forNewTab = true
                picker.show = true
            },
            onImport = onImport,
            importing = importing,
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
                if (picker.forNewTab) {
                    hikeController.openNewTab(item)
                } else {
                    hikeController.openFromLibrary(item)
                }
                picker.show = false
                picker.forNewTab = false
            },
            onDismiss = { picker.show = false },
        )
    }
}
