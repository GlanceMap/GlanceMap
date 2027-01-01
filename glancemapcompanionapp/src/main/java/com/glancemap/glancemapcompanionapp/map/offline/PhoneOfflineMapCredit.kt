package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.glancemap.glancemapcompanionapp.map.render.OPEN_STREET_MAP_ATTRIBUTION
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import org.mapsforge.map.reader.MapFile

private const val OPEN_ANDRO_MAPS_ATTRIBUTION = "<a href=\"https://www.openandromaps.org\">© OpenAndroMaps</a>"
private const val FREIZEITKARTE_ATTRIBUTION =
    "<a href=\"https://www.freizeitkarte-osm.de\">© Freizeitkarte (CC BY 3.0)</a>"

/** Credits of the open MBTiles maps, already cleaned by [mbtilesCredit]. */
internal object MbtilesCredits {
    val values = MutableStateFlow<Map<String, String>>(emptyMap())

    @Synchronized
    fun record(
        identity: String,
        attribution: String?,
    ) {
        val next = values.value.toMutableMap()
        next.remove(identity)
        attribution?.takeIf(String::isNotBlank)?.let { next[identity] = it }
        values.value =
            next.entries
                .toList()
                .takeLast(MAX_CREDITS)
                .associate { it.key to it.value }
    }
}

@Composable
internal fun rememberPhoneOfflineMapCredits(maps: List<PhoneOfflineMap>): State<List<String>> {
    val identities = maps.map(PhoneOfflineMap::rendererIdentity)
    val mbtiles by MbtilesCredits.values.collectAsState()
    return produceState(emptyList(), identities, mbtiles) {
        value =
            withContext(Dispatchers.IO) {
                maps.mapNotNull { map ->
                    if (map.isMbtiles) {
                        mbtiles[map.rendererIdentity]
                    } else {
                        phoneOfflineMapAttribution(readPhoneOfflineMapHeaderComment(map))
                    }
                }
            }
    }
}

private const val MAX_CREDITS = 64

/**
 * The credit for an offline map, from the text its maker wrote in the Mapsforge header. Known makers
 * get a short linked credit, since their headers are long mixed-language lines; any other text is
 * shown as written. Maps without one show no credit.
 */
internal fun phoneOfflineMapAttribution(headerComment: String?): String? {
    val comment = headerComment?.trim().orEmpty()
    return when {
        comment.contains("openandromaps", ignoreCase = true) ->
            "$OPEN_ANDRO_MAPS_ATTRIBUTION, $OPEN_STREET_MAP_ATTRIBUTION"
        comment.contains("FZK project", ignoreCase = true) || comment.contains("freizeitkarte", ignoreCase = true) ->
            "$FREIZEITKARTE_ATTRIBUTION, $OPEN_STREET_MAP_ATTRIBUTION"
        comment.isNotEmpty() -> escapePhoneMapAttributionText(comment)
        else -> null
    }
}

/** Header comments are plain text, but the credit line renders HTML links. */
internal fun escapePhoneMapAttributionText(text: String): String =
    text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

internal fun readPhoneOfflineMapHeaderComment(map: PhoneOfflineMap): String? =
    runCatching {
        val reader = MapFile(map.file)
        try {
            reader.mapFileInfo.comment
        } finally {
            reader.close()
        }
    }.getOrNull()
