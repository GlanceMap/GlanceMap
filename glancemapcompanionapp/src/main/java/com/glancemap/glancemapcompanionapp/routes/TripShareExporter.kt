package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.glancemap.glancemapcompanionapp.R
import java.io.File

/** Plan text plus one GPX per hiking day, ready for the Android share sheet. */
data class TripShare(
    val text: String,
    val files: List<Uri>,
)

/**
 * Builds what Share sends for one or more trips: a readable day-by-day plan and each hiking day's GPX
 * (a day section is exported on its own), copied under names a recipient can recognise.
 */
internal class TripShareExporter(
    private val context: Context,
    private val tripPlanRepository: TripPlanRepository = TripPlanRepository(context),
    private val routeLibraryRepository: RouteLibraryRepository = RouteLibraryRepository(context),
) {
    suspend fun export(tripIds: Collection<String>): TripShare {
        val index = tripPlanRepository.load()
        val routeNames = routeLibraryRepository.load().routes.associate { it.id to it.displayName }
        val shareDirectory = File(context.cacheDir, SHARE_DIRECTORY).apply { deleteRecursively() }
        shareDirectory.mkdirs()
        val usedNames = mutableSetOf<String>()
        val files = mutableListOf<Uri>()
        val sections =
            index.trips.filter { it.id in tripIds }.map { trip ->
                val days = index.days.filter { it.tripId == trip.id }.sortedBy(TripPlanDay::dayNumber)
                days.tripShareableDays(trip.id).forEach { day ->
                    val source = routeLibraryRepository.contentUriFor(day) ?: return@forEach
                    val name =
                        tripShareFileName(
                            trip.name,
                            context.getString(R.string.trip_share_day_label, day.dayNumber),
                            day.name ?: routeNames[day.routeId],
                            usedNames,
                        )
                    copyToShare(source, File(shareDirectory, name))?.let(files::add)
                }
                tripText(trip, days, routeNames)
            }
        val footer = if (files.isEmpty()) null else context.getString(R.string.trip_share_files_attached)
        return TripShare((sections + listOfNotNull(footer)).joinToString("\n\n"), files)
    }

    private fun tripText(
        trip: Trip,
        days: List<TripPlanDay>,
        routeNames: Map<String, String>,
    ): String {
        val header =
            listOfNotNull(
                listOfNotNull(trip.startDate?.tripPlanDateLabel(), trip.endDate?.tripPlanDateLabel())
                    .joinToString(" – ")
                    .takeIf(String::isNotEmpty),
                context.getString(R.string.trip_people_count, trip.people),
            ).joinToString(" · ")
        val lines =
            days.map { day ->
                listOfNotNull(
                    context.getString(R.string.trip_share_day_label, day.dayNumber),
                    day.plannedDate?.tripPlanDateLabel(),
                    if (day.isRestDay) {
                        context.getString(R.string.trip_day_off)
                    } else {
                        day.name ?: day.routeId?.let(routeNames::get)
                    },
                    day.overnight?.let { context.getString(R.string.trip_share_night, it) },
                ).joinToString(" · ")
            }
        return (listOf(trip.name, header) + lines + listOfNotNull(trip.notes)).joinToString("\n")
    }

    private fun copyToShare(
        source: Uri,
        target: File,
    ): Uri? =
        runCatching {
            context.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
        }.getOrNull()

    private companion object {
        const val SHARE_DIRECTORY = "trip-share"
    }
}

/** One text-only, single-file or multi-file share intent, wrapped in the system chooser. */
internal fun tripShareIntent(
    context: Context,
    share: TripShare,
): Intent {
    val send =
        when (share.files.size) {
            0 -> Intent(Intent.ACTION_SEND).setType("text/plain")
            1 ->
                Intent(Intent.ACTION_SEND)
                    .setType(GPX_MIME_TYPE)
                    .putExtra(Intent.EXTRA_STREAM, share.files.single())
            else ->
                Intent(Intent.ACTION_SEND_MULTIPLE)
                    .setType(GPX_MIME_TYPE)
                    .putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(share.files))
        }.putExtra(Intent.EXTRA_TEXT, share.text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return Intent.createChooser(send, context.getString(R.string.trip_share))
}

private const val GPX_MIME_TYPE = "application/gpx+xml"
