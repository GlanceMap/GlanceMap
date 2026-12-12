package com.glancemap.glancemapcompanionapp.map.comparison

import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.tools.PhoneMapComparisonLayer

internal data class PhoneMapComparisonSelection(
    val offline: PhoneMapComparisonLayer.Offline?,
    val online: PhoneMapComparisonLayer.Online?,
    val onlineProvider: OnlineMapProvider?,
    val onlineRendererProvider: OnlineMapProvider,
    val offlineActive: Boolean,
    val onlineActive: Boolean,
)

internal fun phoneMapComparisonSelection(
    layer: PhoneMapComparisonLayer?,
    alpha: Float,
    storageMoveActive: Boolean,
): PhoneMapComparisonSelection {
    // Offline files can be renamed or deleted during a move; keep the selection for afterward.
    val offline = (layer as? PhoneMapComparisonLayer.Offline).takeUnless { storageMoveActive }
    val online =
        (layer as? PhoneMapComparisonLayer.Online)
            ?.takeIf { comparison -> PhoneMapRendererCatalog.isOnlineSourceAvailable(comparison.source) }
    val onlineProvider =
        online?.let { comparison -> PhoneMapRendererCatalog.providerForOnlineSource(comparison.source) }
    return PhoneMapComparisonSelection(
        offline = offline,
        online = online,
        onlineProvider = onlineProvider,
        onlineRendererProvider = onlineProvider ?: PhoneMapRendererCatalog.mainOnlineRasterProvider,
        offlineActive = offline != null && alpha > 0f,
        onlineActive = onlineProvider != null && alpha > 0f,
    )
}
