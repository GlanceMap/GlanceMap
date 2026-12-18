package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.brouter.RoutingBBox
import java.io.File

/** The routing step's progress, marked as checking when every routing file is already accounted for. */
internal fun phoneOfflineRoutingProgress(
    onProgress: (PhoneOfflineBundleProgress) -> Unit,
    expected: List<String>,
    accountedFor: List<String>,
    forces: PhoneOfflineBundleRefreshForces,
): (PhoneOfflineBundleProgress) -> Unit {
    val names = accountedFor.map { File(it).name }.toSet()
    val nothingToDownload =
        !forces.forceRouting && forces.forceRoutingFileNames.isEmpty() && expected.all { File(it).name in names }
    return if (nothingToDownload) {
        { progress -> onProgress(progress.copy(checking = true)) }
    } else {
        onProgress
    }
}

/** What the popup's first line says: checking files on the phone, or the stage being downloaded. */
@StringRes
internal fun PhoneOfflineBundleProgress.statusResource(): Int =
    if (checking) {
        R.string.map_bundle_phase_checking
    } else {
        when (phase) {
            PhoneOfflineBundlePhase.DOWNLOADING_MAP -> R.string.map_bundle_phase_downloading_map
            PhoneOfflineBundlePhase.INSTALLING_MAP -> R.string.map_bundle_phase_installing_map
            PhoneOfflineBundlePhase.DOWNLOADING_POI -> R.string.map_bundle_phase_downloading_poi
            PhoneOfflineBundlePhase.INSTALLING_POI -> R.string.map_bundle_phase_installing_poi
            PhoneOfflineBundlePhase.DOWNLOADING_ROUTING -> R.string.map_bundle_phase_downloading_routing
            PhoneOfflineBundlePhase.DOWNLOADING_DEM -> R.string.map_bundle_phase_downloading_dem
            PhoneOfflineBundlePhase.DOWNLOADING_REFUGES -> R.string.map_bundle_phase_downloading_refuges
        }
    }

/** The running notification's title. */
@StringRes
internal fun PhoneOfflineBundleProgress.notificationTitleResource(): Int =
    when {
        checking -> R.string.map_bundle_phase_checking
        else -> R.string.bundle_notification_downloading_offline_bundle
    }

/** The finished popup's first line: installed, or nothing needed downloading. */
@StringRes
internal fun PhoneOfflineBundleDownloadState.Completed.statusResource(): Int =
    when {
        filesChanged -> R.string.map_bundle_status_complete
        else -> R.string.map_bundle_status_already_on_phone
    }

/** What a download shows before it starts: preparing the area, while files on the phone are looked at first. */
internal fun Context.phoneOfflineBundlePreparingProgress(region: String): PhoneOfflineBundleProgress =
    PhoneOfflineBundleProgress(
        phase = PhoneOfflineBundlePhase.DOWNLOADING_MAP,
        detail = getString(R.string.bundle_notification_preparing_value, region),
        checking = true,
    )

/** Turns the routing downloader's percent and status text into bundle progress. */
internal fun phoneOfflineRoutingProgressReporter(
    onProgress: (PhoneOfflineBundleProgress) -> Unit,
): (Int, String, String) -> Unit =
    { percent, status, detail ->
        onProgress(
            PhoneOfflineBundleProgress(
                phase = PhoneOfflineBundlePhase.DOWNLOADING_ROUTING,
                bytesDownloaded = percent.toLong(),
                totalBytes = null,
                detail = listOf(status, detail).filter(String::isNotBlank).joinToString(" · "),
                percent = percent.coerceIn(0, PERCENT_COMPLETE),
            ),
        )
    }

/**
 * The area of each routing file, inset so it names that file alone: `E5_N45.rd5` covers 5 to 10 degrees east and
 * 45 to 50 degrees north. Names that are not routing files are left out.
 */
internal fun phoneRoutingFileBboxes(fileNames: Collection<String>): List<String> =
    fileNames.mapNotNull { fileName ->
        val match = ROUTING_FILE_NAME.matchEntire(File(fileName).name) ?: return@mapNotNull null
        val parts = match.groupValues
        val minLon = if (parts[1] == "E") parts[2].toInt() else -parts[2].toInt()
        val minLat = if (parts[3] == "N") parts[4].toInt() else -parts[4].toInt()
        RoutingBBox(
            minLon + ROUTING_FILE_INSET,
            minLat + ROUTING_FILE_INSET,
            minLon + ROUTING_FILE_DEGREES - ROUTING_FILE_INSET,
            minLat + ROUTING_FILE_DEGREES - ROUTING_FILE_INSET,
        ).asQueryString()
    }

private val ROUTING_FILE_NAME = Regex("([EW])(\\d+)_([NS])(\\d+)\\.rd5")
private const val ROUTING_FILE_DEGREES = 5
private const val ROUTING_FILE_INSET = 0.5
private const val PERCENT_COMPLETE = 100
