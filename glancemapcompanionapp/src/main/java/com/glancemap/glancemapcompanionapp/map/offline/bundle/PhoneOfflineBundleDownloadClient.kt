package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleDownloadState
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleOperation
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleOperationStatus
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleOperationStore
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundlePhase
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleProgress
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleRefreshForces
import com.glancemap.glancemapcompanionapp.map.offline.bundle.PhoneOfflineBundleSelection
import com.glancemap.glancemapcompanionapp.map.offline.bundle.refreshForces
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

internal object PhoneOfflineBundleDownloadRuntime {
    private val mutableState = MutableStateFlow<PhoneOfflineBundleDownloadState>(PhoneOfflineBundleDownloadState.Idle)
    val state: StateFlow<PhoneOfflineBundleDownloadState> = mutableState.asStateFlow()

    fun initialize(
        operation: PhoneOfflineBundleOperation?,
        context: Context,
    ) {
        if (mutableState.value !is PhoneOfflineBundleDownloadState.Idle) return
        operation?.currentSelection()?.let { selection ->
            val progress =
                PhoneOfflineBundleProgress(
                    phase = PhoneOfflineBundlePhase.DOWNLOADING_MAP,
                    detail = context.getString(R.string.bundle_notification_preparing_value, selection.area.region),
                )
            mutableState.value =
                when (operation.status) {
                    PhoneOfflineBundleOperationStatus.RUNNING ->
                        PhoneOfflineBundleDownloadState.Downloading(selection.area.id, progress)
                    PhoneOfflineBundleOperationStatus.PAUSED ->
                        PhoneOfflineBundleDownloadState.Paused(selection.area.id, progress)
                }
        }
    }

    fun publish(downloadState: PhoneOfflineBundleDownloadState) {
        mutableState.value = downloadState
    }
}

internal class PhoneOfflineBundleDownloadClient(
    context: Context,
) : PhoneOfflineBundleDownloads {
    private val applicationContext = context.applicationContext
    private val operationStore = PhoneOfflineBundleOperationStore(applicationContext)

    init {
        PhoneOfflineBundleDownloadRuntime.initialize(operationStore.load(), applicationContext)
    }

    override fun start(selection: PhoneOfflineBundleSelection) {
        start(listOf(selection))
    }

    override fun start(
        selections: List<PhoneOfflineBundleSelection>,
        refreshForces: List<PhoneOfflineBundleRefreshForces>,
    ) {
        if (selections.isEmpty() || PhoneOfflineBundleDownloadRuntime.state.value.isRunning()) return
        val normalizedForces =
            selections.indices.map { index ->
                refreshForces.getOrNull(index) ?: PhoneOfflineBundleRefreshForces()
            }
        val existing = operationStore.load()
        val operation =
            if (existing != null && existing.canResumeSameOperation(selections, normalizedForces)) {
                existing.copy(status = PhoneOfflineBundleOperationStatus.RUNNING)
            } else {
                PhoneOfflineBundleOperation(
                    selections = selections,
                    refreshForces = normalizedForces,
                )
            }
        operationStore.save(operation)
        PhoneOfflineBundleDownloadRuntime.publish(operation.asInitialState(applicationContext))
        PhoneOfflineBundleDownloadService.start(applicationContext)
    }

    override fun pausedSelection(): PhoneOfflineBundleSelection? =
        operationStore
            .load()
            ?.takeIf {
                it.status ==
                    PhoneOfflineBundleOperationStatus.PAUSED
            }?.currentSelection()

    @Suppress("ReturnCount") // Keeps the existing early exits unchanged.
    override fun updatePausedSelection(selection: PhoneOfflineBundleSelection): PhoneOfflineBundleSelection? {
        val operation = operationStore.load() ?: return null
        val updated = operation.withUpdatedCurrentSelection(selection)
        if (updated == operation) return null
        operationStore.save(updated)
        return updated.currentSelection()
    }

    override fun hasSavedOperation(): Boolean = operationStore.load() != null

    override fun pause() = PhoneOfflineBundleDownloadService.requestPause(applicationContext)

    override fun stop() = PhoneOfflineBundleDownloadService.requestStop(applicationContext)

    override fun cancel() = PhoneOfflineBundleDownloadService.requestCancel(applicationContext)

    override fun resume() {
        val operation = operationStore.load() ?: return
        if (operation.currentSelection()?.canDownload != true) return
        val resumed = operation.copy(status = PhoneOfflineBundleOperationStatus.RUNNING)
        operationStore.save(resumed)
        PhoneOfflineBundleDownloadRuntime.publish(resumed.asInitialState(applicationContext))
        PhoneOfflineBundleDownloadService.start(applicationContext)
    }

    override fun resumeIfNeeded() {
        if (operationStore.load()?.status == PhoneOfflineBundleOperationStatus.RUNNING) {
            PhoneOfflineBundleDownloadService.start(applicationContext)
        }
    }
}
