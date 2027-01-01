package com.glancemap.glancemapcompanionapp.map.maplibre

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhonePerformanceTelemetry
import com.glancemap.glancemapcompanionapp.diagnostics.captureErrorClass
import com.glancemap.glancemapcompanionapp.map.conditions.PhoneOverlayTileTiming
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
                // MapLibre cancels tiles it no longer needs while the map moves; those are not failures.
                val cancelled = chain.call().isCanceled()
                PhonePerformanceTelemetry.recordOnlineRequest(durationMs, !cancelled, bytes = 0L, cancelled)
                if (!cancelled) {
                    val host = chain.request().url.host
                    PhoneOverlayTileTiming.record(host, durationMs, captureErrorClass(error), startedAt)
                }
                throw error
            }
        val durationMs = SystemClock.elapsedRealtime() - startedAt
        val failed = !response.isSuccessful && response.code != HTTP_NOT_MODIFIED
        PhonePerformanceTelemetry.recordOnlineRequest(durationMs, failed, bytes = response.body.contentLength())
        // Rain radar, heat hotspot and sea mark tiles are also summed up on their own, by host only.
        PhoneOverlayTileTiming.record(
            chain.request().url.host,
            durationMs,
            failure = if (failed) "http_${response.code}" else null,
            nowMs = startedAt,
        )
        return response
    }

    private const val HTTP_NOT_MODIFIED = 304
}
