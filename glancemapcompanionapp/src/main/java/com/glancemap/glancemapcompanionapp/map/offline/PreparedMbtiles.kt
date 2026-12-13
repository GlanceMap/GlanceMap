package com.glancemap.glancemapcompanionapp.map.offline

import java.io.Closeable
import java.io.File
import java.nio.file.Files

internal class PreparedMbtiles(
    val style: File,
    val attribution: String?,
    private val directory: File,
) : Closeable {
    override fun close() = MbtilesTemporaryDirectories.release(directory)
}

/** Prepare only local files for MapLibre. A successful result owns its temporary directory. */
internal fun prepareMbtiles(
    source: File,
    cache: File,
    inspect: (File) -> MbtilesMetadata? = ::readMbtilesMetadata,
): PreparedMbtiles? {
    val directory =
        if (source.isFile && source.canRead()) {
            runCatching { MbtilesTemporaryDirectories.create(cache) }.getOrNull()
        } else {
            null
        }
    return directory?.let { prepareMbtilesInDirectory(source, it, inspect) }
}

private fun prepareMbtilesInDirectory(
    source: File,
    directory: File,
    inspect: (File) -> MbtilesMetadata?,
): PreparedMbtiles? {
    val prepared =
        runCatching {
            val mapAndStyle =
                when {
                    source.name.endsWith(".mbtiles", true) -> {
                        val metadata = requireNotNull(inspect(source))
                        require(metadata.format == MbtilesFormat.RASTER)
                        metadata to mbtilesRasterStyle(source, metadata.attribution, metadata.tileSize)
                    }
                    source.name.endsWith(".zip", true) -> {
                        val bundle =
                            source.inputStream().use { extractMbtilesBundle(it, File(directory, "bundle"), inspect) }
                        val extracted = requireNotNull(bundle)
                        extracted.metadata to extracted.styleJson
                    }
                    else -> error("Unsupported MBTiles package")
                }
            val style = File(directory, "style.json")
            style.writeText(mapAndStyle.second)
            val attribution =
                listOfNotNull(mapAndStyle.first.attribution, mbtilesStyleAttribution(mapAndStyle.second))
                    .filter(String::isNotBlank)
                    .distinct()
                    .joinToString(" | ")
                    .takeIf(String::isNotBlank)
            PreparedMbtiles(style, attribution, directory)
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
