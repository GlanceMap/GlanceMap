package com.glancemap.glancemapcompanionapp.filepicker

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.glancemap.glancemapcompanionapp.R

/** Download page of OpenAndroMaps, the catalog the in-app region download installs from. */
internal const val OPEN_ANDRO_MAPS_DOWNLOADS_URL = "https://www.openandromaps.org/en/downloads"

/** Map websites recommended for Mapsforge map files, shared by Send to watch and the region download. */
@Composable
internal fun rememberMapDownloadSources(): List<ExternalDownloadSource> {
    val topographicMapsCategory = stringResource(R.string.map_sources_category_topographic)
    val nonTopographicMapsCategory = stringResource(R.string.map_sources_category_non_topographic)
    val openAndroMapsLabel = stringResource(R.string.map_source_open_andro_maps)
    val openAndroMapsGuidance = stringResource(R.string.map_source_open_andro_maps_guidance)
    val openHikingLabel = stringResource(R.string.map_source_open_hiking)
    val bbbikeLabel = stringResource(R.string.map_source_bbbike)
    val bbbikeGuidance = stringResource(R.string.map_source_bbbike_guidance)
    val vectorCityLabel = stringResource(R.string.map_source_vector_city)
    val alternativasLibresLabel = stringResource(R.string.map_source_alternativas_libres)
    return remember(
        topographicMapsCategory,
        nonTopographicMapsCategory,
        openAndroMapsLabel,
        openAndroMapsGuidance,
        openHikingLabel,
        bbbikeLabel,
        bbbikeGuidance,
        vectorCityLabel,
        alternativasLibresLabel,
    ) {
        listOf(
            ExternalDownloadSource(
                category = topographicMapsCategory,
                label = openAndroMapsLabel,
                url = OPEN_ANDRO_MAPS_DOWNLOADS_URL,
                guidance = openAndroMapsGuidance,
            ),
            ExternalDownloadSource(
                category = topographicMapsCategory,
                label = openHikingLabel,
                url = "https://www.openhiking.eu/en/downloads/mapsforge-maps",
            ),
            ExternalDownloadSource(
                category = nonTopographicMapsCategory,
                label = bbbikeLabel,
                url = "https://extract.bbbike.org/?format=mapsforge-osm.zip",
                guidance = bbbikeGuidance,
            ),
            ExternalDownloadSource(
                category = nonTopographicMapsCategory,
                label = vectorCityLabel,
                url = "https://vector.city/",
            ),
            ExternalDownloadSource(
                category = nonTopographicMapsCategory,
                label = alternativasLibresLabel,
                url = "https://alternativaslibres.org/en/downloads-mf.php",
            ),
        )
    }
}
