package com.glancemap.glancemapcompanionapp.brouter

import android.content.Context
import android.content.res.AssetManager
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.storage.PhoneOfflineStorage
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.trailcore.routing.BRouterEngine
import com.glancemap.trailcore.routing.BRouterFileLayout
import com.glancemap.trailcore.routing.BRouterRouteOutput
import com.glancemap.trailcore.routing.BRouterRoutePreset
import com.glancemap.trailcore.routing.BRouterRouteRequest
import com.glancemap.trailcore.routing.buildBRouterProfileParams
import com.glancemap.trailcore.routing.normalizeBRouterErrorMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** BRouter online answered that it has no route between these points; asking for fewer of them may still work. */
internal class PhoneBRouterNoRouteException(
    message: String,
    cause: Throwable? = null,
) : IOException(message, cause)

/** Android adapter for local routing packs or the hosted BRouter routing service. */
internal class PhoneBRouterRoutePlanner(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val storage = PhoneOfflineStorage(appContext)
    private val settings = PhoneGeneralSettingsPreferences(appContext)
    private val onlineClient by lazy {
        OkHttpClient
            .Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(65, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    /**
     * Online routing off: the routing files on this phone. On: the same files first when they cover the route,
     * with BRouter online as the fallback, otherwise BRouter online. Each request is logged for the capture.
     */
    @Suppress("TooGenericExceptionCaught") // BRouter and the hosted endpoint expose varied failure types.
    suspend fun createRoute(request: BRouterRouteRequest): BRouterRouteOutput =
        withContext(Dispatchers.IO) {
            val online = settings.isOnlineRoutingEnabled()
            val offlineFirst = online && phoneRoutingFilesCover(request, storage.routingDirectory())
            val planned =
                when {
                    !online -> PhoneRoutingSource.OFFLINE
                    offlineFirst -> PhoneRoutingSource.OFFLINE_THEN_ONLINE
                    else -> PhoneRoutingSource.ONLINE
                }
            try {
                logPhoneRouting(request, planned) {
                    when (planned) {
                        PhoneRoutingSource.OFFLINE -> createOfflineRoute(request) to planned
                        PhoneRoutingSource.ONLINE -> createOnlineRoute(request) to planned
                        PhoneRoutingSource.OFFLINE_THEN_ONLINE ->
                            routePhoneOfflineFirst({ createOfflineRoute(request) }, { createOnlineRoute(request) })
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message =
                    if (online) {
                        error.message?.takeIf(String::isNotBlank) ?: "Online BRouter routing failed."
                    } else {
                        normalizeBRouterErrorMessage(error.message.orEmpty())
                    }
                throw IllegalStateException(message, error)
            }
        }

    suspend fun createOfflinePreview(
        request: BRouterRouteRequest,
        title: String,
    ): BRouterRouteOutput =
        offlinePreviewMutex.withLock {
            withContext(Dispatchers.IO) { createOfflineRoute(request, title) }
        }

    /**
     * Installs the bundled profiles and parses [request]'s profile, so the first offline preview
     * after Live Routing is turned on does not pay for them.
     */
    suspend fun warmUpOfflinePreview(request: BRouterRouteRequest) {
        offlinePreviewMutex.withLock {
            withContext(Dispatchers.IO) {
                ensureBundledProfilesInstalled()
                BRouterEngine(
                    BRouterFileLayout(
                        segmentsDirectory = storage.routingDirectory(),
                        profilesDirectory = storage.profilesDirectory(),
                    ),
                ).warmUpProfile(request)
            }
        }
    }

    private suspend fun createOfflineRoute(
        request: BRouterRouteRequest,
        title: String? = null,
    ): BRouterRouteOutput =
        suspendCancellableCoroutine { continuation ->
            continuation.resumeWith(
                runCatching {
                    ensureBundledProfilesInstalled()
                    continuation.context.ensureActive()
                    val stamp = System.currentTimeMillis()
                    val engine =
                        BRouterEngine(
                            BRouterFileLayout(
                                segmentsDirectory = storage.routingDirectory(),
                                profilesDirectory = storage.profilesDirectory(),
                            ),
                        )
                    val attempt =
                        engine.route(request, onCancelAvailable = { cancel ->
                            continuation.invokeOnCancellation { cancel() }
                        })
                    continuation.context.ensureActive()
                    engine.output(
                        attempt = attempt,
                        title = title ?: "BRouter route $stamp",
                        fileName = "route-$stamp.gpx",
                    )
                },
            )
        }

    @Suppress("TooGenericExceptionCaught") // Keeps the existing failure handling unchanged.
    suspend fun createOnlineRoute(
        request: BRouterRouteRequest,
        title: String? = null,
    ): BRouterRouteOutput =
        withContext(Dispatchers.IO) {
            val stamp = System.currentTimeMillis()
            val routeTitle = title ?: "GlanceMap route $stamp"
            val gpxBytes =
                onlineClient
                    .newCall(
                        Request
                            .Builder()
                            .url(onlineRouteUrl(request, routeTitle))
                            .header("User-Agent", "GlanceMapCompanion/1")
                            .header("Accept", "application/gpx+xml")
                            .get()
                            .build(),
                    ).awaitRouteBytes()
            val parsed =
                try {
                    ByteArrayInputStream(gpxBytes).use { source -> CompanionGpxRouteParser.parse(source) }
                } catch (error: Exception) {
                    val responseText =
                        gpxBytes
                            .toString(Charsets.UTF_8)
                            .trim()
                            .replace('\n', ' ')
                            .take(MAX_ERROR_MESSAGE_CHARS)
                    val message =
                        if (responseText.isBlank() || responseText.startsWith("<?xml", ignoreCase = true)) {
                            "BRouter returned an invalid GPX response."
                        } else {
                            responseText
                        }
                    throw PhoneBRouterNoRouteException(message, error)
                }
            BRouterRouteOutput(
                fileName = "route-$stamp.gpx",
                title = parsed.title ?: routeTitle,
                gpxBytes = gpxBytes,
                points = parsed.points,
            )
        }

    private fun onlineRouteUrl(
        request: BRouterRouteRequest,
        title: String,
    ): HttpUrl {
        val waypoints = listOf(request.origin) + request.viaPoints + request.destination
        val builder =
            HttpUrl
                .Builder()
                .scheme("https")
                .host(ONLINE_BROUTER_HOST)
                .addPathSegment(ONLINE_BROUTER_PATH)
                .addQueryParameter(
                    "lonlats",
                    waypoints.joinToString("|") { point -> "${point.longitude},${point.latitude}" },
                ).addQueryParameter("profile", request.preset.onlineProfile())
                .addQueryParameter("format", "gpx")
                .addQueryParameter("trackname", title)
                .addQueryParameter("timode", "4")
                .addQueryParameter("exportWaypoints", "1")

        buildBRouterProfileParams(request).forEach { (name, value) ->
            builder.addQueryParameter("profile:$name", value)
        }
        return builder.build()
    }

    private fun BRouterRoutePreset.onlineProfile(): String =
        when (this) {
            BRouterRoutePreset.BALANCED_HIKE,
            BRouterRoutePreset.PREFER_TRAILS,
            BRouterRoutePreset.PREFER_EASIEST,
            BRouterRoutePreset.CUSTOM_HIKE,
            -> "hiking-mountain"

            BRouterRoutePreset.BIKE_TOURING -> "trekking"
            BRouterRoutePreset.BIKE_ROAD -> "fastbike"
            BRouterRoutePreset.BIKE_QUIET_ROAD -> "fastbike-verylowtraffic"
            BRouterRoutePreset.BIKE_GRAVEL -> "gravel"
            BRouterRoutePreset.BIKE_MTB -> "mtb"
        }

    private fun ensureBundledProfilesInstalled() =
        synchronized(profileInstallLock) {
            val profilesDirectory = storage.profilesDirectory()
            PROFILE_FILE_NAMES.forEach { fileName ->
                appContext.assets.copyAssetIfNeeded(
                    assetPath = "profiles2/$fileName",
                    targetFile = File(profilesDirectory, fileName),
                )
            }
            appContext.assets.copyAssetIfNeeded(
                assetPath = "profiles2/hiking-mountain.brf",
                targetFile = File(profilesDirectory, "dummy.brf"),
            )
        }

    private suspend fun Call.awaitRouteBytes(): ByteArray =
        suspendCancellableCoroutine { continuation ->
            continuation.invokeOnCancellation { cancel() }
            enqueue(
                object : Callback {
                    override fun onFailure(
                        call: Call,
                        e: IOException,
                    ) {
                        if (continuation.isActive) continuation.resumeWithException(e)
                    }

                    override fun onResponse(
                        call: Call,
                        response: Response,
                    ) {
                        val result =
                            runCatching {
                                response.use { current ->
                                    if (!current.isSuccessful) {
                                        val details =
                                            current
                                                .peekBody(MAX_ERROR_BODY_BYTES.toLong())
                                                .string()
                                                .trim()
                                                .replace('\n', ' ')
                                                .take(MAX_ERROR_MESSAGE_CHARS)
                                        val suffix = if (details.isBlank()) "" else ": $details"
                                        val message = "BRouter returned HTTP ${current.code}$suffix."
                                        // Busy or closed to the app is not about these points.
                                        val aboutPoints = current.code == HTTP_BAD_REQUEST
                                        if (aboutPoints) throw PhoneBRouterNoRouteException(message)
                                        throw IOException(message)
                                    }
                                    current.readBoundedRouteBytes()
                                }
                            }
                        if (continuation.isActive) {
                            result.fold(
                                onSuccess = { bytes -> continuation.resume(bytes) },
                                onFailure = { error -> continuation.resumeWithException(error) },
                            )
                        }
                    }
                },
            )
        }

    private fun Response.readBoundedRouteBytes(): ByteArray {
        val responseBody = body
        val contentLength = responseBody.contentLength()
        if (contentLength > MAX_ROUTE_RESPONSE_BYTES) throw IOException("BRouter response is too large.")
        val output = ByteArrayOutputStream()
        responseBody.byteStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (output.size() + count > MAX_ROUTE_RESPONSE_BYTES) {
                    throw IOException("BRouter response is too large.")
                }
                output.write(buffer, 0, count)
            }
        }
        return output.toByteArray()
    }

    private companion object {
        val offlinePreviewMutex = Mutex()
        val profileInstallLock = Any()
        const val ONLINE_BROUTER_HOST = "brouter.de"
        const val ONLINE_BROUTER_PATH = "brouter"
        const val HTTP_BAD_REQUEST = 400
        const val BUFFER_BYTES = 8 * 1024
        const val MAX_ROUTE_RESPONSE_BYTES = 10 * 1024 * 1024
        const val MAX_ERROR_BODY_BYTES = 4 * 1024
        const val MAX_ERROR_MESSAGE_CHARS = 240
        val PROFILE_FILE_NAMES =
            listOf(
                "lookups.dat",
                "hiking-mountain.brf",
                "trekking.brf",
                "fastbike.brf",
                "fastbike-verylowtraffic.brf",
                "gravel.brf",
                "mtb.brf",
            )
    }
}

private fun AssetManager.copyAssetIfNeeded(
    assetPath: String,
    targetFile: File,
) = installIfChanged(open(assetPath).use { it.readBytes() }, targetFile)

/**
 * Compares the content, so a file cut short by a killed app, or left from an older version of it, is replaced.
 * An unchanged file keeps its date, by which BRouter knows a profile it has read already.
 */
internal fun installIfChanged(
    content: ByteArray,
    target: File,
) {
    if (target.isFile && target.length() == content.size.toLong() && target.readBytes().contentEquals(content)) return
    target.parentFile?.mkdirs()
    val temporary = File(target.path + ".part")
    temporary.writeBytes(content)
    if (!temporary.renameTo(target)) throw IOException("Could not install ${target.name}")
}
