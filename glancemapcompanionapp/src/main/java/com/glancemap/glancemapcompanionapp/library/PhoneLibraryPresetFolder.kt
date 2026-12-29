package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_BLUE_ARGB
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_ORANGE_ARGB
import com.glancemap.glancemapcompanionapp.map.gpx.PHONE_GPX_RED_ARGB
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneGpxAppearanceOverride
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute

/**
 * The Routes tab's fixed folders. They always exist, cannot be renamed or deleted, and routes sort into them
 * on their own until the user moves a route themselves. Their stored name is a fixed English one, so a user
 * folder never clashes with a translation; [label] is what the Library shows. Each one draws its routes in its
 * own [defaultTrackColorArgb], from the appearance palette, until the user gives the folder an appearance.
 */
internal enum class PhoneLibraryPresetFolder(
    val id: String,
    val storedName: String,
    @StringRes val label: Int,
    val defaultTrackColorArgb: Int,
) {
    // Listed first: the user's own routes lead the Routes tab.
    MY_CREATION("preset/routes/my-creation", "My creation", R.string.library_preset_my_creation, PHONE_GPX_RED_ARGB),
    ACTIVITY_HIKE(
        "preset/routes/activity-hike",
        "Activity Hike",
        R.string.library_preset_activity_hike,
        PHONE_GPX_ORANGE_ARGB,
    ),
    ACTIVITY_BIKE(
        "preset/routes/activity-bike",
        "Activity Bike",
        R.string.library_preset_activity_bike,
        PHONE_GPX_BLUE_ARGB,
    ),
    ;

    val folder: PhoneLibraryFolder
        get() = PhoneLibraryFolder(id, storedName, parentId = null, category = PhoneLibraryFilter.GPX)

    val defaultAppearance: PhoneGpxAppearanceOverride
        get() = PhoneGpxAppearanceOverride(trackColorArgb = defaultTrackColorArgb)

    companion object {
        fun of(folderId: String?): PhoneLibraryPresetFolder? = entries.firstOrNull { it.id == folderId }
    }
}

internal val PhoneLibraryFolder.preset: PhoneLibraryPresetFolder?
    get() = PhoneLibraryPresetFolder.of(id)

/**
 * What decides a route's automatic folder. The Library reads it from its items and the map from its track list,
 * so a route sorted into a preset folder takes that folder's appearance on the map too.
 */
internal data class PhoneLibraryRouteSortFacts(
    val isRecording: Boolean,
    val activityProfile: String? = null,
    val createdInApp: Boolean? = null,
) {
    val defaultActivity: PhoneLibraryActivity
        get() =
            if (activityProfile.equals("BIKE", ignoreCase = true)) {
                PhoneLibraryActivity.BIKE
            } else {
                PhoneLibraryActivity.HIKE
            }

    /**
     * Where a route sorts on its own: recordings by their activity, routes drawn or generated in the app under
     * My creation. Anything else, such as an imported GPX, stays at the root.
     */
    fun presetFolder(activity: PhoneLibraryActivity?): PhoneLibraryPresetFolder? =
        when {
            isRecording ->
                if (activity == PhoneLibraryActivity.BIKE) {
                    PhoneLibraryPresetFolder.ACTIVITY_BIKE
                } else {
                    PhoneLibraryPresetFolder.ACTIVITY_HIKE
                }
            createdInApp == true -> PhoneLibraryPresetFolder.MY_CREATION
            else -> null
        }
}

internal fun RouteLibraryRoute.routeSortFacts(): PhoneLibraryRouteSortFacts =
    PhoneLibraryRouteSortFacts(
        isRecording = isRecording,
        activityProfile = activityProfile,
        createdInApp = createdInApp,
    )

internal fun PhoneLibraryItem.routeSortFacts(): PhoneLibraryRouteSortFacts? =
    when (this) {
        is PhoneLibraryItem.Gpx -> route.routeSortFacts()
        is PhoneLibraryItem.FolderGpx -> item.sortFacts ?: PhoneLibraryRouteSortFacts(item.isRecording)
        // Only its activity: a received file stays at the root, recording or not.
        is PhoneLibraryItem.ReceivedGpx ->
            PhoneLibraryRouteSortFacts(isRecording = false, activityProfile = summary?.activityProfile)
        else -> null
    }

/**
 * The folder a file shows in, from its key alone: the user's choice, else the preset its [facts] sort it into.
 * Without facts only the saved placement counts.
 */
internal fun PhoneLibraryOrganization.folderIdForFile(
    key: String,
    facts: PhoneLibraryRouteSortFacts?,
): String? {
    val entry = entries[key] ?: PhoneLibraryEntryOrganization()
    if (entry.hasChosenFolder) return entry.folderId
    val activity = entry.activity ?: facts?.defaultActivity
    return facts?.presetFolder(activity)?.id?.takeIf { folder(it) != null }
}

/**
 * Adds any missing preset folder and gives each its shown [names]; user folders are left as they are. Saved
 * names never matter for presets, so a language change only changes [names].
 */
internal fun PhoneLibraryOrganization.withPresetFolders(
    names: (PhoneLibraryPresetFolder) -> String = PhoneLibraryPresetFolder::storedName,
): PhoneLibraryOrganization {
    val presets = PhoneLibraryPresetFolder.entries.map { it.folder.copy(name = names(it)) }
    return copy(folders = presets + folders.filter { it.preset == null })
}
