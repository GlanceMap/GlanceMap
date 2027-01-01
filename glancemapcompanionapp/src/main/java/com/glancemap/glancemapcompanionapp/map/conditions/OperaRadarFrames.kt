package com.glancemap.glancemapcompanionapp.map.conditions

import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

// The European composite's files: one every five minutes, about five minutes old when it arrives, kept for a day.

internal const val OPERA_RADAR_HOST = "s3.r1.cloud.eumetsat.int"
private const val OPERA_BUCKET_URL = "https://$OPERA_RADAR_HOST/openradar-24h/"
private val minuteFormat = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmm").withZone(ZoneOffset.UTC)
private val dayFormat = DateTimeFormatter.ofPattern("yyyy/MM/dd").withZone(ZoneOffset.UTC)
private val frameFile = Regex("""OPERA@(\d{8}T\d{4})@0@DBZH\.tiff""")

/** The radar must not pass for current weather when it is older than this. */
internal val OPERA_RADAR_MAX_AGE: Duration = Duration.ofMinutes(20)

internal fun operaFrameName(frame: Instant): String = minuteFormat.format(frame)

internal fun operaFrameOf(name: String): Instant? {
    val time = runCatching { LocalDateTime.parse(name, minuteFormat) }.getOrNull()
    return time?.toInstant(ZoneOffset.UTC)
}

private fun operaFolder(day: Instant) = "${dayFormat.format(day)}/OPERA/COMP/"

internal fun operaFrameUrl(frame: Instant): String {
    val file = "OPERA@${operaFrameName(frame)}@0@DBZH.tiff"
    return OPERA_BUCKET_URL + operaFolder(frame) + file
}

/** The lists that hold the frames young enough to show, newest day first; two just after midnight UTC. */
internal fun operaFrameListUrls(now: Instant): List<String> {
    val oldest = now - OPERA_RADAR_MAX_AGE
    return listOf(now, oldest).distinctBy(::operaFolder).map { day ->
        val folder = operaFolder(day)
        "$OPERA_BUCKET_URL?list-type=2&max-keys=100&prefix=$folder&start-after=${folder}OPERA@${operaFrameName(oldest)}"
    }
}

/** The newest frame in a list that is neither too old nor in the future. */
internal fun parseOperaFrame(
    list: String,
    now: Instant,
): Instant? =
    frameFile
        .findAll(list)
        .mapNotNull { usableOperaFrame(operaFrameOf(it.groupValues[1]), now) }
        .maxOrNull()

internal fun usableOperaFrame(
    frame: Instant?,
    now: Instant,
): Instant? = frame?.takeIf { !it.isAfter(now) && Duration.between(it, now) <= OPERA_RADAR_MAX_AGE }
