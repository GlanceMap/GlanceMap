package com.glancemap.glancemapcompanionapp.library

import android.net.Uri
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneSnapTrailsRequest
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneSnapTrailsSource
import com.glancemap.glancemapcompanionapp.map.routetools.PhoneSnapTrailsViewModel
import com.glancemap.glancemapcompanionapp.map.tools.MapToolsPanelState

/**
 * Snap to trails, under a recording's other actions: makes a planned route that follows the trails walked, saved
 * beside the recording. A Library route or folder GPX shows it only when it is a recording; a GPX received from the
 * watch always does, and is checked when it is read.
 */
@Composable
internal fun LibrarySnapToTrailsButton(
    item: PhoneLibraryItem,
    organization: PhoneLibraryOrganization,
    actions: PhoneLibraryActions,
    onDismiss: () -> Unit,
) {
    val snap = actions.onSnapToTrails ?: return
    if (item.snapTrailsSource() == null) return
    OutlinedButton(
        onClick = {
            onDismiss()
            snap(item, organization.entry(item))
        },
        modifier = Modifier.fillMaxWidth().testTag("library-details-snap-trails"),
    ) {
        Icon(Icons.Filled.Route, contentDescription = null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.library_snap_to_trails))
    }
}

/** Starts Snap to trails for a recording; the panel's own GPX and pacing settings total the preview. */
internal fun PhoneLibraryActions.withSnapToTrails(
    viewModel: PhoneSnapTrailsViewModel,
    mapState: MapToolsPanelState,
): PhoneLibraryActions =
    copy(
        onSnapToTrails = { item, entry ->
            item.snapTrailsSource()?.let { source ->
                viewModel.start(
                    PhoneSnapTrailsRequest(
                        source = source,
                        activity = entry.activity ?: item.defaultActivity(),
                        folderId = entry.folderId,
                        gpxSettings = mapState.gpx.settings,
                        generalSettings = mapState.general.settings,
                    ),
                )
            }
        },
    )

/** Where Snap to trails reads [this] from, or null when it is not a recording it can snap. */
internal fun PhoneLibraryItem.snapTrailsSource(): PhoneSnapTrailsSource? =
    when (this) {
        is PhoneLibraryItem.Gpx ->
            PhoneSnapTrailsSource(route.displayName, routeId = route.id).takeIf { route.isRecording }
        is PhoneLibraryItem.FolderGpx ->
            item.id
                .takeIf { item.isRecording && it.startsWith(FOLDER_GPX_ID_PREFIX) }
                ?.let { id ->
                    PhoneSnapTrailsSource(item.displayName, uri = Uri.parse(id.removePrefix(FOLDER_GPX_ID_PREFIX)))
                }
        is PhoneLibraryItem.ReceivedGpx ->
            PhoneSnapTrailsSource(file.nameWithoutExtension, uri = Uri.fromFile(file), mustCheckRecording = true)
        else -> null
    }

private const val FOLDER_GPX_ID_PREFIX = "folder:"
