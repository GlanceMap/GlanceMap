package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.glancemap.glancemapcompanionapp.R
import java.io.File

/** Plan text plus one GPX per hiking day, ready for the Android share sheet. */
data class MissionAdventureShare(
    val text: String,
    val files: List<Uri>,
)

/**
 * Builds what Share sends for one or more adventures: a readable day-by-day plan and each hiking day's GPX
 * (a day section is exported on its own), copied under names a recipient can recognise.
 */
internal class MissionAdventureShareExporter(
    private val context: Context,
    private val missionPlanRepository: MissionPlanRepository = MissionPlanRepository(context),
    private val routeLibraryRepository: RouteLibraryRepository = RouteLibraryRepository(context),
) {
    suspend fun export(adventureIds: Collection<String>): MissionAdventureShare {
        val index = missionPlanRepository.load()
        val routeNames = routeLibraryRepository.load().routes.associate { it.id to it.displayName }
        val shareDirectory = File(context.cacheDir, SHARE_DIRECTORY).apply { deleteRecursively() }
        shareDirectory.mkdirs()
        val usedNames = mutableSetOf<String>()
        val files = mutableListOf<Uri>()
        val sections =
            index.adventures.filter { it.id in adventureIds }.map { adventure ->
                val days = index.days.filter { it.adventureId == adventure.id }.sortedBy(MissionPlanDay::dayNumber)
                days.missionShareableDays(adventure.id).forEach { day ->
                    val source = routeLibraryRepository.contentUriFor(day) ?: return@forEach
                    val name =
                        missionShareFileName(
                            adventure.name,
                            context.getString(R.string.adventure_share_day_label, day.dayNumber),
                            day.name ?: routeNames[day.routeId],
                            usedNames,
                        )
                    copyToShare(source, File(shareDirectory, name))?.let(files::add)
                }
                adventureText(adventure, days, routeNames)
            }
        val footer = if (files.isEmpty()) null else context.getString(R.string.adventure_share_files_attached)
        return MissionAdventureShare((sections + listOfNotNull(footer)).joinToString("\n\n"), files)
    }

    private fun adventureText(
        adventure: MissionAdventure,
        days: List<MissionPlanDay>,
        routeNames: Map<String, String>,
    ): String {
        val header =
            listOfNotNull(
                listOfNotNull(adventure.startDate?.missionPlanDateLabel(), adventure.endDate?.missionPlanDateLabel())
                    .joinToString(" – ")
                    .takeIf(String::isNotEmpty),
                context.getString(R.string.adventure_people_count, adventure.people),
            ).joinToString(" · ")
        val lines =
            days.map { day ->
                listOfNotNull(
                    context.getString(R.string.adventure_share_day_label, day.dayNumber),
                    day.plannedDate?.missionPlanDateLabel(),
                    if (day.isRestDay) {
                        context.getString(R.string.adventure_day_off)
                    } else {
                        day.name ?: day.routeId?.let(routeNames::get)
                    },
                    day.overnight?.let { context.getString(R.string.adventure_share_night, it) },
                ).joinToString(" · ")
            }
        return (listOf(adventure.name, header) + lines + listOfNotNull(adventure.notes)).joinToString("\n")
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
        const val SHARE_DIRECTORY = "mission-adventure-share"
    }
}

/** One text-only, single-file or multi-file share intent, wrapped in the system chooser. */
internal fun missionAdventureShareIntent(
    context: Context,
    share: MissionAdventureShare,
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
    return Intent.createChooser(send, context.getString(R.string.adventure_share))
}

private const val GPX_MIME_TYPE = "application/gpx+xml"
