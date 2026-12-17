package com.glancemap.glancemapcompanionapp.map.offline

import java.io.Closeable
import java.io.File
import java.nio.file.Files

internal class PreparedMbtiles(
    val style: File,
    /** The file's own credit, safe to show as HTML. */
    val attribution: String?,
    val minCameraZoom: Double,
    private val directory: File,
) : Closeable {
    override fun close() = MbtilesTemporaryDirectories.release(directory)
}

/** Writes the style MapLibre needs to show [source]; the map itself is read in place, never copied. */
internal fun prepareMbtiles(
    source: File,
    cache: File,
    read: (File) -> MbtilesContent = ::readMbtiles,
): PreparedMbtiles? {
    val metadata = (read(source) as? MbtilesContent.Raster)?.metadata
    val directory = metadata?.let { runCatching { MbtilesTemporaryDirectories.create(cache) }.getOrNull() }
    if (metadata == null || directory == null) return null
    val prepared =
        runCatching {
            val style = File(directory, "style.json")
            style.writeText(mbtilesRasterStyle(source, metadata.tileSize))
            PreparedMbtiles(style, mbtilesCredit(metadata.attribution), metadata.minCameraZoom, directory)
        }.getOrNull()
    if (prepared == null) MbtilesTemporaryDirectories.release(directory)
    return prepared
}

private object MbtilesTemporaryDirectories {
    private val active = mutableSetOf<File>()

    @Synchronized
    fun create(cache: File): File {
        require(cache.isDirectory || cache.mkdirs())
        val now = System.currentTimeMillis()
        cache
            .listFiles()
            .orEmpty()
            .filter { candidate ->
                candidate.name.startsWith(PREFIX) &&
                    candidate !in active &&
                    now - candidate.lastModified() > MAX_AGE_MILLIS &&
                    !Files.isSymbolicLink(candidate.toPath())
            }.forEach(File::deleteRecursively)
        return Files.createTempDirectory(cache.toPath(), PREFIX).toFile().also(active::add)
    }

    @Synchronized
    fun release(directory: File) {
        if (active.remove(directory)) directory.deleteRecursively()
    }
}

private const val PREFIX = "mbtiles-runtime-"
private const val MAX_AGE_MILLIS = 24 * 60 * 60 * 1000L
