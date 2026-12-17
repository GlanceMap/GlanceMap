package com.glancemap.glancemapcompanionapp.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.diagnostics.timedPhoneAction
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryUpdates
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.UUID

internal data class PhoneLibraryLocalState(
    val items: List<PhoneLibraryItem> = emptyList(),
    val isLoading: Boolean = false,
    val message: String? = null,
    val organization: PhoneLibraryOrganization = PhoneLibraryOrganization(),
    val organizationReady: Boolean = false,
    val isImporting: Boolean = false,
)

internal class PhoneLibraryViewModel(
    deps: PhoneLibraryDependencies,
) : ViewModel() {
    private val items = deps.items
    private val importOfflineFiles = deps.importOfflineFiles
    private val text = deps.text
    private val importResultText = deps.importResultText
    private val io = deps.io
    private val state = MutableStateFlow(PhoneLibraryLocalState())
    val uiState = state.asStateFlow()
    private var refreshJob: Job? = null

    // One scan at a time: a cancelled scan stops at its next file, and the next one reuses its checks.
    private val scanMutex = Mutex()
    private val organizationStore = deps.organizationStore
    private val organizationMutex = Mutex()

    init {
        viewModelScope.launch { RouteLibraryUpdates.changes.collect { refresh() } }
        // Trip sync files its folders from outside this screen; follow the saved organization once loaded.
        viewModelScope.launch {
            organizationStore.changes.collect { organization ->
                organizationMutex.withLock {
                    if (state.value.organizationReady) state.value = state.value.copy(organization = organization)
                }
            }
        }
        viewModelScope.launch {
            organizationMutex.withLock {
                try {
                    val organization = withContext(io) { organizationStore.load() }
                    state.value = state.value.copy(organization = organization, organizationReady = true)
                } catch (_: IOException) {
                    organizationError(R.string.library_organization_load_error)
                } catch (_: SecurityException) {
                    organizationError(R.string.library_organization_load_error)
                }
            }
        }
    }

    fun createFolder(
        parentId: String?,
        name: String,
        category: PhoneLibraryFilter,
    ) {
        updateOrganization(action = "create_folder") {
            it.createFolder(UUID.randomUUID().toString(), name, parentId, category)
        }
    }

    fun moveItem(
        item: PhoneLibraryItem,
        folderId: String?,
    ) {
        updateOrganization(action = "move_item") { it.move(item, folderId) }
    }

    fun renameFolder(
        id: String,
        name: String,
    ) {
        updateOrganization(action = "rename_folder") { it.renameFolder(id, name) }
    }

    fun deleteFolder(id: String) {
        updateOrganization(action = "delete_folder") { it.deleteFolder(id) }
    }

    fun setActivity(
        item: PhoneLibraryItem,
        activity: PhoneLibraryActivity,
    ) {
        updateOrganization(action = "classify_item") { it.classify(item, activity) }
    }

    fun updateOrganization(
        action: String = "organize",
        update: (PhoneLibraryOrganization) -> PhoneLibraryOrganization,
    ) {
        viewModelScope.launch {
            organizationMutex.withLock {
                if (!state.value.organizationReady) return@withLock
                try {
                    val next = timedPhoneAction(action) { withContext(io) { organizationStore.update(update) } }
                    state.value = state.value.copy(organization = next, message = null)
                } catch (_: IOException) {
                    organizationError(R.string.library_organization_save_error)
                } catch (_: SecurityException) {
                    organizationError(R.string.library_organization_save_error)
                } catch (_: IllegalArgumentException) {
                    organizationError(R.string.library_folder_invalid)
                }
            }
        }
    }

    private fun organizationError(message: Int) {
        state.value = state.value.copy(message = text(message))
    }

    fun importOfflineFiles(
        uris: List<Uri>,
        section: PhoneLibraryOfflineSection,
        onDataChanged: () -> Unit,
    ) {
        if (uris.isEmpty() || state.value.isImporting || section == PhoneLibraryOfflineSection.AREAS) return
        state.value = state.value.copy(isImporting = true, message = null)
        viewModelScope.launch {
            try {
                val result =
                    withContext(io) {
                        importOfflineFiles(uris, section)
                    }
                onDataChanged()
                state.value =
                    state.value.copy(
                        message =
                            if (result.hasError) {
                                text(R.string.library_offline_import_error)
                            } else {
                                importResultText(result.added, result.reused, result.invalid)
                            },
                    )
                refresh()
            } catch (_: IOException) {
                organizationError(R.string.library_offline_import_error)
            } catch (_: SecurityException) {
                organizationError(R.string.library_offline_import_error)
            } finally {
                state.value = state.value.copy(isImporting = false)
            }
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob =
            viewModelScope.launch {
                state.value = state.value.copy(isLoading = true, message = null)
                try {
                    val items =
                        scanMutex.withLock {
                            withContext(io) {
                                try {
                                    items.load({ state.value.items }, coroutineContext[Job])
                                } finally {
                                    items.saveChecks()
                                }
                            }
                        }
                    state.value = state.value.copy(items = items, isLoading = false)
                } catch (_: IOException) {
                    showError(R.string.library_load_error)
                } catch (_: SecurityException) {
                    showError(R.string.library_load_error)
                }
            }
    }

    private fun showError(message: Int) {
        state.value =
            state.value.copy(
                isLoading = false,
                message = text(message),
            )
    }

    companion object {
        val Factory =
            viewModelFactory {
                initializer { PhoneLibraryViewModel(phoneLibraryDependencies(checkNotNull(this[APPLICATION_KEY]))) }
            }
    }
}

/** What [PhoneLibraryViewModel] reads or changes outside itself; tests pass in-memory stand-ins. */
internal class PhoneLibraryDependencies(
    val organizationStore: PhoneLibraryOrganizationStore,
    val items: PhoneLibraryItemSource,
    val importOfflineFiles: (List<Uri>, PhoneLibraryOfflineSection) -> PhoneLibraryOfflineImportResult,
    val text: (Int) -> String,
    /** The import summary: files added, reused and invalid. */
    val importResultText: (added: Int, reused: Int, invalid: Int) -> String,
    val io: CoroutineDispatcher = Dispatchers.IO,
)

internal fun phoneLibraryDependencies(application: Application): PhoneLibraryDependencies =
    PhoneLibraryDependencies(
        organizationStore = PhoneLibraryOrganizationStore(application),
        items = PhoneLibraryItemsLoader(application),
        importOfflineFiles = { uris, section -> importPhoneLibraryOfflineFiles(application, uris, section) },
        text = application::getString,
        importResultText = { added, reused, invalid ->
            application.getString(R.string.library_offline_import_result, added, reused, invalid)
        },
    )
