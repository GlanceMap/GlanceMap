package com.glancemap.glancemapcompanionapp.map.maplibre

import okhttp3.Interceptor
import okhttp3.Response

private const val SEAMAP_HOST = "tiles.openwaters.io"
private const val SEAMAP_ICON_SHEETS_PATH = "/seamap/sprites/"
private const val HTTP_OK = 200
private const val HTTP_NOT_MODIFIED = 304

/** One day: a new chart symbol may show that much later, and image and index still expire together. */
internal const val SEAMAP_ICON_SHEET_CACHE_CONTROL = "public, max-age=86400"

/**
 * Lets MapLibre keep Seamap's icon sheet for a day. The server marks it as expired on arrival and answers a check
 * for changes with the whole file again, so MapLibre downloaded the same 1.8 MB about every 30 seconds for as long
 * as Seamap was shown. Only the lifetime changes: MapLibre stores the sheet in its own tile cache as before.
 */
internal object PhoneSeamapIconSheets : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val url = chain.request().url
        val response = chain.proceed(chain.request())
        val kept = response.code == HTTP_OK || response.code == HTTP_NOT_MODIFIED
        if (!kept || !isSeamapIconSheet(url.host, url.encodedPath)) return response
        return response
            .newBuilder()
            .header("Cache-Control", SEAMAP_ICON_SHEET_CACHE_CONTROL)
            .removeHeader("Expires")
            .removeHeader("Pragma")
            .build()
    }
}

internal fun isSeamapIconSheet(
    host: String,
    path: String,
): Boolean = host == SEAMAP_HOST && path.startsWith(SEAMAP_ICON_SHEETS_PATH)
