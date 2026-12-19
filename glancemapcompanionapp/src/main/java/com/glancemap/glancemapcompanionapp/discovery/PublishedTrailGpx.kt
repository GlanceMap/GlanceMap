package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository

internal fun publishedTrailGpx(trail: PublishedTrail): ByteArray {
    require(trail.canSave) { "Complete route geometry is required" }
    val attribution =
        listOf(
            trail.description,
            listOfNotNull(
                trail.source.name,
                trail.source.trailId,
                trail.source.publisherName,
                trail.source.attribution,
                trail.source.license,
                trail.source.url,
            ).joinToString(" · "),
        ).filter(String::isNotBlank).joinToString("\n\n")
    return buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>")
        append("<gpx version=\"1.1\" creator=\"GlanceMap\" xmlns=\"http://www.topografix.com/GPX/1/1\">")
        append("<metadata><name>${trail.title.gpxEscaped()}</name><desc>${attribution.gpxEscaped()}</desc>")
        append("<link href=\"${trail.source.url.gpxEscaped()}\"><text>${trail.source.name.gpxEscaped()}</text></link>")
        append(
            "</metadata><trk><name>${trail.title.gpxEscaped()}</name><desc>${attribution.gpxEscaped()}</desc><trkseg>",
        )
        trail.geometry.forEachIndexed { index, point ->
            if (index > 0 && point.startsNewSegment) append("</trkseg><trkseg>")
            append("<trkpt lat=\"${point.location.latitude}\" lon=\"${point.location.longitude}\">")
            point.elevationMeters?.let { append("<ele>$it</ele>") }
            append("</trkpt>")
        }
        append("</trkseg></trk></gpx>")
    }.toByteArray(Charsets.UTF_8)
}

/**
 * Saves through the Library's own import flow and returns the saved route's ID. A trail the Library already has is
 * not saved twice.
 */
internal suspend fun RouteLibraryRepository.savePublishedTrail(trail: PublishedTrail): String {
    val saved = saveGpxRoute(trail.title, publishedTrailGpx(trail), publishedTrailId = trail.id)
    return checkNotNull(saved.selectedRouteId)
}

private fun String.gpxEscaped(): String =
    filter { it == '\n' || it == '\r' || it == '\t' || it.code >= 32 }
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")
