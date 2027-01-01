package com.glancemap.trailcore.dem

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * The Mapterhorn tiles of one elevation file, downloaded into a hidden folder beside it before conversion.
 *
 * A 1° tile needs about 12 (Standard) to 60 (Detailed) Mapterhorn requests. Each finished request is kept, so an
 * interrupted download resumes with the tiles still missing; a tile the server does not have is remembered with an
 * empty `.404` file. The folder is removed once the elevation file is installed or given up; tiles that a neighbouring
 * area needs too are first handed to [shared].
 */
class MapterhornHgtStaging(
    val target: File,
    val plan: MapterhornHgtPlan,
    private val shared: MapterhornSharedTiles? = null,
) {
    val directory: File = stagingDirectoryFor(target)

    fun tileFile(id: MapterhornTileId): File = tileFileFor(target, id)

    fun notFoundFile(id: MapterhornTileId): File = File(directory, "${id.zoom}-${id.x}-${id.y}.404")

    /** A partial download of [id], to be renamed to [tileFile] when complete. */
    fun partFile(id: MapterhornTileId): File = File(directory, "${id.zoom}-${id.x}-${id.y}.part")

    /** Tiles still to download (neither stored nor known missing), in plan order. */
    fun pending(): List<MapterhornTileId> = plan.tiles.filterNot { tileFile(it).isFile || notFoundFile(it).isFile }

    /** Creates the folder and moves in the tiles that areas finished before this one left for it. */
    fun prepare() {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create ${directory.name}")
        shared?.giveTo(this)
    }

    fun markNotFound(id: MapterhornTileId) {
        partFile(id).delete()
        if (!notFoundFile(id).createNewFile() && !notFoundFile(id).isFile) {
            throw IOException("Cannot record missing ${id.zoom}/${id.x}/${id.y}")
        }
    }

    /** Moves a finished [partFile] into place. */
    fun complete(id: MapterhornTileId) {
        val part = partFile(id)
        val done = tileFile(id)
        if (!part.renameTo(done)) throw IOException("Cannot store ${done.name}")
    }

    /** True when every tile of the plan answered 404: the area has no Mapterhorn data at all. */
    fun allNotFound(): Boolean = plan.tiles.all { notFoundFile(it).isFile }

    /**
     * Converts the downloaded tiles into [output], a temporary file named after nothing in particular: the archive
     * entry and container follow [archiveName], [target]'s name unless the tiles were downloaded for another file.
     * [decode] turns a WebP file into 512 × 512 heights; a tile it cannot decode is deleted so the next attempt
     * downloads it again.
     */
    fun convert(
        output: File,
        archiveName: String = target.name,
        decode: (File) -> FloatArray?,
    ): HgtConversionStats {
        val converter =
            MapterhornHgtConverter(plan) { id ->
                when {
                    notFoundFile(id).isFile -> null
                    tileFile(id).isFile ->
                        decode(tileFile(id)) ?: run {
                            tileFile(id).delete()
                            throw IOException("Unreadable Mapterhorn tile ${id.zoom}/${id.x}/${id.y}")
                        }
                    else -> throw IOException("Mapterhorn tile ${id.zoom}/${id.x}/${id.y} was not downloaded")
                }
            }
        return openHgtArchive(FileOutputStream(output).buffered(), archiveName, mapterhornHgtMarker(plan.zoom))
            .use(converter::write)
    }

    /** Removes the folder once its tiles are converted, after handing on those that the areas still to come need. */
    fun clear() {
        shared?.keepFrom(this)
        directory.deleteRecursively()
    }

    companion object {
        fun stagingDirectoryFor(target: File): File = File(target.parentFile, ".${target.name}.tiles")

        /** Where the downloaded tile [id] waits while [target] is being built. */
        fun tileFileFor(
            target: File,
            id: MapterhornTileId,
        ): File = File(stagingDirectoryFor(target), "${id.zoom}-${id.x}-${id.y}.webp")
    }
}

/** True for a file in a [MapterhornHgtStaging] or [MapterhornSharedTiles] folder: part of an unfinished build. */
fun isStagedMapterhornFile(file: File): Boolean {
    val folder = file.parentFile?.name.orEmpty()
    return folder.startsWith(".") && folder.endsWith(".tiles")
}
