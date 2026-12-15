package com.glancemap.glancemapcompanionapp.map.online

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.map.render.OnlineMapProvider
import com.glancemap.glancemapcompanionapp.map.render.PhoneMapRendererCatalog
import com.glancemap.glancemapcompanionapp.map.render.PhoneOnlineMapSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.tan

/** One slippy-map tile in the Web Mercator scheme every raster provider here uses. */
internal data class PhoneMapPreviewTile(
    val zoom: Int,
    val x: Int,
    val y: Int,
)

internal fun phoneMapPreviewTileAt(
    latitude: Double,
    longitude: Double,
    zoom: Int,
): PhoneMapPreviewTile {
    val tiles = 1 shl zoom
    val latitudeRadians = latitude * PI / 180.0
    val x = floor((longitude + 180.0) / 360.0 * tiles).toInt()
    val y = floor((1.0 - ln(tan(latitudeRadians) + 1.0 / cos(latitudeRadians)) / PI) / 2.0 * tiles).toInt()
    return PhoneMapPreviewTile(zoom, x.coerceIn(0, tiles - 1), y.coerceIn(0, tiles - 1))
}

/**
 * The fixed spot a provider's preview shows: Chamonix, unless the provider only covers another
 * region. It never depends on the user's location.
 */
internal fun phoneOnlineMapPreviewTile(provider: OnlineMapProvider): PhoneMapPreviewTile? {
    if (provider.rasterTileUrlTemplate.isBlank()) return null
    val (latitude, longitude) =
        PREVIEW_SPOT_OVERRIDES[provider.id]
            ?: provider.bounds?.let { bounds -> (bounds[1] + bounds[3]) / 2.0 to (bounds[0] + bounds[2]) / 2.0 }
            ?: DEFAULT_PREVIEW_SPOT
    val zoom = PREVIEW_ZOOM.coerceIn(provider.minimumZoom, provider.maximumZoom)
    return phoneMapPreviewTileAt(latitude, longitude, zoom)
}

/** The preview tile's URL, or null for a provider without raster tiles (a vector style). */
internal fun phoneOnlineMapPreviewUrl(provider: OnlineMapProvider): String? =
    phoneOnlineMapPreviewTile(provider)?.let { tile ->
        provider.rasterTileUrlTemplate
            .replace("{z}", tile.zoom.toString())
            .replace("{x}", tile.x.toString())
            .replace("{y}", tile.y.toString())
    }

private const val PREVIEW_ZOOM = 12
private val DEFAULT_PREVIEW_SPOT = 45.9237 to 6.8694

/** Regional providers without declared bounds: a spot inside the area they actually cover. */
private val PREVIEW_SPOT_OVERRIDES =
    mapOf(
        "swiss_image" to (46.0207 to 7.7491),
        "usgs_topo" to (37.7459 to -119.5332),
        "usgs_imagery" to (37.7459 to -119.5332),
        "bkg_topplus_open" to (47.4211 to 10.9853),
    )

/**
 * Downloads each provider's preview tile once and keeps it in app storage; it never refreshes
 * unless the provider's tile address changes. A failed download is retried the next app start.
 */
internal object PhoneOnlineMapPreviews {
    private val client by lazy {
        OkHttpClient
            .Builder()
            .callTimeout(PREVIEW_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
    private val loaded = ConcurrentHashMap<String, ImageBitmap>()
    private val failed = ConcurrentHashMap.newKeySet<String>()
    private val downloadLock = Mutex()

    suspend fun load(
        context: Context,
        provider: OnlineMapProvider,
    ): ImageBitmap? {
        val url = phoneOnlineMapPreviewUrl(provider)
        // The template can carry an API key, so only its hash names the file.
        val key = "${provider.id}-${Integer.toHexString(provider.rasterTileUrlTemplate.hashCode())}"
        return when {
            url == null || key in failed -> null
            else ->
                loaded[key] ?: withContext(Dispatchers.IO) {
                    downloadLock.withLock {
                        loaded[key] ?: readOrDownload(context, key, url)?.also { loaded[key] = it }
                    }
                }
        }
    }

    private fun readOrDownload(
        context: Context,
        key: String,
        url: String,
    ): ImageBitmap? {
        val file = File(File(context.filesDir, PREVIEW_DIRECTORY), key)
        return decode(file.takeIf(File::isFile)?.readBytes()) ?: download(context, url).let { bytes ->
            decode(bytes)?.also {
                runCatching {
                    file.parentFile?.mkdirs()
                    file.writeBytes(requireNotNull(bytes))
                }
            } ?: run {
                failed += key
                null
            }
        }
    }

    private fun download(
        context: Context,
        url: String,
    ): ByteArray? =
        runCatching {
            val request =
                Request
                    .Builder()
                    .url(url)
                    .header("User-Agent", "GlanceMapCompanion/1 (${context.packageName})")
                    .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body.bytes() else null
            }
        }.getOrNull()

    private fun decode(bytes: ByteArray?): ImageBitmap? = bytes?.let(::decodeBitmap)?.asImageBitmap()

    private fun decodeBitmap(bytes: ByteArray) = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)

    private const val PREVIEW_DIRECTORY = "online-map-previews"
    private const val PREVIEW_TIMEOUT_SECONDS = 10L
}

/** A small rounded preview of an online map, or a globe while it loads or when it has none. */
@Composable
internal fun PhoneOnlineMapPreview(
    source: PhoneOnlineMapSource,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val provider = PhoneMapRendererCatalog.providerForOnlineSource(source)
    val image by produceState<ImageBitmap?>(null, source) {
        value = provider?.let { PhoneOnlineMapPreviews.load(context.applicationContext, it) }
    }
    val shape = RoundedCornerShape(8.dp)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .testTag("online-map-preview-${source.name}"),
    ) {
        val loadedImage = image
        if (loadedImage != null) {
            Image(
                loadedImage,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                Icons.Filled.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(size * 0.55f),
            )
        }
    }
}
