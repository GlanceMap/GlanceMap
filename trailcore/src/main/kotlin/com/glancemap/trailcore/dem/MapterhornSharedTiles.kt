package com.glancemap.trailcore.dem

import java.io.File

/**
 * The Mapterhorn tiles that a finished 1° area leaves for the areas still to come, so that a tile on their common edge
 * is downloaded once.
 *
 * They wait in one hidden folder, `.<user>.tiles` in [demRoot], named like a staging folder so that the clean-up of
 * unfinished downloads finds them. A tile is only ever in one place: an area moves the tiles it needs into its own
 * staging folder ([giveTo]), and once its elevation file is converted, so with every tile decoded, it hands on those
 * that [nextAreas] need ([keepFrom]). All others are deleted then. The last area of a run therefore leaves nothing;
 * an interrupted run leaves its tiles for the next attempt.
 *
 * Each [user] is a job that builds one area at a time. Jobs that can run together have a folder each, so that they do
 * not delete each other's tiles. Tiles move by renaming, so a job that finds one gone only downloads it again.
 */
class MapterhornSharedTiles(
    demRoot: File,
    user: String,
    /** The 1° areas that may be built after this one, such as `N45E006`; the area being built may be among them. */
    private val nextAreas: Collection<String> = emptyList(),
) {
    val directory: File = File(demRoot, ".$user.tiles")

    /** Moves the tiles, and the notes of missing ones, that [staging] still lacks into its folder. */
    internal fun giveTo(staging: MapterhornHgtStaging) {
        if (!directory.isDirectory) return
        staging.pending().forEach { id ->
            // The tile first: it is worth more than an older note that there was none.
            val kept = staging.filesOf(id).firstOrNull { File(directory, it.name).isFile }
            kept?.let { File(directory, it.name).renameTo(it) }
        }
    }

    /** Takes from the converted [staging] what the next areas need, and deletes what they do not. */
    internal fun keepFrom(staging: MapterhornHgtStaging) {
        val plan = staging.plan
        val wanted =
            nextAreas
                .mapNotNull { MapterhornHgtPlan.of(it, plan.resolution, plan.zoom) }
                .filter { it.tile != plan.tile }
                .flatMapTo(HashSet()) { it.tiles }
                .flatMapTo(HashSet()) { id -> staging.filesOf(id).map(File::getName) }
        val waiting = directory.listFiles().orEmpty()
        waiting.filterNot { it.name in wanted }.forEach(File::delete)
        val staged = staging.directory.listFiles().orEmpty()
        val handedOn = staged.filter { it.name in wanted }
        if (handedOn.isNotEmpty()) directory.mkdirs()
        handedOn.forEach { it.renameTo(File(directory, it.name)) }
        if (directory.list()?.isEmpty() == true) directory.delete()
    }

    fun clear() {
        directory.deleteRecursively()
    }
}

/** The two files a finished request for [id] can leave: the tile, or the note that the server has none. */
private fun MapterhornHgtStaging.filesOf(id: MapterhornTileId): List<File> = listOf(tileFile(id), notFoundFile(id))
