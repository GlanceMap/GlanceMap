package com.glancemap.glancemapcompanionapp.map.offline.bundle

import android.content.Context
import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import java.io.File

/** The routing step's progress, marked as checking when every routing file is already accounted for. */
internal fun phoneOfflineRoutingProgress(
    onProgress: (PhoneOfflineBundleProgress) -> Unit,
    expected: List<String>,
    accountedFor: List<String>,
    forceRefresh: Boolean,
): (PhoneOfflineBundleProgress) -> Unit {
    val names = accountedFor.map { File(it).name }.toSet()
    val nothingToDownload = !forceRefresh && expected.all { File(it).name in names }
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
