package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.google.gson.annotations.SerializedName

internal enum class PhoneLibraryGpxKind(
    @StringRes val label: Int,
) {
    ROUTE(R.string.library_filter_planned),
    RECORDING(R.string.library_filter_recorded),
}

internal enum class PhoneLibraryActivity(
    @StringRes val label: Int,
) {
    @SerializedName(value = "hike", alternate = ["HIKE", "unspecified", "UNSPECIFIED"])
    HIKE(R.string.library_activity_hike),

    @SerializedName(value = "bike", alternate = ["BIKE"])
    BIKE(R.string.library_activity_bike),
}

internal data class PhoneLibraryFolder(
    @field:SerializedName("id")
    val id: String,
    @field:SerializedName("name")
    val name: String,
    @field:SerializedName("parentId")
    val parentId: String? = null,
    // Null only on folders saved before each tab had its own folders.
    @field:SerializedName("category")
    val category: PhoneLibraryFilter? = PhoneLibraryFilter.GPX,
)

internal val PhoneLibraryFilter.hasFolders: Boolean
    get() = this == PhoneLibraryFilter.GPX || this == PhoneLibraryFilter.POIS

internal data class PhoneLibraryEntryOrganization(
    @field:SerializedName("folderId")
    val folderId: String? = null,
    // Null means no manual choice: the GPX's own recorded activity, otherwise Hike, applies.
    @field:SerializedName("activity")
    val activity: PhoneLibraryActivity? = null,
    // True once the user moved it, even back to the root; until then a route sorts into its preset folder.
    @field:SerializedName("folderChosen")
    val folderChosen: Boolean? = null,
) {
    /** Entries saved before auto-sorting only held a folder when the user had picked one. */
    val hasChosenFolder: Boolean
        get() = folderChosen == true || folderId != null
}

internal data class PhoneLibraryOrganization(
    @field:SerializedName("folders")
    val folders: List<PhoneLibraryFolder> = PhoneLibraryPresetFolder.entries.map(PhoneLibraryPresetFolder::folder),
    @field:SerializedName("entries")
    val entries: Map<String, PhoneLibraryEntryOrganization> = emptyMap(),
) {
    fun folder(id: String?): PhoneLibraryFolder? = folders.firstOrNull { it.id == id }

    /** The route's activity and folder as the Library shows them: the user's choice, else the automatic one. */
    fun entry(item: PhoneLibraryItem): PhoneLibraryEntryOrganization {
        val entry = storedEntry(item)
        val activity = entry.activity ?: item.defaultActivity()
        val folderId = folderIdForFile(item.organizationKey(), item.routeSortFacts())
        return entry.copy(activity = activity, folderId = folderId)
    }

    private fun storedEntry(item: PhoneLibraryItem): PhoneLibraryEntryOrganization {
        val key = item.organizationKey()
        return entries[key] ?: PhoneLibraryEntryOrganization()
    }

    fun folderPath(id: String?): String {
        val names = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        var current = folder(id)
        while (current != null && seen.add(current.id)) {
            names += current.name
            current = folder(current.parentId)
        }
        return names.asReversed().joinToString(" / ")
    }

    fun createFolder(
        id: String,
        name: String,
        parentId: String?,
        category: PhoneLibraryFilter? = PhoneLibraryFilter.GPX,
    ): PhoneLibraryOrganization {
        val trimmed = name.trim()
        require(id.isNotBlank() && folders.none { it.id == id })
        require(parentId == null || folder(parentId)?.category == category)
        requireFolderName(trimmed, parentId, category)
        return copy(folders = folders + PhoneLibraryFolder(id, trimmed, parentId, category))
    }

    fun folderTree(id: String): Set<String> {
        val tree = linkedSetOf(id)
        var added = true
        while (added) {
            added = tree.addAll(folders.filter { it.parentId in tree }.map(PhoneLibraryFolder::id))
        }
        return tree
    }

    internal fun requireFolderName(
        name: String,
        parentId: String?,
        category: PhoneLibraryFilter?,
    ) {
        require(name.isNotBlank() && name.length <= 80)
        // Preset folders are not compared: their shown name follows the language, so a user folder of the
        // same name must never make a saved Library unreadable.
        require(
            folders.none {
                it.preset == null &&
                    it.parentId == parentId &&
                    it.category == category &&
                    it.name.equals(name, ignoreCase = true)
            },
        )
    }

    fun move(
        item: PhoneLibraryItem,
        folderId: String?,
    ): PhoneLibraryOrganization {
        require(folderId == null || folder(folderId) != null)
        // Moving keeps an automatic activity automatic instead of freezing the current default. The chosen
        // folder, the root included, now wins over the preset folder the route would sort into.
        val moved = storedEntry(item).copy(folderId = folderId, folderChosen = true)
        return copy(entries = entries + (item.organizationKey() to moved))
    }

    fun classify(
        item: PhoneLibraryItem,
        activity: PhoneLibraryActivity,
    ): PhoneLibraryOrganization {
        val updated = storedEntry(item).copy(activity = activity)
        return copy(entries = entries + (item.organizationKey() to updated))
    }

    fun containsFolder(
        ancestorId: String?,
        descendantId: String?,
    ): Boolean {
        if (ancestorId == null) return true
        val seen = mutableSetOf<String>()
        var current = descendantId
        while (current != null && current != ancestorId && seen.add(current)) {
            current = folder(current)?.parentId
        }
        return current == ancestorId
    }
}

internal data class PhoneLibraryBrowseState(
    val folderId: String? = null,
    val query: String = "",
    val kind: PhoneLibraryGpxKind? = null,
    val activity: PhoneLibraryActivity? = null,
    val offlineSection: PhoneLibraryOfflineSection = PhoneLibraryOfflineSection.AREAS,
    /** The POI file and category opened on the POIs tab, like a folder. */
    val poiFile: String? = null,
    val poiCategoryId: Int? = null,
    /** A POI section chip, such as GPX waypoints; `null` lists every section. */
    val poiSection: PhoneLibraryPoiSection? = null,
    /** Routes tab: list only routes shown on the map, from every folder below the open one. */
    val onMapOnly: Boolean = false,
    /** Routes tab: list only routes a paired watch holds, from every folder. */
    val onWatchOnly: Boolean = false,
    /** Routes tab: the Trips chip is on, so the trips' route folders are listed instead of files. */
    val trips: Boolean = false,
)

internal data class PhoneLibraryOrganizationActions(
    val enabled: Boolean = true,
    val onCreateFolder: (String?, String, PhoneLibraryFilter) -> Unit = { _, _, _ -> },
    val onRenameFolder: (String, String) -> Unit = { _, _ -> },
    val onDeleteFolder: (String) -> Unit = {},
    val onDeleteReceivedGpx: suspend (PhoneLibraryItem.ReceivedGpx) -> Unit = {},
    val onMoveItem: (PhoneLibraryItem, String?) -> Unit = { _, _ -> },
    val onActivity: (PhoneLibraryItem, PhoneLibraryActivity) -> Unit = { _, _ -> },
)

// shortcut: POI/map placement follows source identity; migrate it when rename actions move into Library.
internal fun PhoneLibraryItem.organizationKey(): String =
    when (this) {
        is PhoneLibraryItem.Gpx -> route.sourceExportId?.let { "export/$it" } ?: key
        is PhoneLibraryItem.ReceivedGpx -> "export/$exportId"
        else -> key
    }

/** Recordings carry their profile (`gmap:activityProfile`); everything else defaults to Hike. */
internal fun PhoneLibraryItem.defaultActivity(): PhoneLibraryActivity {
    val facts = routeSortFacts() ?: return PhoneLibraryActivity.HIKE
    return facts.defaultActivity
}

/** Null for what is not a GPX, and for one received from the watch unless its figures, once read, say recording. */
internal fun PhoneLibraryItem.gpxKind(): PhoneLibraryGpxKind? =
    when (this) {
        is PhoneLibraryItem.Gpx -> if (route.isRecording) PhoneLibraryGpxKind.RECORDING else PhoneLibraryGpxKind.ROUTE
        is PhoneLibraryItem.FolderGpx ->
            if (item.isRecording) PhoneLibraryGpxKind.RECORDING else PhoneLibraryGpxKind.ROUTE
        is PhoneLibraryItem.ReceivedGpx -> PhoneLibraryGpxKind.RECORDING.takeIf { summary?.estimated == false }
        else -> null
    }

internal fun PhoneLibraryItem.offlineSection(): PhoneLibraryOfflineSection =
    when (this) {
        is PhoneLibraryItem.OfflineData -> section
        else -> PhoneLibraryOfflineSection.AREAS
    }

internal fun PhoneLibraryOrganization.parentBrowse(browse: PhoneLibraryBrowseState): PhoneLibraryBrowseState =
    browse.copy(
        folderId = folder(browse.folderId)?.parentId,
        query = "",
    )

internal fun validatePhoneLibraryOrganization(organization: PhoneLibraryOrganization): PhoneLibraryOrganization {
    val folders =
        organization.folders.orEmpty().requireNoNulls().map { folder ->
            folder.copy(id = requiredLibraryText(folder.id), name = requiredLibraryText(folder.name))
        }
    val entries = organization.entries.orEmpty()
    // Preset folders are rebuilt rather than read, so they always exist and keep their fixed id and place.
    var checked = PhoneLibraryOrganization().withPresetFolders()
    val remaining = folders.filter { it.preset == null }.toMutableList()
    while (remaining.isNotEmpty()) {
        val ready = remaining.filter { it.parentId == null || checked.folder(it.parentId) != null }
        require(ready.isNotEmpty())
        ready.forEach { checked = checked.createFolder(it.id, it.name, it.parentId, it.category) }
        remaining.removeAll(ready.toSet())
    }
    entries.forEach { (key, entry) -> validateLibraryEntry(key, entry, checked) }
    return checked.copy(entries = entries).withFolderCategories()
}

private fun requiredLibraryText(value: String?): String = requireNotNull(value).also { require(it.isNotBlank()) }

private fun validateLibraryEntry(
    key: String?,
    entry: PhoneLibraryEntryOrganization?,
    organization: PhoneLibraryOrganization,
) {
    requiredLibraryText(key)
    val existing = requireNotNull(entry)
    require(existing.folderId == null || organization.folder(existing.folderId) != null)
}

/** The routes the on-map and on-watch chips list. */
internal data class PhoneLibraryChipKeys(
    val onMap: Set<String> = emptySet(),
    val onWatch: Set<String> = emptySet(),
)
