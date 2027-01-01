package com.glancemap.glancemapcompanionapp.map.conditions

import android.graphics.Bitmap
import com.glancemap.glancemapcompanionapp.map.maplibre.PhoneOnlineMapRequestTiming
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import java.io.ByteArrayOutputStream

/**
 * Downloads the live overlays' tiles where MapLibre does not draw the map. Like MapLibre's client it leaves the
 * European radar to [OperaRadarTiles] and snow to [SnowCoverTiles], so both share the parts already in memory. It has
 * no disk cache on purpose: rain radar, lightning and heat hotspots must not show an old image as the current one.
 */
internal val phoneConditionsHttp: OkHttpClient by lazy {
    OkHttpClient
        .Builder()
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
            chain.proceed(request.header("User-Agent", "GlanceMapCompanion/1").build())
        }.addInterceptor(OperaRadarTiles)
        .addInterceptor(PhoneOnlineMapRequestTiming)
        // After the timing, which then counts a snow tile once and not its many downloads.
        .addInterceptor(SnowCoverTiles)
        .build()
}

/** The answer to a request for a tile the app makes itself; a null [png] means there is no such tile. */
internal fun conditionsTileAnswer(
    request: Request,
    png: ByteArray?,
    maxAgeSeconds: Long,
): Response =
    Response
        .Builder()
        .request(request)
        .protocol(Protocol.HTTP_1_1)
        .code(if (png == null) 404 else 200)
        .message(if (png == null) "No such tile" else "OK")
        .header("Cache-Control", "max-age=$maxAgeSeconds")
        .body((png ?: ByteArray(0)).toResponseBody("image/png".toMediaType()))
        .build()

internal fun conditionsTilePng(
    pixels: IntArray,
    size: Int,
): ByteArray {
    val bitmap = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    return ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        bitmap.recycle()
        out.toByteArray()
    }
}

/** Keeps the [size] entries used last. Not safe for several threads by itself. */
internal fun <K, V> recent(size: Int): MutableMap<K, V> =
    object : LinkedHashMap<K, V>(size, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = this.size > size
    }
