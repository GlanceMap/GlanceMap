package com.glancemap.glancemapcompanionapp.filepicker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.glancemap.glancemapcompanionapp.brouter.RoutingDownloadDialog
import com.glancemap.glancemapcompanionapp.layout.CompanionAdaptiveSpec
import com.glancemap.glancemapcompanionapp.refuges.RefugesImportDialog
import com.glancemap.glancemapcompanionapp.transfer.FileTransferViewModel
import com.glancemap.glancemapcompanionapp.transfer.GeneratedPhoneFile

/** Which of the companion screen's dialogs is open; any page may open one. */
@Stable
internal class CompanionDialogsState(
    launchDialog: CompanionLaunchDialog?,
) {
    var showCancel by mutableStateOf(false)
    var quickGuideMode by mutableStateOf(QuickGuideMode.TRANSFER)
    var showHowTo by mutableStateOf(false)
    var showWelcome by mutableStateOf(launchDialog == CompanionLaunchDialog.WELCOME)
    var showWhatsNew by mutableStateOf(launchDialog == CompanionLaunchDialog.WHATS_NEW)
    var showDebug by mutableStateOf(false)
    var showRefuges by mutableStateOf(false)
        private set
    var showRouting by mutableStateOf(false)
        private set

    /** Opened from the Library's POIs tab: the file only has to land there, nothing is sent to the watch. */
    var poiDownloadForLibrary by mutableStateOf(false)
        private set

    /** Set when the user opens a download, not when a rotation brings it back with its progress. */
    private var clearOldProgress = false

    fun openPoiDownload(forLibrary: Boolean) {
        poiDownloadForLibrary = forLibrary
        clearOldProgress = true
        showRefuges = true
    }

    fun openRoutingDownload() {
        clearOldProgress = true
        showRouting = true
    }

    fun closeDownloads() {
        showRefuges = false
        showRouting = false
    }

    /** True once after the user opened a download, whose progress from last time must then be cleared. */
    fun takeClearOldProgress(): Boolean = clearOldProgress.also { clearOldProgress = false }

    fun openGuide(mode: QuickGuideMode) {
        quickGuideMode = mode
        showHowTo = true
    }

    companion object {
        /**
         * Reopens the dialog that was open when the phone rotated or folded, with what was typed in it. [launch]
         * still opens its own dialog, so What's new also shows when an update restarts the app with saved state.
         */
        fun saver(launch: CompanionLaunchDialog?): Saver<CompanionDialogsState, Any> =
            listSaver(
                save = { state ->
                    listOf(
                        state.showRefuges,
                        state.poiDownloadForLibrary,
                        state.showRouting,
                        state.showDebug,
                        state.showWelcome,
                        state.showWhatsNew,
                        state.showHowTo,
                        state.quickGuideMode,
                    )
                },
                restore = { saved ->
                    CompanionDialogsState(launch).apply {
                        showRefuges = saved[0] as Boolean
                        poiDownloadForLibrary = saved[1] as Boolean
                        showRouting = saved[2] as Boolean
                        showDebug = saved[3] as Boolean
                        showWelcome = showWelcome || saved[4] as Boolean
                        showWhatsNew = showWhatsNew || saved[5] as Boolean
                        showHowTo = saved[6] as Boolean
                        quickGuideMode = saved[7] as QuickGuideMode
                    }
                },
            )
    }
}

@Composable
internal fun rememberCompanionDialogsState(launch: CompanionLaunchDialog?): CompanionDialogsState =
    rememberSaveable(launch, saver = CompanionDialogsState.saver(launch)) {
        CompanionDialogsState(launch)
    }

/** The dialogs drawn above every page of the companion screen. */
@Composable
internal fun CompanionDialogsHost(
    dialogs: CompanionDialogsState,
    viewModel: FileTransferViewModel,
    adaptive: CompanionAdaptiveSpec,
    saveGeneratedFilesOnPhone: (List<GeneratedPhoneFile>) -> Unit,
) {
    CompanionInfoDialogs(dialogs, viewModel, adaptive)
    CompanionDownloadDialogs(dialogs, viewModel, adaptive, saveGeneratedFilesOnPhone)
}

@Composable
private fun CompanionInfoDialogs(
    dialogs: CompanionDialogsState,
    viewModel: FileTransferViewModel,
    adaptive: CompanionAdaptiveSpec,
) {
    val context = LocalContext.current
    if (dialogs.showDebug) {
        val debugCaptureState by viewModel.debugCaptureState.collectAsStateWithLifecycle()
        DebugCaptureDialog(
            context = context,
            viewModel = viewModel,
            debugCaptureState = debugCaptureState,
            onDismiss = { dialogs.showDebug = false },
        )
    }

    if (dialogs.showWelcome) {
        CompanionWelcomeDialog(
            onDismiss = {
                markCompanionWelcomeDismissed(context)
                dialogs.showWelcome = false
            },
        )
    } else if (dialogs.showHowTo) {
        FilePickerQuickGuideDialog(
            adaptive = adaptive,
            mode = dialogs.quickGuideMode,
            onDismiss = { dialogs.showHowTo = false },
        )
    }

    if (dialogs.showWhatsNew) {
        WhatsNewDialog(onDismiss = { dialogs.showWhatsNew = false })
    }

    if (dialogs.showCancel) {
        CancelTransferDialog(
            onConfirm = {
                viewModel.cancelTransfer()
                dialogs.showCancel = false
            },
            onDismiss = { dialogs.showCancel = false },
        )
    }
}

@Composable
private fun CompanionDownloadDialogs(
    dialogs: CompanionDialogsState,
    viewModel: FileTransferViewModel,
    adaptive: CompanionAdaptiveSpec,
    saveGeneratedFilesOnPhone: (List<GeneratedPhoneFile>) -> Unit,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(dialogs.showRefuges, dialogs.showRouting) {
        if (!dialogs.showRefuges && !dialogs.showRouting) return@LaunchedEffect
        if (dialogs.takeClearOldProgress()) {
            if (dialogs.showRefuges) viewModel.resetPoiImportProgress()
            if (dialogs.showRouting) viewModel.resetRoutingDownloadProgress()
        }
        viewModel.findWatchNodes()
    }

    LaunchedEffect(dialogs.showRefuges, dialogs.showRouting, uiState.selectedWatch?.id) {
        if (!dialogs.showRefuges && !dialogs.showRouting) return@LaunchedEffect
        if (uiState.selectedWatch != null) {
            viewModel.refreshWatchInstalledMaps(
                context = context,
                showToastIfUnavailable = false,
            )
        }
    }

    if (dialogs.showRefuges) {
        RefugesDialog(dialogs, viewModel, adaptive, saveGeneratedFilesOnPhone)
    }
    if (dialogs.showRouting) {
        RoutingDialog(dialogs, viewModel, adaptive, saveGeneratedFilesOnPhone)
    }
}

@Composable
private fun RefugesDialog(
    dialogs: CompanionDialogsState,
    viewModel: FileTransferViewModel,
    adaptive: CompanionAdaptiveSpec,
    saveGeneratedFilesOnPhone: (List<GeneratedPhoneFile>) -> Unit,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isImportingRefuges by viewModel.isImportingRefuges.collectAsStateWithLifecycle()
    val poiImportProgress by viewModel.poiImportProgress.collectAsStateWithLifecycle()
    val lastRefugesRequest by viewModel.lastRefugesRequest.collectAsStateWithLifecycle()
    val refugesRegionPresets by viewModel.refugesRegionPresets.collectAsStateWithLifecycle()
    val useDetailedRefugesRegionPresets by viewModel.useDetailedRefugesRegionPresets.collectAsStateWithLifecycle()
    val watchInstalledMaps by viewModel.watchInstalledMaps.collectAsStateWithLifecycle()
    val watchInstalledCoverageAreas by viewModel.watchInstalledCoverageAreas.collectAsStateWithLifecycle()
    val isLoadingWatchInstalledMaps by viewModel.isLoadingWatchInstalledMaps.collectAsStateWithLifecycle()
    val watchInstalledMapsStatusMessage by viewModel.watchInstalledMapsStatusMessage.collectAsStateWithLifecycle()
    val lastImportedPoiFile by viewModel.lastImportedPoiFile.collectAsStateWithLifecycle()
    RefugesImportDialog(
        context = context,
        adaptive = adaptive,
        viewModel = viewModel,
        uiState = uiState,
        isImportingRefuges = isImportingRefuges,
        poiImportProgress = poiImportProgress,
        lastRefugesRequest = lastRefugesRequest,
        refugesRegionPresets = refugesRegionPresets,
        useDetailedRefugesRegionPresets = useDetailedRefugesRegionPresets,
        onUseDetailedRefugesRegionPresetsChange = { enabled ->
            viewModel.setUseDetailedRefugesRegionPresets(context, enabled)
        },
        watchInstalledMaps = watchInstalledMaps,
        watchInstalledCoverageAreas = watchInstalledCoverageAreas,
        isLoadingWatchInstalledMaps = isLoadingWatchInstalledMaps,
        watchInstalledMapsStatusMessage = watchInstalledMapsStatusMessage,
        lastImportedPoiFile = lastImportedPoiFile,
        saveGeneratedFilesOnPhone = saveGeneratedFilesOnPhone,
        forLibrary = dialogs.poiDownloadForLibrary,
        onDismiss = dialogs::closeDownloads,
    )
}

@Composable
private fun RoutingDialog(
    dialogs: CompanionDialogsState,
    viewModel: FileTransferViewModel,
    adaptive: CompanionAdaptiveSpec,
    saveGeneratedFilesOnPhone: (List<GeneratedPhoneFile>) -> Unit,
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isDownloadingRouting by viewModel.isDownloadingRouting.collectAsStateWithLifecycle()
    val routingDownloadProgress by viewModel.routingDownloadProgress.collectAsStateWithLifecycle()
    val watchInstalledMaps by viewModel.watchInstalledMaps.collectAsStateWithLifecycle()
    val watchInstalledCoverageAreas by viewModel.watchInstalledCoverageAreas.collectAsStateWithLifecycle()
    val isLoadingWatchInstalledMaps by viewModel.isLoadingWatchInstalledMaps.collectAsStateWithLifecycle()
    val watchInstalledMapsStatusMessage by viewModel.watchInstalledMapsStatusMessage.collectAsStateWithLifecycle()
    val lastRoutingDownloadedFiles by viewModel.lastRoutingDownloadedFiles.collectAsStateWithLifecycle()
    RoutingDownloadDialog(
        context = context,
        adaptive = adaptive,
        viewModel = viewModel,
        uiState = uiState,
        isDownloadingRouting = isDownloadingRouting,
        routingDownloadProgress = routingDownloadProgress,
        watchInstalledMaps = watchInstalledMaps,
        watchInstalledCoverageAreas = watchInstalledCoverageAreas,
        isLoadingWatchInstalledMaps = isLoadingWatchInstalledMaps,
        watchInstalledMapsStatusMessage = watchInstalledMapsStatusMessage,
        lastRoutingDownloadedFiles = lastRoutingDownloadedFiles,
        saveGeneratedFilesOnPhone = saveGeneratedFilesOnPhone,
        onDismiss = dialogs::closeDownloads,
    )
}
