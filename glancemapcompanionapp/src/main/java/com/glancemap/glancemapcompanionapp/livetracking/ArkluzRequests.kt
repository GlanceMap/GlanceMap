package com.glancemap.glancemapcompanionapp.livetracking

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import java.util.Locale

internal fun buildArkluzLocationUrl(update: ArkluzLocationUpdate): HttpUrl {
    val urlBuilder =
        update.trackingUrl
            .trim()
            .ifBlank { ArkluzTrackingEndpoint.defaultUrl }
            .toHttpUrl()
            .newBuilder()
            .addQueryParameter("lat", update.latitude.toString())
            .addQueryParameter("lon", update.longitude.toString())
            .addQueryParameter("acc", update.accuracyMeters.toString())
            .addQueryParameter("time", update.epochMilliseconds.toString())
            .addQueryParameter("battery", update.batteryPercent.toString())
            .addQueryParameter("gsm_signal", update.gsmSignalPercent.toString())
            .addQueryParameter("group", update.group)
            .addQueryParameter("pass", update.participantPassword)
            .addQueryParameter("user", update.userName)

    update.altitudeMeters?.let { urlBuilder.addQueryParameter("alt", formatArkluzAltitudeMeters(it)) }
    update.speedMetersPerSecond?.let { urlBuilder.addQueryParameter("speed", it.toString()) }
    update.notificationEmails.takeIf(String::isNotBlank)?.let { urlBuilder.addQueryParameter("email", it) }
    update.alertEmails.takeIf(String::isNotBlank)?.let { urlBuilder.addQueryParameter("alert", it) }
    update.stuckAlarmMinutes.takeIf(String::isNotBlank)?.let { urlBuilder.addQueryParameter("alarm", it) }
    if (update.start) urlBuilder.addEncodedQueryParameter("start", null)
    if (update.stop) urlBuilder.addEncodedQueryParameter("stop", null)
    if (update.pause) urlBuilder.addEncodedQueryParameter("pause", null)
    if (update.resume) urlBuilder.addEncodedQueryParameter("resume", null)
    update.dateId?.takeIf(String::isNotBlank)?.let { urlBuilder.addQueryParameter("date_id", it) }
    return urlBuilder.build()
}

// The JSON batch API is new on Arkluz's side; keep it on the development server until it is validated there.
internal fun usesArkluzJsonBatch(trackingUrl: String): Boolean {
    val normalizedUrl = trackingUrl.trim().trimEnd('/')
    return normalizedUrl == ArkluzTrackingEndpoint.DEVELOPMENT.url
}

internal val JSON_MEDIA_TYPE = "application/json".toMediaType()

private fun ArkluzLocationUpdate.arkluzAction(): String? =
    when {
        start -> "start"
        stop -> "stop"
        pause -> "pause"
        resume -> "resume"
        else -> null
    }

/**
 * Builds the Arkluz JSON body. Session fields come from the last update; `points` is never empty.
 * Unconfirmed with Arkluz: `time` uses epoch seconds as documented, and `date_id` is sent as a top-level field.
 */
internal fun buildArkluzLocationBatchJson(updates: List<ArkluzLocationUpdate>): String {
    require(updates.isNotEmpty()) { "Arkluz requires at least one point" }
    val actions = updates.mapNotNull { it.arkluzAction() }
    require(actions.size <= 1 && (actions.isEmpty() || updates.size == 1)) {
        "A session action is sent with exactly one point"
    }
    val session = updates.last()
    val root = JsonObject()
    root.addProperty("group", session.group)
    root.addProperty("user", session.userName)
    root.addProperty("pass", session.participantPassword)
    session.notificationEmails.takeIf(String::isNotBlank)?.let { root.addProperty("email", it) }
    session.alertEmails.takeIf(String::isNotBlank)?.let { root.addProperty("alert", it) }
    session.stuckAlarmMinutes
        .trim()
        .toIntOrNull()
        ?.let { root.addProperty("alarm", it) }
    actions.firstOrNull()?.let { root.addProperty("action", it) }
    session.dateId?.takeIf(String::isNotBlank)?.let { root.addProperty("date_id", it) }
    val points = JsonArray()
    updates.forEach { update ->
        points.add(
            JsonObject().apply {
                addProperty("lat", update.latitude)
                addProperty("lon", update.longitude)
                update.altitudeMeters?.let { addProperty("alt", Math.round(it * 10.0) / 10.0) }
                update.speedMetersPerSecond?.let { addProperty("speed", it) }
                addProperty("acc", update.accuracyMeters)
                addProperty("time", update.epochMilliseconds / 1000L)
                addProperty("battery", update.batteryPercent)
                addProperty("gsm_signal", update.gsmSignalPercent)
            },
        )
    }
    root.add("points", points)
    return Gson().toJson(root)
}

internal fun formatArkluzAltitudeMeters(
    altitudeMeters: Double,
): String = String.format(Locale.US, "%.1f", altitudeMeters)

internal fun buildArkluzSmsSupportUrl(
    trackingUrl: String,
    phoneNumber: String,
    apiKey: String,
): HttpUrl {
    val baseUrl =
        trackingUrl
            .trim()
            .ifBlank { ArkluzTrackingEndpoint.defaultUrl }
            .toHttpUrl()
    val urlBuilder =
        baseUrl
            .newBuilder()
            .addQueryParameter("q", "sms")
            .addQueryParameter("sms", phoneNumber)
    val isTrustedArkluzUrl =
        baseUrl.isHttps && baseUrl.host.equals(ARKLUZ_API_HOST, ignoreCase = true)

    if (apiKey.isNotBlank() && isTrustedArkluzUrl) {
        urlBuilder.addQueryParameter("key", apiKey)
    }
    return urlBuilder.build()
}

private const val ARKLUZ_API_HOST = "arkluz.com"
