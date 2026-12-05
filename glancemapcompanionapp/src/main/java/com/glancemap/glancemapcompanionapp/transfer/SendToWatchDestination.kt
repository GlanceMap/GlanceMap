package com.glancemap.glancemapcompanionapp.transfer

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.filepicker.CompanionPageHeader
import com.glancemap.glancemapcompanionapp.filepicker.FilePickerDownloadSection
import com.glancemap.glancemapcompanionapp.filepicker.FilePickerHistorySection
import com.glancemap.glancemapcompanionapp.filepicker.FilePickerTransferSection
import com.glancemap.glancemapcompanionapp.filepicker.ManagePhoneFilesDialog
import com.glancemap.glancemapcompanionapp.filepicker.PageScrollbar
import com.glancemap.glancemapcompanionapp.filepicker.SectionCard
import com.glancemap.glancemapcompanionapp.filepicker.emptyPhoneStoredFilesSummary
import com.glancemap.glancemapcompanionapp.filepicker.loadPhoneStoredFilesSummary
import com.glancemap.glancemapcompanionapp.filepicker.rememberMapDownloadSources
import com.glancemap.glancemapcompanionapp.layout.CompanionAdaptiveSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Send to watch's own menus, scroll positions and phone storage summary, kept while other pages are open. */
@Stable
internal class SendToWatchState(
    /** Outlives the page, so clearing phone files finishes even if the page is left meanwhile. */
    val coroutineScope: CoroutineScope,
    val pageScrollState: ScrollState,
    val historyListState: LazyListState,
) {
    var showManagePhoneFiles by mutableStateOf(false)
    var showMapSourcesMenu by mutableStateOf(false)
    var showRefugesMenu by mutableStateOf(false)
    var showRoutingMenu by mutableStateOf(false)
    var phoneStoredFilesSummary by mutableStateOf(emptyPhoneStoredFilesSummary())
    var isLoadingPhoneStoredFiles by mutableStateOf(false)
    var isClearingPhoneStoredFiles by mutableStateOf(false)
    var phoneStoredFilesRefreshToken by mutableIntStateOf(0)
}

@Composable
internal fun rememberSendToWatchState(viewModel: FileTransferViewModel): SendToWatchState {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val pageScrollState = rememberScrollState()
    val historyListState = rememberLazyListState()
    val state =
        remember(coroutineScope, pageScrollState, historyListState) {
            SendToWatchState(coroutineScope, pageScrollState, historyListState)
        }
    LaunchedEffect(state.showManagePhoneFiles, state.phoneStoredFilesRefreshToken) {
        if (!state.showManagePhoneFiles) return@LaunchedEffect
        state.isLoadingPhoneStoredFiles = true
        state.phoneStoredFilesSummary =
            withContext(Dispatchers.IO) {
                loadPhoneStoredFilesSummary(context)
            }
        state.isLoadingPhoneStoredFiles = false
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(uiState.history.firstOrNull()?.id) {
        if (uiState.history.isNotEmpty()) {
            historyListState.scrollToItem(0)
        }
    }
    return state
}

/** What Send to watch shows from the screen around it. */
internal data class SendToWatchInputs(
    val adaptive: CompanionAdaptiveSpec,
    val hasNotificationPermission: Boolean,
    val hasBluetoothConnectPermission: Boolean,
)

/** Where Send to watch leads outside its page: back, the file picker, permissions and the shared dialogs. */
internal data class SendToWatchActions(
    val onBack: () -> Unit,
    val onOpenGuide: () -> Unit,
    val onPickFiles: () -> Unit,
    val onRequestMissingPermissions: () -> Unit,
    val onCancelTransfer: () -> Unit,
    val onShowRefuges: () -> Unit,
    val onShowRouting: () -> Unit,
)

/** The transfer state every Send to watch section reads. */
private data class SendToWatchTransfer(
    val viewModel: FileTransferViewModel,
    val adaptive: CompanionAdaptiveSpec,
    val uiState: FileTransferUiState,
    val uiLocked: Boolean,
)

@Composable
internal fun ColumnScope.SendToWatchDestination(
    viewModel: FileTransferViewModel,
    state: SendToWatchState,
    inputs: SendToWatchInputs,
    actions: SendToWatchActions,
) {
    val adaptive = inputs.adaptive
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isImportingRefuges by viewModel.isImportingRefuges.collectAsStateWithLifecycle()
    val isDownloadingRouting by viewModel.isDownloadingRouting.collectAsStateWithLifecycle()
    val uiLocked = uiState.isTransferring || uiState.isPaused || isImportingRefuges || isDownloadingRouting
    val transfer = SendToWatchTransfer(viewModel, adaptive, uiState, uiLocked)

    CompanionPageHeader(
        adaptive = adaptive,
        title = stringResource(R.string.transfer_title_send_to_watch),
        onBack = actions.onBack,
        onOpenHelp = actions.onOpenGuide,
    )

    if (state.showManagePhoneFiles) {
        ManagePhoneFilesDialog(
            context = context,
            viewModel = viewModel,
            uiState = uiState,
            uiLocked = uiLocked,
            isLoadingPhoneStoredFiles = state.isLoadingPhoneStoredFiles,
            isClearingPhoneStoredFiles = state.isClearingPhoneStoredFiles,
            onIsClearingPhoneStoredFilesChange = { state.isClearingPhoneStoredFiles = it },
            phoneStoredFilesSummary = state.phoneStoredFilesSummary,
            onRefreshRequested = { state.phoneStoredFilesRefreshToken += 1 },
            onDismiss = { state.showManagePhoneFiles = false },
            coroutineScope = state.coroutineScope,
        )
    }

    Spacer(modifier = Modifier.height(adaptive.titleGap))

    Box(
        modifier =
            Modifier
                .weight(1f)
                .fillMaxWidth(),
    ) {
        SendToWatchSections(transfer, state, inputs, actions)
        if (adaptive.enablePageScroll) {
            PageScrollbar(
                scrollState = state.pageScrollState,
                modifier =
                    Modifier
                        .align(Alignment.CenterEnd)
                        .fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun SendToWatchSections(
    transfer: SendToWatchTransfer,
    state: SendToWatchState,
    inputs: SendToWatchInputs,
    actions: SendToWatchActions,
) {
    val adaptive = transfer.adaptive
    Column(
        modifier =
            if (adaptive.enablePageScroll) {
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(state.pageScrollState)
                    .padding(end = 10.dp)
            } else {
                Modifier.fillMaxWidth()
            },
    ) {
        SendToWatchDownloads(transfer, state, inputs, actions)
        Spacer(modifier = Modifier.height(adaptive.sectionGap))
        SendToWatchFiles(transfer, actions.onPickFiles)
        Spacer(modifier = Modifier.height(adaptive.sectionGap))
        SendToWatchWatches(transfer)
        Spacer(modifier = Modifier.height(adaptive.sectionGap))
        SendToWatchTransferProgress(transfer, actions.onCancelTransfer)
        Spacer(modifier = Modifier.height(adaptive.sectionGap))
        FilePickerHistorySection(
            adaptive = adaptive,
            uiState = transfer.uiState,
            historyListState = state.historyListState,
            onClearHistory = { transfer.viewModel.clearHistory() },
        )
    }
}

@Composable
private fun SendToWatchDownloads(
    transfer: SendToWatchTransfer,
    state: SendToWatchState,
    inputs: SendToWatchInputs,
    actions: SendToWatchActions,
) {
    val context = LocalContext.current
    val viewModel = transfer.viewModel
    val lastRefugesRequest by viewModel.lastRefugesRequest.collectAsStateWithLifecycle()
    val lastRoutingRequest by viewModel.lastRoutingRequest.collectAsStateWithLifecycle()
    FilePickerDownloadSection(
        context = context,
        adaptive = transfer.adaptive,
        uiLocked = transfer.uiLocked,
        hasNotificationPermission = inputs.hasNotificationPermission,
        hasBluetoothConnectPermission = inputs.hasBluetoothConnectPermission,
        canRefreshLastRefuges = lastRefugesRequest?.bbox?.isNotBlank() == true,
        canRefreshLastRouting = lastRoutingRequest?.bbox?.isNotBlank() == true,
        mapDownloadSources = rememberMapDownloadSources(),
        showMapSourcesMenu = state.showMapSourcesMenu,
        onShowMapSourcesMenuChange = { state.showMapSourcesMenu = it },
        showRefugesMenu = state.showRefugesMenu,
        onShowRefugesMenuChange = { state.showRefugesMenu = it },
        showRoutingMenu = state.showRoutingMenu,
        onShowRoutingMenuChange = { state.showRoutingMenu = it },
        onRequestMissingPermissions = actions.onRequestMissingPermissions,
        onShowManagePhoneFiles = { state.showManagePhoneFiles = true },
        onShowRefugesDialog = actions.onShowRefuges,
        onShowRoutingDialog = actions.onShowRouting,
        onRefreshLastRefuges = {
            viewModel.refreshLastRefuges(
                context = context,
                appendToSelection = true,
            )
        },
        onRefreshLastRouting = {
            viewModel.refreshLastRouting(
                context = context,
                appendToSelection = true,
            )
        },
    )
}

@Composable
private fun SendToWatchFiles(
    transfer: SendToWatchTransfer,
    onPickFiles: () -> Unit,
) {
    val uiState = transfer.uiState
    SectionCard(
        title = stringResource(R.string.transfer_section_select_files_title),
        headerAction = {
            TextButton(
                onClick = { transfer.viewModel.clearSelectedFiles() },
                enabled = uiState.selectedFileUris.isNotEmpty() && !transfer.uiLocked,
            ) {
                Text(stringResource(R.string.common_action_clear))
            }
        },
        modifier =
            if (transfer.adaptive.useCompactPageLayout) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp)
            } else {
                Modifier.fillMaxWidth()
            },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Button(
                onClick = onPickFiles,
                enabled = !transfer.uiLocked,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.transfer_action_select_files))
            }
            SelectedFilesCompactSummary(
                fileNames = uiState.selectedFileDisplayNames,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun SendToWatchWatches(transfer: SendToWatchTransfer) {
    SectionCard(
        title = stringResource(R.string.transfer_section_select_watch_title),
        headerAction = {
            IconButton(
                onClick = { transfer.viewModel.findWatchNodes() },
                enabled = !transfer.uiLocked,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription =
                        stringResource(
                            R.string.common_refresh_watch_list_content_description,
                        ),
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        modifier =
            if (transfer.adaptive.useCompactPageLayout) {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 110.dp)
            } else {
                Modifier.fillMaxWidth()
            },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (transfer.uiState.availableWatches.isEmpty()) {
                Text(
                    stringResource(R.string.transfer_no_watches_found),
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                SendToWatchWatchButtons(transfer)
            }
        }
    }
}

@Composable
private fun SendToWatchWatchButtons(transfer: SendToWatchTransfer) {
    val context = LocalContext.current
    val uiState = transfer.uiState
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        uiState.availableWatches.forEach { watch ->
            val isSelected = uiState.selectedWatch?.id == watch.id
            Button(
                onClick = { transfer.viewModel.onWatchSelected(context, watch) },
                enabled = !transfer.uiLocked,
                modifier = Modifier.fillMaxWidth(),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor =
                            if (isSelected) {
                                Color(0xFF4CAF50)
                            } else {
                                MaterialTheme.colorScheme.primary
                            },
                    ),
            ) {
                Text(
                    text = watch.displayName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SendToWatchTransferProgress(
    transfer: SendToWatchTransfer,
    onCancelTransfer: () -> Unit,
) {
    val context = LocalContext.current
    val viewModel = transfer.viewModel
    val uiState = transfer.uiState
    val debugCaptureState by viewModel.debugCaptureState.collectAsStateWithLifecycle()
    FilePickerTransferSection(
        adaptive = transfer.adaptive,
        uiState = uiState,
        uiLocked = transfer.uiLocked,
        isAllowedSelection = uiState.selectedFileUris.isNotEmpty(),
        transferSessionActive = uiState.isTransferring || uiState.isPaused,
        cancellingTransfer =
            uiState.statusMessage.contains("Cancelling", ignoreCase = true) ||
                uiState.progressText.contains("Stopping current transfer", ignoreCase = true),
        waitingForReconnect =
            !uiState.isPaused &&
                uiState.progressText.contains("Waiting for watch reconnect", ignoreCase = true),
        debugCaptureState = debugCaptureState,
        onSend = { viewModel.sendFiles(context) },
        onResume = { viewModel.resumeTransfer() },
        onPause = { viewModel.pauseTransfer() },
        onCancelRequested = onCancelTransfer,
    )
}
