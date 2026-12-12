package com.glancemap.glancemapcompanionapp.gpxopen

import android.content.Context
import android.net.Uri
import com.glancemap.glancemapcompanionapp.library.PhoneLibraryActivity
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxItem
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxSettingsPreferences
import com.glancemap.glancemapcompanionapp.map.gpx.PhoneMapGpxTrack
import com.glancemap.glancemapcompanionapp.map.gpx.buildPhoneMapGpxAnalysis
import com.glancemap.glancemapcompanionapp.map.gpx.phoneGpxDisplayNameFromFileName
import com.glancemap.glancemapcompanionapp.map.settings.PhoneGeneralSettingsPreferences
import com.glancemap.glancemapcompanionapp.refuges.GpxWaypointPoiImporter
import com.glancemap.glancemapcompanionapp.routes.CompanionGpxRouteParser
import com.glancemap.glancemapcompanionapp.routes.RouteLibraryRepository
import com.glancemap.glancemapcompanionapp.transfer.resolveGpxFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileNotFoundException

/** Reads an opened GPX into what the sheet shows, without storing anything. */
internal class PhoneGpxOpenReader(
    private val context: Context,
    private val repository: RouteLibraryRepository,
) {
    /** Null when the file cannot be read or holds neither a track nor a waypoint. */
    @Suppress("TooGenericExceptionCaught") // Providers and XML parsers fail in many unchecked ways.
    suspend fun read(uri: Uri): PhoneGpxOpenFile? =
        withContext(Dispatchers.IO) {
            try {
                readFile(uri)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
        }

    private suspend fun readFile(uri: Uri): PhoneGpxOpenFile? {
        val input = context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException()
        val bytes = input.use(CompanionGpxRouteParser::readBoundedGpx)
        val parsed = CompanionGpxRouteParser.parseContents(bytes.inputStream())
        val text = bytes.takeIf { it.size <= MAX_WAYPOINT_TEXT_BYTES }?.decodeToString()
        val poiCount = text?.takeIf { parsed.waypoints.isNotEmpty() }?.let(::countPois) ?: 0
        if (parsed.points.isEmpty() && poiCount == 0) return null
        val fileName = resolveGpxFileName(context, uri, text)
        val displayName = phoneGpxDisplayNameFromFileName(fileName)
        return PhoneGpxOpenFile(
            uri = uri,
            fileName = fileName,
            displayName = displayName,
            points = parsed.points,
            waypoints = parsed.waypoints,
            poiCount = poiCount,
            analysis =
                parsed.points.takeIf { it.isNotEmpty() }?.let { points ->
                    buildPhoneMapGpxAnalysis(
                        item =
                            PhoneMapGpxItem(
                                id = OPENED_TRACK_ID,
                                displayName = displayName,
                                track = PhoneMapGpxTrack(OPENED_TRACK_ID, points),
                                enabled = false,
                            ),
                        settings = PhoneMapGpxSettingsPreferences(context).load(),
                        generalSettings = PhoneGeneralSettingsPreferences(context).load(),
                    )
                },
            defaultActivity =
                if (parsed.activityStatistics?.activityProfile.equals("BIKE", ignoreCase = true)) {
                    PhoneLibraryActivity.BIKE
                } else {
                    PhoneLibraryActivity.HIKE
                },
            existing = if (parsed.points.isEmpty()) null else repository.findRouteByContent(bytes),
        )
    }

    private fun countPois(text: String): Int {
        val importer = GpxWaypointPoiImporter(context)
        return runCatching { importer.countWaypointPois(text) }.getOrDefault(0)
    }

    private companion object {
        const val OPENED_TRACK_ID = "opened"
        const val MAX_WAYPOINT_TEXT_BYTES = 12 * 1024 * 1024
    }
}
