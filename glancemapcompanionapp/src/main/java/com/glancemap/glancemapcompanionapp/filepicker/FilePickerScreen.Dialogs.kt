@file:Suppress(
    "CyclomaticComplexMethod",
    "LongMethod",
)

package com.glancemap.glancemapcompanionapp.filepicker

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactMail
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.BuildConfig
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.CompanionDiagnosticsEmailComposer
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCaptureState
import com.glancemap.glancemapcompanionapp.layout.CompanionAdaptiveSpec
import com.glancemap.glancemapcompanionapp.map.compass.PhoneCompassTrace
import com.glancemap.glancemapcompanionapp.transfer.FileTransferUiState
import com.glancemap.glancemapcompanionapp.transfer.FileTransferViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun DebugCaptureDialog(
    context: Context,
    viewModel: FileTransferViewModel,
    debugCaptureState: PhoneDebugCaptureState,
    onDismiss: () -> Unit,
) {
    val hasSavedReport =
        remember(debugCaptureState.active, debugCaptureState.sessionId) {
            if (debugCaptureState.active) {
                false
            } else {
                CompanionDiagnosticsEmailComposer.hasSavedPhoneDiagnostics(context)
            }
        }
    val hasCurrentCapture = !debugCaptureState.active && debugCaptureState.sessionId > 0L
    val hasLatestCapture = hasCurrentCapture || hasSavedReport

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.home_debug_capture_title), modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.common_action_close))
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    if (debugCaptureState.active) {
                        pluralStringResource(
                            R.plurals.home_debug_capture_active_message,
                            debugCaptureState.bufferedLines,
                            debugCaptureState.bufferedLines,
                        )
                    } else {
                        stringResource(R.string.home_debug_capture_start_message)
                    },
                )
                PhoneCompassTraceToggle(captureActive = debugCaptureState.active)
            }
        },
        confirmButton = {
            if (debugCaptureState.active) {
                Button(
                    onClick = {
                        onDismiss()
                        viewModel.stopAndSharePhoneDebugCapture(context)
                    },
                ) {
                    Text(stringResource(R.string.home_debug_capture_stop_share_action))
                }
            } else {
                if (hasLatestCapture) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                onDismiss()
                                viewModel.shareLatestPhoneDebugCapture(context)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                stringResource(R.string.home_debug_capture_share_latest_action),
                                textAlign = TextAlign.Center,
                            )
                        }
                        Button(
                            onClick = {
                                onDismiss()
                                viewModel.startPhoneDebugCapture(context)
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                stringResource(R.string.home_debug_capture_start_new_action),
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                } else {
                    Button(
                        onClick = {
                            onDismiss()
                            viewModel.startPhoneDebugCapture(context)
                        },
                    ) {
                        Text(stringResource(R.string.home_debug_capture_start_action))
                    }
                }
            }
        },
        dismissButton = null,
    )
}

/** Opt-in compass detail on top of a capture, matching the watch's separate Compass Deep Trace. */
@Composable
private fun PhoneCompassTraceToggle(captureActive: Boolean) {
    val requested by PhoneCompassTrace.requested.collectAsState()
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = requested,
                    role = Role.Switch,
                    onValueChange = PhoneCompassTrace::setRequested,
                ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.home_debug_capture_compass_trace_label))
            Text(
                stringResource(
                    when {
                        requested && captureActive -> R.string.home_debug_capture_compass_trace_active
                        requested -> R.string.home_debug_capture_compass_trace_armed
                        else -> R.string.home_debug_capture_compass_trace_off
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = requested, onCheckedChange = null)
    }
}

@Composable
internal fun ManagePhoneFilesDialog(
    context: Context,
    viewModel: FileTransferViewModel,
    uiState: FileTransferUiState,
    uiLocked: Boolean,
    isLoadingPhoneStoredFiles: Boolean,
    isClearingPhoneStoredFiles: Boolean,
    onIsClearingPhoneStoredFilesChange: (Boolean) -> Unit,
    phoneStoredFilesSummary: PhoneStoredFilesSummary,
    onRefreshRequested: () -> Unit,
    onDismiss: () -> Unit,
    coroutineScope: CoroutineScope,
) {
    AlertDialog(
        onDismissRequest = {
            if (!isClearingPhoneStoredFiles) onDismiss()
        },
        title = { Text(stringResource(R.string.transfer_action_manage_downloads)) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(R.string.transfer_manage_downloads_message),
                    style = MaterialTheme.typography.bodySmall,
                )
                if (isLoadingPhoneStoredFiles) {
                    Text(
                        stringResource(R.string.transfer_manage_loading_phone_files),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                } else {
                    PhoneStoredFilesSummaryRow(
                        label = stringResource(R.string.transfer_manage_imported_poi_label),
                        group = phoneStoredFilesSummary.poi,
                        context = context,
                    )
                    PhoneStoredFilesSummaryRow(
                        label = stringResource(R.string.transfer_manage_routing_packs_label),
                        group = phoneStoredFilesSummary.routing,
                        context = context,
                    )
                }
                if (isClearingPhoneStoredFiles) {
                    Text(
                        stringResource(R.string.transfer_manage_clearing_phone_files),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                OutlinedButton(
                    onClick = {
                        coroutineScope.launch {
                            onIsClearingPhoneStoredFilesChange(true)
                            val result =
                                withContext(Dispatchers.IO) {
                                    clearPhoneStoredFiles(
                                        context = context,
                                        clearPoi = true,
                                        clearRouting = false,
                                    )
                                }
                            removeClearedGeneratedFilesFromSelection(
                                context = context,
                                viewModel = viewModel,
                                uiState = uiState,
                                removedFileNames = result.removedFileNames,
                            )
                            onRefreshRequested()
                            onIsClearingPhoneStoredFilesChange(false)
                            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled =
                        !uiLocked &&
                            !isLoadingPhoneStoredFiles &&
                            !isClearingPhoneStoredFiles &&
                            phoneStoredFilesSummary.poi.fileCount > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.transfer_manage_clear_poi))
                }
                OutlinedButton(
                    onClick = {
                        coroutineScope.launch {
                            onIsClearingPhoneStoredFilesChange(true)
                            val result =
                                withContext(Dispatchers.IO) {
                                    clearPhoneStoredFiles(
                                        context = context,
                                        clearPoi = false,
                                        clearRouting = true,
                                    )
                                }
                            removeClearedGeneratedFilesFromSelection(
                                context = context,
                                viewModel = viewModel,
                                uiState = uiState,
                                removedFileNames = result.removedFileNames,
                            )
                            onRefreshRequested()
                            onIsClearingPhoneStoredFilesChange(false)
                            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled =
                        !uiLocked &&
                            !isLoadingPhoneStoredFiles &&
                            !isClearingPhoneStoredFiles &&
                            phoneStoredFilesSummary.routing.fileCount > 0,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.transfer_manage_clear_routing))
                }
                Button(
                    onClick = {
                        coroutineScope.launch {
                            onIsClearingPhoneStoredFilesChange(true)
                            val result =
                                withContext(Dispatchers.IO) {
                                    clearPhoneStoredFiles(
                                        context = context,
                                        clearPoi = true,
                                        clearRouting = true,
                                    )
                                }
                            removeClearedGeneratedFilesFromSelection(
                                context = context,
                                viewModel = viewModel,
                                uiState = uiState,
                                removedFileNames = result.removedFileNames,
                            )
                            onRefreshRequested()
                            onIsClearingPhoneStoredFilesChange(false)
                            Toast.makeText(context, result.message, Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled =
                        !uiLocked &&
                            !isLoadingPhoneStoredFiles &&
                            !isClearingPhoneStoredFiles &&
                            (
                                phoneStoredFilesSummary.poi.fileCount > 0 ||
                                    phoneStoredFilesSummary.routing.fileCount > 0
                            ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.transfer_manage_clear_all))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isClearingPhoneStoredFiles,
            ) {
                Text(stringResource(R.string.common_action_close))
            }
        },
    )
}

@Composable
internal fun FilePickerQuickGuideDialog(
    adaptive: CompanionAdaptiveSpec,
    mode: QuickGuideMode,
    onDismiss: () -> Unit,
) {
    val pages =
        remember(mode) {
            quickGuidePages(mode)
        }
    var pageIndex by rememberSaveable { mutableStateOf(0) }
    var showLiveTrackingPrivacyDialog by rememberSaveable { mutableStateOf(false) }
    var showLiveTrackingContactDialog by rememberSaveable { mutableStateOf(false) }
    val page = pages[pageIndex]
    val isWelcomePage = mode == QuickGuideMode.GENERAL
    val dialogTitle = stringResource(quickGuideDialogTitleResId(mode))
    val showBodyTitle = !isWelcomePage && pages.size > 1
    val titleHeight =
        when {
            isWelcomePage -> 88.dp
            mode == QuickGuideMode.LIVE_TRACKING -> 88.dp
            pages.size > 1 -> 72.dp
            else -> 48.dp
        }
    val bodyMaxHeight =
        if (isWelcomePage) {
            adaptive.quickGuideDialogMaxHeight.coerceAtMost(360.dp)
        } else {
            adaptive.quickGuideDialogMaxHeight
        }
    val bodyScrollState = rememberScrollState()
    val density = LocalDensity.current
    val pageSwipeThresholdPx = with(density) { QUICK_GUIDE_PAGE_SWIPE_THRESHOLD_DP.dp.toPx() }
    val pageSwipeModifier =
        if (pages.size > 1) {
            Modifier.pointerInput(pages.size, pageIndex) {
                var horizontalDragTotal = 0f
                detectHorizontalDragGestures(
                    onDragStart = { horizontalDragTotal = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        horizontalDragTotal += dragAmount
                        change.consume()
                    },
                    onDragEnd = {
                        when {
                            horizontalDragTotal < -pageSwipeThresholdPx && pageIndex < pages.lastIndex -> {
                                pageIndex += 1
                            }

                            horizontalDragTotal > pageSwipeThresholdPx && pageIndex > 0 -> {
                                pageIndex -= 1
                            }
                        }
                    },
                    onDragCancel = { horizontalDragTotal = 0f },
                )
            }
        } else {
            Modifier
        }
    LaunchedEffect(mode, pageIndex) {
        bodyScrollState.scrollTo(0)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = titleHeight),
                contentAlignment =
                    if (isWelcomePage) {
                        Alignment.Center
                    } else {
                        Alignment.TopStart
                    },
            ) {
                if (isWelcomePage) {
                    Text(
                        text = stringResource(page.titleResId),
                        modifier = Modifier.fillMaxWidth(),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = dialogTitle,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                            )
                            if (mode == QuickGuideMode.LIVE_TRACKING) {
                                IconButton(onClick = { showLiveTrackingPrivacyDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Filled.Gavel,
                                        contentDescription = stringResource(R.string.settings_privacy_policy_title),
                                    )
                                }
                                IconButton(onClick = { showLiveTrackingContactDialog = true }) {
                                    Icon(
                                        imageVector = Icons.Filled.ContactMail,
                                        contentDescription =
                                            stringResource(
                                                R.string.settings_contact_contributions_title,
                                            ),
                                    )
                                }
                            }
                        }
                        if (pages.size > 1 && mode != QuickGuideMode.LIVE_TRACKING) {
                            Text(
                                stringResource(R.string.quick_guide_step, pageIndex + 1, pages.size),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .then(pageSwipeModifier)
                        .fillMaxWidth()
                        .heightIn(max = bodyMaxHeight),
                verticalArrangement = Arrangement.spacedBy(if (isWelcomePage) 8.dp else 12.dp),
            ) {
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                ) {
                    Column(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(end = 10.dp)
                                .verticalScroll(bodyScrollState),
                        verticalArrangement = Arrangement.spacedBy(if (isWelcomePage) 10.dp else 12.dp),
                    ) {
                        if (showBodyTitle) {
                            Text(
                                text = stringResource(page.titleResId),
                                modifier = Modifier.fillMaxWidth(),
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Start,
                            )
                        }
                        page.intro?.let { intro ->
                            when (intro) {
                                QuickGuideIntro.WelcomeDownload -> WelcomeWatchDownloadIntroText()
                                is QuickGuideIntro.Text -> {
                                    Text(
                                        text = stringResource(intro.textResId),
                                        modifier = Modifier.fillMaxWidth(),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign =
                                            if (isWelcomePage) {
                                                TextAlign.Center
                                            } else {
                                                TextAlign.Start
                                            },
                                    )
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            page.lines.forEach { line ->
                                QuickGuideLineText(line = line)
                            }
                        }
                    }
                    PageScrollbar(
                        scrollState = bodyScrollState,
                        modifier =
                            Modifier
                                .align(Alignment.CenterEnd)
                                .fillMaxHeight(),
                    )
                }
                if (pages.size > 1) {
                    QuickGuidePageIndicator(
                        pageCount = pages.size,
                        selectedPage = pageIndex,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.common_action_close))
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pages.size > 1) {
                    TextButton(
                        onClick = { pageIndex -= 1 },
                        enabled = pageIndex > 0,
                    ) {
                        Text(stringResource(R.string.common_action_back))
                    }
                }
                Button(
                    onClick = {
                        if (pageIndex == pages.lastIndex) {
                            onDismiss()
                        } else {
                            pageIndex += 1
                        }
                    },
                ) {
                    Text(
                        stringResource(
                            if (pageIndex == pages.lastIndex) {
                                R.string.common_action_done
                            } else {
                                R.string.common_action_next
                            },
                        ),
                    )
                }
            }
        },
    )

    if (showLiveTrackingPrivacyDialog) {
        LiveTrackingPrivacyPolicyDialog(
            onDismiss = { showLiveTrackingPrivacyDialog = false },
        )
    }
    if (showLiveTrackingContactDialog) {
        LiveTrackingContactDialog(
            onDismiss = { showLiveTrackingContactDialog = false },
        )
    }
}

@Composable
internal fun WhatsNewDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val releaseHistory = remember { whatsNewReleaseHistory }
    val scrollState = rememberScrollState()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = stringResource(R.string.whats_new_title),
                    style = MaterialTheme.typography.headlineSmall,
                )
            }
        },
        text = {
            Column(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text =
                        stringResource(
                            R.string.whats_new_installed_version,
                            BuildConfig.VERSION_NAME,
                        ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                releaseHistory.forEach { release ->
                    Text(
                        text = stringResource(R.string.whats_new_release_version, release.versionName),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    WhatsNewReleaseSection(
                        titleResId = R.string.whats_new_phone_section_title,
                        icon = Icons.Filled.PhoneAndroid,
                        changes = stringArrayResource(release.phoneChangesResId).asList(),
                    )
                    WhatsNewReleaseSection(
                        titleResId = R.string.whats_new_watch_section_title,
                        icon = Icons.Filled.Watch,
                        changes = stringArrayResource(release.watchChangesResId).asList(),
                    )
                }
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(R.string.whats_new_review_message),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.whats_new_feature_request_message),
                    style = MaterialTheme.typography.bodySmall,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { openPhoneAppPlayStore(context) }) {
                        Text(stringResource(R.string.whats_new_review_action))
                    }
                    TextButton(onClick = { openFeatureRequestEmail(context) }) {
                        Text(stringResource(R.string.whats_new_feature_request_action))
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text(stringResource(R.string.common_action_close))
                }
            }
        },
    )
}

private const val QUICK_GUIDE_PAGE_SWIPE_THRESHOLD_DP = 64

private fun quickGuidePages(mode: QuickGuideMode): List<QuickGuidePage> =
    when (mode) {
        QuickGuideMode.GENERAL ->
            listOf(
                QuickGuidePage(
                    titleResId = R.string.quick_guide_general_title,
                    intro = QuickGuideIntro.WelcomeDownload,
                    lines =
                        listOf(
                            QuickGuideLine.WelcomeSendToWatch,
                            QuickGuideLine.WelcomeLiveTracking,
                            QuickGuideLine.WelcomeOffline,
                            QuickGuideLine.BookIcon,
                        ),
                ),
            )

        QuickGuideMode.TRANSFER ->
            listOf(
                QuickGuidePage(
                    titleResId = R.string.quick_guide_transfer_files_title,
                    lines =
                        listOf(
                            QuickGuideLine.Text(R.string.quick_guide_transfer_files_download),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_files_select),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_files_map),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_files_poi),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_files_gpx),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_files_routing),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_files_elevation),
                        ),
                ),
                QuickGuidePage(
                    titleResId = R.string.quick_guide_transfer_watch_title,
                    lines =
                        listOf(
                            QuickGuideLine.Text(R.string.quick_guide_transfer_watch_open),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_watch_large_files),
                            QuickGuideLine.StayOpen,
                            QuickGuideLine.Text(R.string.quick_guide_transfer_watch_bluetooth),
                        ),
                ),
                QuickGuidePage(
                    titleResId = R.string.quick_guide_transfer_areas_title,
                    lines =
                        listOf(
                            QuickGuideLine.Text(R.string.quick_guide_transfer_areas_choose),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_areas_poi),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_areas_routing),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_areas_map),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_areas_refresh),
                        ),
                ),
                QuickGuidePage(
                    titleResId = R.string.quick_guide_transfer_send_title,
                    lines =
                        listOf(
                            QuickGuideLine.Text(R.string.quick_guide_transfer_send_close),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_send_resume),
                            QuickGuideLine.Text(R.string.quick_guide_transfer_send_history),
                        ),
                ),
            )

        QuickGuideMode.LIVE_TRACKING ->
            listOf(
                QuickGuidePage(
                    titleResId = R.string.quick_guide_live_tracking_start_title,
                    intro = QuickGuideIntro.Text(R.string.quick_guide_live_tracking_start_intro),
                    lines =
                        listOf(
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_start_setup),
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_start_group),
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_start_options),
                        ),
                ),
                QuickGuidePage(
                    titleResId = R.string.quick_guide_live_tracking_updates_title,
                    lines =
                        listOf(
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_updates_plan),
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_updates_start),
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_updates_change),
                        ),
                ),
                QuickGuidePage(
                    titleResId = R.string.quick_guide_live_tracking_links_title,
                    lines =
                        listOf(
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_links_participant),
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_links_group),
                            QuickGuideLine.Text(R.string.quick_guide_live_tracking_links_share),
                        ),
                ),
            )

        QuickGuideMode.MAP_LEGEND ->
            listOf(
                QuickGuidePage(
                    titleResId = R.string.quick_guide_map_legend_title,
                    intro = QuickGuideIntro.Text(R.string.quick_guide_map_legend_intro),
                    lines =
                        listOf(
                            QuickGuideLine.Text(R.string.quick_guide_map_legend_select),
                            QuickGuideLine.Text(R.string.quick_guide_map_legend_reference),
                            QuickGuideLine.Text(R.string.quick_guide_map_legend_external),
                        ),
                ),
            )
    }
