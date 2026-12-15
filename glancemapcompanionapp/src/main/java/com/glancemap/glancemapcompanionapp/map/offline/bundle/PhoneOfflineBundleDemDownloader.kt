package com.glancemap.glancemapcompanionapp.map.offline.bundle

import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.map.storage.installPhoneDemFile
import com.glancemap.glancemapcompanionapp.map.terrain.phoneDemTileIdsForBounds
import org.mapsforge.core.model.BoundingBox
import java.io.File
import java.net.HttpURLConnection
import java.util.Locale

internal data class PhoneOfflineDemDownloadResult(
    val unavailableTileIds: List<String>,
)

/** Downloads and installs the DEM tiles covering a bundle, recording tiles the source does not serve. */
internal class PhoneOfflineBundleDemDownloader(
    private val storage: PhoneOfflineStorage,
    private val http: PhoneOfflineBundleHttpClient,
) {
    fun availableDemFiles(
        expected: List<String>,
        source: PhoneOfflineDemSource,
    ): List<String> =
        expected.filter { tileId ->
            isUsablePhoneDemFile(phoneOfflineDemFile(storage.elevationDirectory(), source, tileId))
        }

    @Suppress(
        "CyclomaticComplexMethod",
        "LongParameterList",
    ) // Keeps the existing branch order, explicit inputs unchanged.
    suspend fun downloadDem(
        bounds: BoundingBox,
        source: PhoneOfflineDemSource,
        forceTileIds: Set<String>,
        skipUnavailable: Set<String>,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
        onTileUnavailable: (String, Int) -> Unit,
    ): PhoneOfflineDemDownloadResult {
        val tileIds = phoneDemTileIdsForBounds(bounds)
        val forcedTileIds = forceTileIds.map { it.uppercase(Locale.ROOT) }.toSet()
        val unavailable = linkedSetOf<String>()
        tileIds.forEachIndexed { index, tileId ->
            val target = phoneOfflineDemFile(storage.elevationDirectory(), source, tileId)
            onProgress(
                PhoneOfflineBundleProgress(
                    phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
                    detail = "$tileId (${index + 1}/${tileIds.size})",
                ),
            )
            val normalizedTileId = tileId.uppercase(Locale.ROOT)
            if (
                normalizedTileId in skipUnavailable &&
                normalizedTileId !in forcedTileIds &&
                !isUsablePhoneDemFile(target)
            ) {
                if (target.exists() && !target.delete()) {
                    downloadFailure(PhoneOfflineBundleFailure.STORAGE)
                }
                val partial = File(target.parentFile, "." + target.name + ".part")
                if (partial.exists() && !partial.delete()) {
                    downloadFailure(PhoneOfflineBundleFailure.STORAGE)
                }
                unavailable += normalizedTileId
                onTileUnavailable(normalizedTileId, HttpURLConnection.HTTP_NOT_FOUND)
            } else if (normalizedTileId in forcedTileIds || !isUsablePhoneDemFile(target)) {
                try {
                    downloadFileToTarget(
                        url = source.remoteUrl(tileId),
                        target = target,
                        phase = PhoneOfflineBundlePhase.DOWNLOADING_DEM,
                        onProgress = onProgress,
                    )
                } catch (error: PhoneOfflineHttpException) {
                    if (!isPhoneOfflineRemoteUnavailable(error)) throw error
                    if (!isUsablePhoneDemFile(target)) {
                        if (target.exists() && !target.delete()) {
                            downloadFailure(PhoneOfflineBundleFailure.STORAGE)
                        }
                    }
                    val partial = File(target.parentFile, "." + target.name + ".part")
                    if (partial.exists() && !partial.delete()) {
                        downloadFailure(PhoneOfflineBundleFailure.STORAGE)
                    }
                    unavailable += normalizedTileId
                    onTileUnavailable(normalizedTileId, error.statusCode)
                }
            }
        }
        return PhoneOfflineDemDownloadResult(
            unavailableTileIds = unavailable.toList(),
        )
    }

    private suspend fun downloadFileToTarget(
        url: String,
        target: File,
        phase: PhoneOfflineBundlePhase,
        onProgress: (PhoneOfflineBundleProgress) -> Unit,
    ) {
        target.parentFile?.mkdirs()
        val temporary = File(target.parentFile, ".${target.name}.part")
        http.downloadToTemporary(
            url = url,
            temporary = temporary,
            phase = phase,
            // Keep a partial DEM tile even when the completed tile is being replaced.
            resetPartial = false,
            onProgress = { progress ->
                onProgress(progress.copy(detail = target.name))
            },
        )
        if (!isUsablePhoneDemFile(temporary, target.name)) {
            temporary.delete()
            downloadFailure(PhoneOfflineBundleFailure.STORAGE)
        }
        installPhoneDemFile(temporary, target)
    }
}
