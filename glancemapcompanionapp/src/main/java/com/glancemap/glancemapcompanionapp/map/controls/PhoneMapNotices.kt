package com.glancemap.glancemapcompanionapp.map.controls

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.hike.PhoneHikeViewModel
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderError
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRenderErrorState
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneMapLibreRendererRole
import com.glancemap.glancemapcompanionapp.map.offline.PhoneOfflineMapError
import com.glancemap.glancemapcompanionapp.map.popups.PhoneMapNotice

internal data class PhoneMapNoticeState(
    val offlineError: PhoneOfflineMapError?,
    val missingStartupOfflineMap: Boolean,
    val renderErrors: List<PhoneMapLibreRenderError>,
    val locationMessage: Int?,
    val hikeMessage: Int?,
)

internal data class PhoneMapNoticeActions(
    val onDismissOffline: () -> Unit,
    val onDismissRenderErrors: () -> Unit,
    val onDismissLocation: () -> Unit,
    val onDismissHike: () -> Unit,
)

internal fun phoneMapNoticeActions(
    offlineError: MutableState<PhoneOfflineMapError?>,
    renderErrors: MutableState<PhoneMapLibreRenderErrorState>,
    locationMessage: MutableState<Int?>,
    hikeController: PhoneHikeViewModel?,
): PhoneMapNoticeActions =
    PhoneMapNoticeActions(
        onDismissOffline = { offlineError.value = null },
        onDismissRenderErrors = { renderErrors.value = PhoneMapLibreRenderErrorState() },
        onDismissLocation = { locationMessage.value = null },
        onDismissHike = { hikeController?.dismissMapNotice() },
    )

@Composable
internal fun BoxScope.PhoneMapNotices(
    state: PhoneMapNoticeState,
    actions: PhoneMapNoticeActions,
) {
    state.offlineError?.let { error ->
        PhoneMapNotice(
            message =
                stringResource(
                    if (error == PhoneOfflineMapError.MISSING && state.missingStartupOfflineMap) {
                        R.string.map_offline_preferred_map_missing
                    } else {
                        error.messageResource()
                    },
                ),
            onDismiss = actions.onDismissOffline,
        )
    }
    if (state.offlineError == null && state.renderErrors.isNotEmpty()) {
        val baseFailed = stringResource(R.string.map_online_base_render_failed)
        val comparisonFailed = stringResource(R.string.map_online_comparison_render_failed)
        PhoneMapNotice(
            message =
                state.renderErrors.joinToString(separator = "\n") { error ->
                    when (error.role) {
                        PhoneMapLibreRendererRole.BASE -> baseFailed
                        PhoneMapLibreRendererRole.COMPARISON -> comparisonFailed
                    }
                },
            onDismiss = actions.onDismissRenderErrors,
        )
    }
    state.locationMessage
        ?.takeIf { state.offlineError == null && state.renderErrors.isEmpty() }
        ?.let { messageResource ->
            PhoneMapNotice(
                message = stringResource(messageResource),
                onDismiss = actions.onDismissLocation,
            )
        }
    state.hikeMessage
        ?.takeIf { state.offlineError == null && state.renderErrors.isEmpty() && state.locationMessage == null }
        ?.let { messageResource ->
            PhoneMapNotice(
                message = stringResource(messageResource),
                onDismiss = actions.onDismissHike,
            )
        }
}

private fun PhoneOfflineMapError.messageResource(): Int =
    when (this) {
        PhoneOfflineMapError.MISSING -> R.string.map_offline_map_missing
        PhoneOfflineMapError.INVALID -> R.string.map_offline_map_invalid
        PhoneOfflineMapError.VECTOR_MBTILES -> R.string.map_offline_map_vector_mbtiles
        PhoneOfflineMapError.FILE_NOT_READABLE -> R.string.map_offline_map_file_not_readable
        PhoneOfflineMapError.FILE_NOT_MAP -> R.string.map_offline_map_file_not_map
        PhoneOfflineMapError.FOLDER_PERMISSION_LOST -> R.string.map_offline_map_folder_permission_lost
        PhoneOfflineMapError.FOLDER_SCAN_FAILED -> R.string.map_offline_map_folder_scan_failed
        PhoneOfflineMapError.COPY_FAILED -> R.string.map_offline_map_copy_failed
    }
