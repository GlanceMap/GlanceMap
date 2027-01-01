package com.glancemap.glancemapcompanionapp.gpxopen

import android.net.Uri
import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryFilter
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxAnalysis
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapRouteBounds
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRoute
import com.glancemap.glancemapcompanionapp.routes.RouteWaypoint
import com.glancemap.glancemapcompanionapp.transfer.WatchNode
import com.glancemap.trailcore.profile.TrailPoint

/** One GPX opened or shared from another app. Nothing is stored until the user confirms the sheet. */
internal data class PhoneGpxOpenFile(
    val uri: Uri,
    val fileName: String,
    val displayName: String,
    val points: List<TrailPoint>,
    val waypoints: List<RouteWaypoint>,
    /** Places saving would add, without the turn instructions some files store as waypoints. */
    val poiCount: Int,
    val analysis: PhoneMapGpxAnalysis?,
    val defaultActivity: PhoneLibraryActivity,
    /** The Library route with exactly this content, if there is one. */
    val existing: RouteLibraryRoute?,
    /** The planned time of each Hike | Bike, worked out as the Library does once the route is saved. */
    val estimatedSeconds: Map<PhoneLibraryActivity, Double> = emptyMap(),
) {
    val hasTrack: Boolean
        get() = points.isNotEmpty()

    fun estimatedSeconds(choices: PhoneGpxOpenChoices): Double? {
        val activity = choices.activity ?: defaultActivity
        return estimatedSeconds[activity] ?: analysis?.estimatedDurationSeconds
    }
}

internal data class PhoneGpxOpenChoices(
    val save: Boolean = true,
    val send: Boolean = false,
    val showOnMap: Boolean = true,
    val folderId: String? = null,
    /** Null keeps the activity the GPX itself records, otherwise Hike. */
    val activity: PhoneLibraryActivity? = null,
    val savePois: Boolean = true,
    /** Only for files already in the Library. */
    val saveCopy: Boolean = false,
)

internal sealed interface PhoneGpxOpenSheet {
    data object Loading : PhoneGpxOpenSheet

    data object Unreadable : PhoneGpxOpenSheet

    data class Ready(
        val files: List<PhoneGpxOpenFile>,
        val unreadableCount: Int = 0,
    ) : PhoneGpxOpenSheet
}

/** Brings the map forward and frames [bounds], if any; [token] makes each request run once. */
internal data class PhoneGpxMapFocus(
    val token: Long,
    val bounds: PhoneMapRouteBounds? = null,
    /** Turns the layer on, so a saved route or place the user asked to see is not hidden by Layers. */
    val showTracks: Boolean = false,
    val showPois: Boolean = false,
)

/** What a confirmed sheet stored, for the screen to organise, show and send. */
internal data class PhoneGpxOpenResult(
    val files: List<PhoneGpxOpenFile>,
    val choices: PhoneGpxOpenChoices,
    val plan: PhoneGpxOpenPlan,
    val addedRoutes: List<RouteLibraryRoute> = emptyList(),
    val poiFileNames: List<String> = emptyList(),
    val failedCount: Int = 0,
) {
    val savedAnything: Boolean
        get() = addedRoutes.isNotEmpty() || poiFileNames.isNotEmpty()
}

/** Where the sheet's choices lead; the screen owns navigation and the watch transfer. */
internal data class PhoneGpxOpenHostActions(
    val onShowMap: () -> Unit,
    val onOpenLibrary: (PhoneLibraryFilter) -> Unit,
    val onSelectWatch: (WatchNode) -> Unit,
    val onSend: (List<PhoneGpxOpenFile>, WatchNode, extractWaypoints: Boolean) -> Unit,
)

internal enum class PhoneGpxOpenAction(
    @StringRes val label: Int,
) {
    SAVE(R.string.gpx_open_action_save),
    SEND(R.string.gpx_open_action_send),
    SAVE_AND_SEND(R.string.gpx_open_action_save_and_send),
    SAVE_COPY(R.string.gpx_open_action_save_copy),
    COPY_AND_SEND(R.string.gpx_open_action_copy_and_send),
    DONE(R.string.gpx_open_action_done),
}

internal data class PhoneGpxOpenPlan(
    val saves: Boolean,
    val sends: Boolean,
    val action: PhoneGpxOpenAction,
    val enabled: Boolean,
)

/** Files already in the Library are only shown, sent or copied; everything else follows the two ticks. */
internal fun phoneGpxOpenPlan(
    allInLibrary: Boolean,
    choices: PhoneGpxOpenChoices,
    watchReady: Boolean,
): PhoneGpxOpenPlan {
    val sends = choices.send && watchReady
    val saves = if (allInLibrary) choices.saveCopy else choices.save
    val action =
        when {
            saves && sends -> if (allInLibrary) PhoneGpxOpenAction.COPY_AND_SEND else PhoneGpxOpenAction.SAVE_AND_SEND
            sends -> PhoneGpxOpenAction.SEND
            saves && allInLibrary -> PhoneGpxOpenAction.SAVE_COPY
            else -> if (allInLibrary) PhoneGpxOpenAction.DONE else PhoneGpxOpenAction.SAVE
        }
    val enabled = listOf(saves, sends, allInLibrary).any { it }
    return PhoneGpxOpenPlan(saves, sends, action, enabled)
}

internal val List<PhoneGpxOpenFile>.allInLibrary: Boolean
    get() = isNotEmpty() && all { it.existing != null }

/** Files to import: those not stored yet, or every file when the user asked for another copy. */
internal fun List<PhoneGpxOpenFile>.toImport(saveCopy: Boolean): List<PhoneGpxOpenFile> {
    val tracks = filter(PhoneGpxOpenFile::hasTrack)
    return if (saveCopy) tracks else tracks.filter { it.existing == null }
}
