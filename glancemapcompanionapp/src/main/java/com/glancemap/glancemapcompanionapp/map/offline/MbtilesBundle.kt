package com.glancemap.glancemapcompanionapp.map.offline

import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

internal data class MbtilesBundle(
    val map: File,
    val metadata: MbtilesMetadata,
    val styleJson: String,
)

/** Extract a vector bundle into a new private directory. The caller owns a successful directory. */
internal fun extractMbtilesBundle(
    input: InputStream,
    destination: File,
    inspect: (File) -> MbtilesMetadata? = ::readMbtilesMetadata,
): MbtilesBundle? {
    if (!destination.mkdir()) return null
    val result =
        runCatching {
            extractMbtilesEntries(input, destination)
            val maps = destination.listFiles().orEmpty().filter { it.isFile && it.name.endsWith(".mbtiles", true) }
            require(maps.size == 1)
            val map = maps.single()
            val metadata = requireNotNull(inspect(map))
            require(metadata.format == MbtilesFormat.VECTOR)
            val style = File(destination, "style.json")
            require(style.isFile && style.length() in 1..MAX_STYLE_BYTES)
            val styleJson = requireNotNull(mbtilesVectorStyle(map, style.readText(), destination))
            MbtilesBundle(map, metadata, styleJson)
        }.getOrNull()
    if (result == null) destination.deleteRecursively()
    return result
}

private fun extractMbtilesEntries(
    input: InputStream,
    destination: File,
) {
    val root = destination.canonicalFile
    val names = mutableSetOf<String>()
    ZipInputStream(input.buffered()).use { zip ->
        var count = 0
        while (true) {
            val entry = zip.nextEntry ?: break
            require(++count <= MAX_BUNDLE_ENTRIES)
            extractMbtilesEntry(zip, entry, root, names)
            zip.closeEntry()
        }
    }
}

private fun extractMbtilesEntry(
    zip: ZipInputStream,
    entry: ZipEntry,
    root: File,
    names: MutableSet<String>,
) {
    val name = entry.name.removeSuffix("/")
    require(name.isNotEmpty() && !name.startsWith('/') && '\\' !in name && ':' !in name)
    require(name.split('/').none { it.isEmpty() || it == "." || it == ".." })
    require(names.add(name))
    val target = File(root, name).canonicalFile
    require(target.path.startsWith(root.path + File.separator))
    if (entry.isDirectory) {
        require(target.isDirectory || target.mkdirs())
    } else {
        require(target.parentFile?.let { it.isDirectory || it.mkdirs() } == true && !target.exists())
        copyMbtilesEntry(zip, target, root)
    }
}

private fun copyMbtilesEntry(
    zip: ZipInputStream,
    target: File,
    root: File,
) {
    target.outputStream().use { output ->
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        while (true) {
            val read = zip.read(buffer)
            if (read < 0) break
            require(root.usableSpace > MIN_FREE_BYTES + read)
            output.write(buffer, 0, read)
        }
    }
}

private const val MAX_STYLE_BYTES = 1_048_576L
private const val MAX_BUNDLE_ENTRIES = 100_000
private const val MIN_FREE_BYTES = 64L * 1024 * 1024
