package com.glancemap.glancemapcompanionapp.map.maplibre

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhonePerformanceTelemetry
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

/**
 * Times MapLibre's network requests (tiles, styles, glyphs, sprites) for the debug capture's online map
 * summary. MapLibre answers from its own cache before reaching OkHttp, so only network requests are
 * counted. URLs are never recorded: tile URLs can carry provider keys.
 */
internal object PhoneOnlineMapRequestTiming : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        if (!PhonePerformanceTelemetry.isCollecting()) return chain.proceed(chain.request())
        val startedAt = SystemClock.elapsedRealtime()
        val response =
            try {
                chain.proceed(chain.request())
            } catch (error: IOException) {
                val durationMs = SystemClock.elapsedRealtime() - startedAt
                PhonePerformanceTelemetry.recordOnlineRequest(durationMs, failed = true, bytes = 0L)
                throw error
            }
        PhonePerformanceTelemetry.recordOnlineRequest(
            durationMs = SystemClock.elapsedRealtime() - startedAt,
            failed = !response.isSuccessful && response.code != HTTP_NOT_MODIFIED,
            bytes = response.body.contentLength(),
        )
        return response
    }

    private const val HTTP_NOT_MODIFIED = 304
}
