package com.glancemap.glancemapcompanionapp.map.gpx

import android.content.Context
import com.glancemap.glancemapcompanionapp.map.storage.PhoneRebuildableCacheFile
import com.glancemap.glancemapcompanionapp.map.storage.phoneAppInstallStamp
import com.glancemap.glancemapcompanionapp.map.storage.readNullable
import com.glancemap.glancemapcompanionapp.map.storage.readText
import com.glancemap.glancemapcompanionapp.map.storage.writeNullable
import com.glancemap.glancemapcompanionapp.map.storage.writeText
import com.glancemap.glancemapcompanionapp.routes.ParsedCompanionRoute
import com.glancemap.glancemapcompanionapp.routes.RecordedActivityStatistics
import com.glancemap.glancemapcompanionapp.routes.RouteWaypoint
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.profile.TrailGuidanceHint
import com.glancemap.trailcore.profile.TrailGuidanceHintSource
import com.glancemap.trailcore.profile.TrailPoint
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File

/**
 * Keeps parsed GPX files between starts of the app, because reading their XML is the slow part of showing the tracks.
 * A file is found by the checksum of its whole contents, so a changed GPX is never mistaken for the old one. The
 * least recently used files go when [maxBytes] is reached, and Android may clear them all.
 */
internal class PhoneGpxParsedStore(
    private val directory: File,
    private val stamp: Long,
    private val maxBytes: Long = MAX_BYTES,
) {
    fun load(contentHash: String): ParsedCompanionRoute? {
        val file = File(directory, contentHash)
        return PhoneRebuildableCacheFile(file, stamp)
            .load(DataInputStream::readParsedRoute)
            ?.also { file.setLastModified(System.currentTimeMillis()) }
    }

    fun save(
        contentHash: String,
        parsed: ParsedCompanionRoute,
    ) {
        val file = PhoneRebuildableCacheFile(File(directory, contentHash), stamp)
        file.save { output -> output.writeParsedRoute(parsed) }
        trim()
    }

    private fun trim() {
        val files = directory.listFiles().orEmpty().sortedByDescending(File::lastModified)
        var kept = 0L
        files.forEach { file ->
            kept += file.length()
            if (kept > maxBytes) file.delete()
        }
    }

    companion object {
        private const val MAX_BYTES = 48L * 1024 * 1024

        fun of(context: Context): PhoneGpxParsedStore {
            val directory = File(context.cacheDir, "parsed-gpx")
            return PhoneGpxParsedStore(directory, phoneAppInstallStamp(context))
        }
    }
}

private fun DataOutputStream.writeParsedRoute(parsed: ParsedCompanionRoute) {
    writeNullable(parsed.title, DataOutputStream::writeText)
    writeInt(parsed.points.size)
    parsed.points.forEach { point -> writePoint(point) }
    writeInt(parsed.waypoints.size)
    parsed.waypoints.forEach { waypoint ->
        writeLocation(waypoint.location)
        writeNullable(waypoint.title, DataOutputStream::writeText)
        writeNullable(waypoint.description, DataOutputStream::writeText)
    }
    writeNullable(parsed.activityStatistics, DataOutputStream::writeStatistics)
}

private fun DataInputStream.readParsedRoute(): ParsedCompanionRoute =
    ParsedCompanionRoute(
        title = readNullable(DataInputStream::readText),
        points = List(readInt()) { readPoint() },
        waypoints =
            List(readInt()) {
                RouteWaypoint(
                    location = readLocation(),
                    title = readNullable(DataInputStream::readText),
                    description = readNullable(DataInputStream::readText),
                )
            },
        activityStatistics = readNullable(DataInputStream::readStatistics),
    )

private fun DataOutputStream.writeLocation(location: GeoPoint) {
    writeDouble(location.latitude)
    writeDouble(location.longitude)
}

private fun DataInputStream.readLocation(): GeoPoint = GeoPoint(latitude = readDouble(), longitude = readDouble())

private fun DataOutputStream.writePoint(point: TrailPoint) {
    writeLocation(point.location)
    writeNullable(point.elevationMeters, DataOutputStream::writeDouble)
    writeBoolean(point.startsNewSegment)
    writeNullable(point.guidanceHint) { hint ->
        writeNullable(hint.commandCode, DataOutputStream::writeText)
        writeNullable(hint.message, DataOutputStream::writeText)
        writeInt(hint.source.ordinal)
    }
    writeBoolean(point.hasTimestamp)
    writeNullable(point.timestampMillis, DataOutputStream::writeLong)
    writeBoolean(point.hasPlaybackDiscontinuity)
}

private fun DataInputStream.readPoint(): TrailPoint =
    TrailPoint(
        location = readLocation(),
        elevationMeters = readNullable(DataInputStream::readDouble),
        startsNewSegment = readBoolean(),
        guidanceHint =
            readNullable {
                TrailGuidanceHint(
                    commandCode = readNullable(DataInputStream::readText),
                    message = readNullable(DataInputStream::readText),
                    source = TrailGuidanceHintSource.entries[readInt()],
                )
            },
        hasTimestamp = readBoolean(),
        timestampMillis = readNullable(DataInputStream::readLong),
        hasPlaybackDiscontinuity = readBoolean(),
    )

private fun DataOutputStream.writeStatistics(statistics: RecordedActivityStatistics) {
    writeNullable(statistics.activityProfile, DataOutputStream::writeText)
    writeInt(statistics.pointCount)
    listOf(
        statistics.distanceMeters,
        statistics.durationSeconds,
        statistics.totalDurationSeconds,
        statistics.elevationGainMeters,
        statistics.elevationLossMeters,
        statistics.averageSpeedMps,
        statistics.fastestSpeedMps,
        statistics.caloriesGrossKcal,
        statistics.caloriesActiveKcal,
        statistics.caloriesRestingKcal,
    ).forEach { value -> writeNullable(value, DataOutputStream::writeDouble) }
    listOf(
        statistics.averageHeartRateBpm,
        statistics.maxHeartRateBpm,
        statistics.averagePowerWatts,
        statistics.maxPowerWatts,
        statistics.averageCadenceSpm,
        statistics.maxCadenceSpm,
        statistics.stepCount,
    ).forEach { value -> writeNullable(value, DataOutputStream::writeInt) }
}

/** Named arguments are read in the order they are written here, which is the order of [writeStatistics]. */
private fun DataInputStream.readStatistics(): RecordedActivityStatistics =
    RecordedActivityStatistics(
        activityProfile = readNullable(DataInputStream::readText),
        pointCount = readInt(),
        distanceMeters = readNullable(DataInputStream::readDouble),
        durationSeconds = readNullable(DataInputStream::readDouble),
        totalDurationSeconds = readNullable(DataInputStream::readDouble),
        elevationGainMeters = readNullable(DataInputStream::readDouble),
        elevationLossMeters = readNullable(DataInputStream::readDouble),
        averageSpeedMps = readNullable(DataInputStream::readDouble),
        fastestSpeedMps = readNullable(DataInputStream::readDouble),
        caloriesGrossKcal = readNullable(DataInputStream::readDouble),
        caloriesActiveKcal = readNullable(DataInputStream::readDouble),
        caloriesRestingKcal = readNullable(DataInputStream::readDouble),
        averageHeartRateBpm = readNullable(DataInputStream::readInt),
        maxHeartRateBpm = readNullable(DataInputStream::readInt),
        averagePowerWatts = readNullable(DataInputStream::readInt),
        maxPowerWatts = readNullable(DataInputStream::readInt),
        averageCadenceSpm = readNullable(DataInputStream::readInt),
        maxCadenceSpm = readNullable(DataInputStream::readInt),
        stepCount = readNullable(DataInputStream::readInt),
    )
