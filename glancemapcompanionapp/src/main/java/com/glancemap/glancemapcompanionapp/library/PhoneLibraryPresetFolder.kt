package com.glancemap.glancemapcompanionapp.library

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R

/**
 * The Routes tab's fixed folders. They always exist, cannot be renamed or deleted, and routes sort into them
 * on their own until the user moves a route themselves. Their stored name is a fixed English one, so a user
 * folder never clashes with a translation; [label] is what the Library shows.
 */
internal enum class PhoneLibraryPresetFolder(
    val id: String,
    val storedName: String,
    @StringRes val label: Int,
) {
    ACTIVITY_HIKE("preset/routes/activity-hike", "Activity Hike", R.string.library_preset_activity_hike),
    ACTIVITY_BIKE("preset/routes/activity-bike", "Activity Bike", R.string.library_preset_activity_bike),
    MY_CREATION("preset/routes/my-creation", "My creation", R.string.library_preset_my_creation),
    ;

    val folder: PhoneLibraryFolder
        get() = PhoneLibraryFolder(id, storedName, parentId = null, category = PhoneLibraryFilter.GPX)

    companion object {
        fun of(folderId: String?): PhoneLibraryPresetFolder? = entries.firstOrNull { it.id == folderId }
    }
}

internal val PhoneLibraryFolder.preset: PhoneLibraryPresetFolder?
    get() = PhoneLibraryPresetFolder.of(id)

/**
 * Where a route sorts on its own: recordings by their activity, routes drawn or generated in the app under
 * My creation. Anything else, such as an imported GPX, stays at the root.
 */
internal fun PhoneLibraryItem.presetRouteFolder(activity: PhoneLibraryActivity?): PhoneLibraryPresetFolder? =
    when {
        filter != PhoneLibraryFilter.GPX -> null
        gpxKind() == PhoneLibraryGpxKind.RECORDING ->
            if (activity == PhoneLibraryActivity.BIKE) {
                PhoneLibraryPresetFolder.ACTIVITY_BIKE
            } else {
                PhoneLibraryPresetFolder.ACTIVITY_HIKE
            }
        this is PhoneLibraryItem.Gpx && route.createdInApp == true -> PhoneLibraryPresetFolder.MY_CREATION
        else -> null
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
