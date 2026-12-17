package com.glancemap.glancemapcompanionapp.discovery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class DiscoveredTrailSaveState(
    val saving: Boolean = false,
    val savedTrailIds: Set<String> = emptySet(),
    val message: String? = null,
    val revision: Long = 0,
)

internal data class OfflineTrailsUiState(
    val records: List<OfflinePublishedTrail> = emptyList(),
    val loading: Boolean = false,
    val selectedTrail: PublishedTrail? = null,
    val message: String? = null,
)

internal data class OnlineTrailDetailState(
    val trail: PublishedTrail? = null,
    val loading: Boolean = false,
    val failed: Boolean = false,
    /** Retrying cannot help: the trail is larger than the app can open. */
    val tooLong: Boolean = false,
)

internal class TrailDiscoveryViewModel(
    deps: TrailDiscoveryDependencies,
) : ViewModel() {
    private val preferences = deps.sourceSettings
    private val repositoryFor = deps.repositoryFor
    private val offline = deps.offline
    private val text = deps.text
    private val io = deps.io
    private val mutableSettings = MutableStateFlow(preferences.load())
    val settings = mutableSettings.asStateFlow()
    private var repository = repositoryFor(settings.value)
    val controller = TrailDiscoveryController(viewModelScope) { query, enabled -> repository.discover(query, enabled) }
    val mapSelection = TrailMapSelectionController(viewModelScope) { trail -> repository.detail(trail) }
    private val mutableSave = MutableStateFlow(DiscoveredTrailSaveState())
    val saveState = mutableSave.asStateFlow()
    private val mutableOffline = MutableStateFlow(OfflineTrailsUiState())
    val offlineState = mutableOffline.asStateFlow()
    private var detailJob: Job? = null
    private var onlineDetailJob: Job? = null
    private val mutableOnlineDetail = MutableStateFlow(OnlineTrailDetailState())
    val onlineDetail = mutableOnlineDetail.asStateFlow()

    @Suppress("TooGenericExceptionCaught") // Provider errors are shown without exposing remote details.
    fun openTrail(trail: PublishedTrail) {
        onlineDetailJob?.cancel()
        val needsDetail = !trail.canSave && trail.sources.any { it.provider == TrailProvider.WAYMARKED_TRAILS }
        mutableOnlineDetail.value = OnlineTrailDetailState(trail, loading = needsDetail)
        if (!needsDetail) return
        onlineDetailJob =
            viewModelScope.launch {
                try {
                    val result = repository.detail(trail)
                    mutableOnlineDetail.value = OnlineTrailDetailState(result, failed = !result.canSave)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    val failure = (error as? TrailDiscoveryException)?.failure
                    val tooLong = failure == TrailDiscoveryFailure.RESPONSE_TOO_LARGE
                    mutableOnlineDetail.value = OnlineTrailDetailState(trail, failed = true, tooLong = tooLong)
                }
            }
    }

    fun closeTrail() {
        onlineDetailJob?.cancel()
        mutableOnlineDetail.value = OnlineTrailDetailState()
    }

    init {
        refreshOffline()
    }

    fun saveSettings(next: RouteSourceSettings) {
        closeTrail()
        val previous = settings.value
        val saved = preferences.save(next)
        mutableSettings.value = saved
        if (saved.overpassUrl != previous.overpassUrl || saved.geotrekRegistry != previous.geotrekRegistry) {
            repository = repositoryFor(saved)
        }
        controller.state.value.query
            ?.let { controller.submit(it, saved.enabled) }
    }

    @Suppress("TooGenericExceptionCaught") // Preserve cached records on filesystem failures and allow retry.
    fun refreshOffline() {
        viewModelScope.launch {
            mutableOffline.value = mutableOffline.value.copy(loading = true, message = null)
            try {
                publishOffline(withContext(io) { offline.load() })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableOffline.value =
                    mutableOffline.value.copy(
                        loading = false,
                        message = text(R.string.discovery_offline_failed),
                    )
            }
        }
    }

    @Suppress("TooGenericExceptionCaught") // Offline reads must never fall back to provider networking.
    fun openOffline(record: OfflinePublishedTrail) {
        detailJob?.cancel()
        mutableOffline.value = mutableOffline.value.copy(loading = true, selectedTrail = null, message = null)
        detailJob =
            viewModelScope.launch {
                try {
                    val trail =
                        withContext(io) {
                            val points = record.libraryRouteId?.let { offline.routePoints(it) }.orEmpty()
                            record.trail.copy(geometry = points, geometryComplete = points.size >= 2)
                        }
                    mutableOffline.value =
                        mutableOffline.value.copy(
                            loading = false,
                            selectedTrail = trail,
                            message =
                                if (record.libraryRouteId != null && trail.geometry.isEmpty()) {
                                    text(R.string.discovery_offline_geometry_missing)
                                } else {
                                    null
                                },
                        )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutableOffline.value =
                        mutableOffline.value.copy(
                            loading = false,
                            selectedTrail = record.trail,
                            message = text(R.string.discovery_offline_geometry_missing),
                        )
                }
            }
    }

    @Suppress("TooGenericExceptionCaught") // Filesystem failures are retryable; external errors stay private.
    fun saveTrail(trail: PublishedTrail) {
        if (trail.sources.isEmpty() || mutableSave.value.saving || trail.id in mutableSave.value.savedTrailIds) return
        mutableSave.value = mutableSave.value.copy(saving = true, message = null)
        viewModelScope.launch {
            try {
                val records =
                    withContext(io) {
                        offline.download(trail)
                    }
                publishOffline(records)
                mutableSave.value =
                    mutableSave.value.copy(
                        saving = false,
                        revision = mutableSave.value.revision + if (trail.canSave) 1 else 0,
                    )
            } catch (cancelled: CancellationException) {
                mutableSave.value = mutableSave.value.copy(saving = false)
                throw cancelled
            } catch (_: Exception) {
                mutableSave.value =
                    mutableSave.value.copy(
                        saving = false,
                        message = text(R.string.discovery_download_failed),
                    )
            }
        }
    }

    /** A trail whose route was deleted from the Library no longer counts as saved, so it can be saved again. */
    private suspend fun publishOffline(records: List<OfflinePublishedTrail>) {
        val routeIds = withContext(io) { offline.libraryRouteIds() }
        val saved = records.filter { it.libraryRouteId == null || it.libraryRouteId in routeIds }
        mutableOffline.value = mutableOffline.value.copy(records = records, loading = false)
        mutableSave.value = mutableSave.value.copy(savedTrailIds = saved.map { it.trail.id }.toSet())
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer { TrailDiscoveryViewModel(trailDiscoveryDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}
