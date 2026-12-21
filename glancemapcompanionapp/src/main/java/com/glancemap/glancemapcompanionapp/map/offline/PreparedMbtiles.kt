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
    /** The bundled style's credit, as HTML, when one draws the map. */
    val styleCredit: String? = null,
    /** Contours and hill shading from the phone's elevation data: only the bundled OpenMapTiles style has room. */
    val drawsRelief: Boolean = false,
) : Closeable {
    /** The file's and the style's credits for the credit line. */
    val credit: String
        get() = listOfNotNull(attribution, styleCredit).joinToString(" | ")

    override fun close() = MbtilesTemporaryDirectories.release(directory)
}

/**
 * Writes the style MapLibre needs to show [source]; the map itself is read in place, never copied.
 * [openMapTilesStyle] reads the bundled OpenMapTiles style, only for files that use that scheme.
 */
internal fun prepareMbtiles(
    source: File,
    cache: File,
    openMapTilesStyle: () -> String,
    read: (File) -> MbtilesContent = ::readMbtiles,
): PreparedMbtiles? {
    val content = read(source)
    val metadata =
        when (content) {
            is MbtilesContent.Raster -> content.metadata
            is MbtilesContent.Vector -> content.metadata
            MbtilesContent.Invalid -> null
        }
    val directory = metadata?.let { runCatching { MbtilesTemporaryDirectories.create(cache) }.getOrNull() }
    if (metadata == null || directory == null) return null
    val prepared =
        runCatching {
            val style = File(directory, "style.json")
            val openMapTiles = (content as? MbtilesContent.Vector)?.scheme == MbtilesVectorScheme.OPEN_MAP_TILES
            style.writeText(
                when {
                    content !is MbtilesContent.Vector -> mbtilesRasterStyle(source, metadata.tileSize)
                    openMapTiles -> mbtilesOpenMapTilesStyle(source, openMapTilesStyle())
                    else -> mbtilesPlainVectorStyle(source, content.layers)
                },
            )
            val credit = mbtilesCredit(metadata.attribution)
            val styleCredit = OPEN_MAP_TILES_STYLE_CREDIT.takeIf { openMapTiles }
            PreparedMbtiles(style, credit, metadata.minCameraZoom, directory, styleCredit, drawsRelief = openMapTiles)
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

/** OSM Bright's design is CC BY 4.0; the app's outdoor style is adapted from it. */
private const val OPEN_MAP_TILES_STYLE_CREDIT =
    "Style adapted from <a href=\"https://github.com/openmaptiles/osm-bright-gl-style\">OSM Bright</a> " +
        "© <a href=\"https://openmaptiles.org/\">OpenMapTiles</a>, " +
        "<a href=\"https://creativecommons.org/licenses/by/4.0/\">CC BY 4.0</a>"

private const val PREFIX = "mbtiles-runtime-"
private const val MAX_AGE_MILLIS = 24 * 60 * 60 * 1000L
