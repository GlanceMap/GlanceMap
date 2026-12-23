package com.glancemap.glancemapcompanionapp.filepicker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    var showRouting by mutableStateOf(false)

    /** Opened from the Library's POIs tab: the file only has to land there, nothing is sent to the watch. */
    var poiDownloadForLibrary by mutableStateOf(false)
        private set

    fun openPoiDownload(forLibrary: Boolean) {
        poiDownloadForLibrary = forLibrary
        showRefuges = true
    }

    fun openGuide(mode: QuickGuideMode) {
        quickGuideMode = mode
        showHowTo = true
    }
}

@Composable
internal fun rememberCompanionDialogsState(launch: CompanionLaunchDialog?): CompanionDialogsState =
    remember(launch) {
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
        if (dialogs.showRefuges) {
            viewModel.resetPoiImportProgress()
        }
        if (dialogs.showRouting) {
            viewModel.resetRoutingDownloadProgress()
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
        onDismiss = { dialogs.showRefuges = false },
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
        onDismiss = { dialogs.showRouting = false },
    )
}
