package com.glancemap.glancemapcompanionapp.gpxopen

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.SendToMobile
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Route
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.measure.PhoneMapCoordinate
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPlaceCard
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapPopupAction
import com.glancemap.glancemapcompanionapp.map.recording.ActivityMetricFormatter

/** Frames opened files once the map has a size; a request made while the map was covered waits for it. */
@Composable
internal fun PhoneGpxOpenFocusEffect(
    mapActive: Boolean,
    viewport: IntSize,
    onFocus: (PhoneGpxMapFocus, Pair<PhoneMapCoordinate, Double>?) -> Unit,
) {
    val model: PhoneGpxOpenViewModel = viewModel(factory = PhoneGpxOpenViewModel.Factory)
    val state by model.uiState.collectAsStateWithLifecycle()
    val density = LocalDensity.current.density.toDouble()
    val currentOnFocus by rememberUpdatedState(onFocus)
    val focus = state.focus
    LaunchedEffect(focus?.token, mapActive, viewport != IntSize.Zero) {
        if (focus == null || !mapActive || viewport == IntSize.Zero) return@LaunchedEffect
        model.consumeFocus(focus.token)
        val camera =
            focus.bounds?.let {
                it.center() to phoneGpxOpenZoom(it, viewport.width / density, viewport.height / density)
            }
        currentOnFocus(focus, camera)
    }
}

/** The place card of files being looked at: nothing is stored, and closing it removes them from the map. */
@Composable
internal fun BoxScope.PhoneGpxOpenPreviewCard(
    visible: Boolean,
    isMetric: Boolean,
) {
    val model: PhoneGpxOpenViewModel = viewModel(factory = PhoneGpxOpenViewModel.Factory)
    val state by model.uiState.collectAsStateWithLifecycle()
    val files = state.preview
    if (!visible || files.isEmpty() || state.sheet != null) return
    PhoneMapPlaceCard(
        title =
            files.singleOrNull()?.displayName
                ?: pluralStringResource(R.plurals.gpx_open_files_title, files.size, files.size),
        onDismiss = model::closePreview,
        eyebrow =
            stringResource(
                if (files.allInLibrary) R.string.gpx_open_preview_saved else R.string.gpx_open_preview_unsaved,
            ),
        subtitle = previewSummary(files, isMetric),
        icon = if (files.none(PhoneGpxOpenFile::hasTrack)) Icons.Filled.Place else Icons.Filled.Route,
        actions =
            listOfNotNull(
                PhoneMapPopupAction(
                    label = stringResource(R.string.gpx_open_action_send),
                    onClick = model::sendPreview,
                    icon = Icons.AutoMirrored.Filled.SendToMobile,
                    contentDescription = stringResource(R.string.transfer_title_send_to_watch),
                ).takeIf { state.canSendPreview },
            ),
        primaryAction =
            PhoneMapPopupAction(
                label = stringResource(R.string.gpx_open_action_save),
                onClick = model::savePreview,
                icon = Icons.Filled.FolderOpen,
                contentDescription = stringResource(R.string.gpx_open_save),
            ).takeUnless { files.allInLibrary },
    )
}

@Composable
private fun previewSummary(
    files: List<PhoneGpxOpenFile>,
    isMetric: Boolean,
): String {
    val context = LocalContext.current
    val format = remember(context, isMetric) { ActivityMetricFormatter(context, isMetric) }
    val analyses = files.mapNotNull(PhoneGpxOpenFile::analysis)
    if (analyses.isEmpty()) return placesLabel(files.sumOf(PhoneGpxOpenFile::poiCount))
    val climb =
        analyses.singleOrNull()?.takeIf { it.minElevationMeters != null }?.let {
            "↑${format.elevation(it.totalAscentMeters)} ↓${format.elevation(it.totalDescentMeters)}"
        }
    return listOfNotNull(format.distance(analyses.sumOf { it.totalDistanceMeters }), climb).joinToString(" · ")
}

@Composable
internal fun placesLabel(count: Int): String = pluralStringResource(R.plurals.gpx_open_places, count, count)
