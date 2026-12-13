package com.glancemap.glancemapcompanionapp.brouter

import android.os.SystemClock
import com.glancemap.glancemapcompanionapp.diagnostics.PhoneDebugCapture
import com.glancemap.trailcore.routing.BRouterRouteRequest
import kotlinx.coroutines.CancellationException
import java.io.File

/** How a route request was answered, for the debug capture. */
internal enum class PhoneRoutingSource(
    val token: String,
) {
    OFFLINE("offline"),
    ONLINE("online"),
    OFFLINE_THEN_ONLINE("offline_then_online"),
}

/**
 * The 5° routing files a request's waypoints span: every file of their bounding box, so a section between two
 * covered points does not cross a missing file in between. A route may still leave that box; offline routing
 * then fails and the online fallback answers.
 */
internal fun phoneRoutingFileNames(request: BRouterRouteRequest): List<String> {
    val points = listOf(request.origin) + request.viaPoints + request.destination
    val box =
        RoutingBBox(
            minLon = points.minOf { it.longitude },
            minLat = points.minOf { it.latitude },
            maxLon = points.maxOf { it.longitude } + ROUTING_BOX_PAD_DEGREES,
            maxLat = points.maxOf { it.latitude } + ROUTING_BOX_PAD_DEGREES,
        )
    return BRouterTileMath.tileFileNamesForBbox(box)
}

/** True when every routing file the request spans is on the phone (not an empty or partial file). */
internal fun phoneRoutingFilesCover(
    request: BRouterRouteRequest,
    routingDirectory: File,
): Boolean =
    phoneRoutingFileNames(request).all { name ->
        File(routingDirectory, name).let { file -> file.isFile && file.length() > 0L }
    }

/**
 * With Online routing on and the routing files for the route on the phone, routes offline first: the hosted
 * server can be slow or refuse work when busy. Any offline failure (no route found, data outside the files)
 * then asks the server, so a route that worked online before still does. If that fails too, the offline error
 * is attached to the online one.
 */
internal suspend fun <T> routePhoneOfflineFirst(
    offline: suspend () -> T,
    online: suspend () -> T,
): Pair<T, PhoneRoutingSource> =
    try {
        offline() to PhoneRoutingSource.OFFLINE
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (
        @Suppress("TooGenericExceptionCaught") offlineError: Exception,
    ) {
        try {
            online() to PhoneRoutingSource.OFFLINE_THEN_ONLINE
        } catch (
            @Suppress("TooGenericExceptionCaught") onlineError: Exception,
        ) {
            if (onlineError !is CancellationException) onlineError.addSuppressed(offlineError)
            throw onlineError
        }
    }

/**
 * Logs one routing request without coordinates or server text: `event=route source=… points=… duration_ms=…
 * result=ok|failed|cancelled`, and `error=` with the exception type on a failure.
 */
internal suspend fun <T> logPhoneRouting(
    request: BRouterRouteRequest,
    plannedSource: PhoneRoutingSource,
    route: suspend () -> Pair<T, PhoneRoutingSource>,
): T {
    val startedAt = SystemClock.elapsedRealtime()
    val points = request.viaPoints.size + 2

    fun log(
        source: PhoneRoutingSource,
        result: String,
    ) = PhoneDebugCapture.log(
        PHONE_ROUTING_TAG,
        "event=route source=${source.token} points=$points " +
            "duration_ms=${SystemClock.elapsedRealtime() - startedAt} $result",
    )
    return try {
        val (output, source) = route()
        log(source, "result=ok")
        output
    } catch (cancelled: CancellationException) {
        log(plannedSource, "result=cancelled")
        throw cancelled
    } catch (
        @Suppress("TooGenericExceptionCaught") error: Exception,
    ) {
        log(plannedSource, "result=failed error=${error.javaClass.simpleName}")
        throw error
    }
}

private const val PHONE_ROUTING_TAG = "PhoneRouting"

/** Keeps a box of one point (or one line of latitude or longitude) from being empty. */
private const val ROUTING_BOX_PAD_DEGREES = 1e-6
