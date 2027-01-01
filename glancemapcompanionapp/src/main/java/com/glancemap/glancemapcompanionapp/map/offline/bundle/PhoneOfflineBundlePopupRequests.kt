package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.widget.Toast
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gestures.PhoneMapGuardedControl
import com.glancemap.glancemapcompanionapp.map.gestures.phoneMapGuardedBounds
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Asks the map to show the bundle popup, for example from the download notification. */
internal object PhoneOfflineBundlePopupRequests {
    const val ACTION_OPEN = "com.glancemap.glancemapcompanionapp.action.OPEN_OFFLINE_BUNDLE_DOWNLOAD"

    private val requested = MutableStateFlow(false)
    val isRequested = requested.asStateFlow()

    fun request() {
        requested.value = true
    }

    fun consume() {
        requested.value = false
    }
}

/** A bundle the user may need to come back to: running, paused, stopped or failed. */
internal fun PhoneOfflineBundleDownloadState.needsBackgroundButton(): Boolean =
    this is PhoneOfflineBundleDownloadState.Downloading ||
        this is PhoneOfflineBundleDownloadState.Paused ||
        this is PhoneOfflineBundleDownloadState.Stopped ||
        this is PhoneOfflineBundleDownloadState.Failed

/** The bundle that just finished, when this screen saw it downloading; a state restored later says nothing. */
internal fun phoneOfflineBundleFinished(
    previous: PhoneOfflineBundleDownloadState,
    next: PhoneOfflineBundleDownloadState,
): PhoneOfflineBundleDownloadState.Completed? =
    (next as? PhoneOfflineBundleDownloadState.Completed)
        ?.takeIf { previous is PhoneOfflineBundleDownloadState.Downloading }

/** Share of the current part already downloaded, or null while its size is unknown. */
internal fun PhoneOfflineBundleProgress.fraction(): Float? {
    val total = totalBytes?.takeIf { it > 0L }
    return when {
        percent != null -> percent / PERCENT
        total != null -> bytesDownloaded.toFloat() / total
        else -> null
    }?.coerceIn(0f, 1f)
}

/**
 * Opens the bundle popup when asked, and says when a download that ran with the popup hidden has finished.
 * The popup itself shows the finished state, so nothing is said while it is open.
 */
@Composable
internal fun PhoneOfflineBundleBackgroundEffects(
    viewModel: PhoneOfflineBundleViewModel,
    mapVisible: Boolean,
    popupOpen: Boolean,
    onOpenPopup: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val openRequested by PhoneOfflineBundlePopupRequests.isRequested.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnOpen by rememberUpdatedState(onOpenPopup)
    LaunchedEffect(openRequested, mapVisible) {
        if (openRequested && mapVisible) {
            PhoneOfflineBundlePopupRequests.consume()
            currentOnOpen()
        }
    }
    val finished = uiState.finishedInBackground
    LaunchedEffect(finished, popupOpen) {
        if (finished == null) return@LaunchedEffect
        viewModel.consumeFinishedInBackground()
        if (!popupOpen) {
            Toast
                .makeText(
                    context,
                    resources.getString(finished.statusResource(), finished.bundle.areaLabel),
                    Toast.LENGTH_LONG,
                ).show()
        }
    }
}

/** A round button under the menu button while a bundle download needs the user; tapping it reopens the popup. */
@Composable
internal fun BoxScope.PhoneOfflineBundleBackgroundButton(
    download: PhoneOfflineBundleDownloadState,
    visible: Boolean,
    onOpen: () -> Unit,
) {
    if (!visible || !download.needsBackgroundButton()) return
    val running = download as? PhoneOfflineBundleDownloadState.Downloading
    val description =
        stringResource(
            if (running != null) R.string.map_bundle_background_running else R.string.map_bundle_background_waiting,
        )
    Box(
        modifier =
            Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .padding(start = 16.dp, top = BUTTON_TOP)
                .then(phoneMapGuardedBounds(PhoneMapGuardedControl.DOWNLOAD))
                .testTag("bundle-background-button"),
        contentAlignment = Alignment.Center,
    ) {
        FilledTonalIconButton(onClick = onOpen) {
            Icon(
                imageVector =
                    when (download) {
                        is PhoneOfflineBundleDownloadState.Failed -> Icons.Filled.ErrorOutline
                        is PhoneOfflineBundleDownloadState.Downloading -> Icons.Filled.Download
                        else -> Icons.Filled.Pause
                    },
                contentDescription = description,
                modifier = Modifier.size(20.dp),
            )
        }
        if (running != null) {
            val fraction = running.progress.fraction()
            val ring = Modifier.size(RING_SIZE)
            val color = MaterialTheme.colorScheme.primary
            if (fraction == null) {
                CircularProgressIndicator(ring, color = color, strokeWidth = 3.dp)
            } else {
                CircularProgressIndicator(progress = { fraction }, modifier = ring, color = color, strokeWidth = 3.dp)
            }
        }
    }
}

/** Below the menu button: its 16 dp margin, 48 dp size and a 12 dp gap. */
private val BUTTON_TOP = 76.dp
private val RING_SIZE = 46.dp
private const val PERCENT = 100f

/** The bundle a finished download installed, when it changed any file on the phone. */
internal fun PhoneOfflineBundleDownloadState.bundleWithChangedFiles(): PhoneInstalledBundle? {
    val completed = this as? PhoneOfflineBundleDownloadState.Completed
    return completed?.takeIf { it.filesChanged }?.bundle
}
