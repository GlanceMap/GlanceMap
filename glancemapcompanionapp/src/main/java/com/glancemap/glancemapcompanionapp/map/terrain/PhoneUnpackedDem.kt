package com.glancemap.glancemapcompanionapp.map.terrain

import java.io.File

private const val PHONE_DEM_UNPACK_SUFFIX = ".tmp"
private const val PHONE_DEM_STALE_UNPACK_MS = 60L * 60 * 1000

/**
 * About twenty 1-arc-second tiles, or two hundred 3-arc-second tiles. A Bavaria-sized offline map uses about
 * fifteen detailed tiles; at 256 MB a Galaxy S8 capture showed a tile unpacked twice within 45 seconds.
 */
internal const val PHONE_DEM_UNPACKED_BUDGET_BYTES = 512L * 1024 * 1024

/**
 * Unpacks a compressed HGT once into [directory] so later loads can memory-map it. The name carries the
 * source's path, size and modification time, so a replaced source unpacks again. Older copies beyond
 * [PHONE_DEM_UNPACKED_BUDGET_BYTES] are removed, least recently used first.
 */
@Synchronized
internal fun phoneUnpackedDemFile(
    source: File,
    tileId: String,
    directory: File,
    budgetBytes: Long = PHONE_DEM_UNPACKED_BUDGET_BYTES,
): File? {
    val target = phoneUnpackedDemTarget(source, tileId, directory)
    val reusable = target.isFile && phoneDemRowLength(target.length()) != null
    return when {
        reusable -> target.also { it.setLastModified(System.currentTimeMillis()) }
        !directory.isDirectory && !directory.mkdirs() -> null
        else -> {
            val written = writePhoneUnpackedDem(source, tileId, target)
            written?.also { trimPhoneUnpackedDems(directory, budgetBytes, keep = it) }
        }
    }
}

private fun phoneUnpackedDemTarget(
    source: File,
    tileId: String,
    directory: File,
): File {
    val version = "${source.absolutePath}:${source.length()}:${source.lastModified()}".hashCode().toUInt().toString(16)
    return File(directory, "$tileId-$version.hgt")
}

internal fun phoneUnpackedDemExists(
    source: File,
    tileId: String,
    directory: File,
): Boolean {
    val target = phoneUnpackedDemTarget(source, tileId, directory)
    return target.isFile && phoneDemRowLength(target.length()) != null
}

/** Each writer has its own temporary file, and the rename publishes only a complete copy. */
private fun writePhoneUnpackedDem(
    source: File,
    tileId: String,
    target: File,
): File? {
    val directory = requireNotNull(target.parentFile)
    val temporary = File.createTempFile("$tileId-", PHONE_DEM_UNPACK_SUFFIX, directory)
    try {
        val copied =
            openPhoneDemStream(source)?.use { input -> temporary.outputStream().use { output -> input.copyTo(output) } }
        val complete = copied != null && phoneDemRowLength(temporary.length()) != null
        if (complete) {
            directory
                .listFiles { file -> file.name.startsWith("$tileId-") && file.name.endsWith(".hgt") }
                ?.forEach(File::delete)
        }
        return target.takeIf { complete && temporary.renameTo(it) }
    } finally {
        temporary.delete()
    }
}

private fun trimPhoneUnpackedDems(
    directory: File,
    budgetBytes: Long,
    keep: File,
) {
    val staleWrite = System.currentTimeMillis() - PHONE_DEM_STALE_UNPACK_MS
    // A write interrupted by the process being killed leaves its temporary file behind.
    directory
        .listFiles { file -> file.name.endsWith(PHONE_DEM_UNPACK_SUFFIX) && file.lastModified() < staleWrite }
        ?.forEach(File::delete)
    var used = 0L
    directory
        .listFiles { file -> file.name.endsWith(".hgt") }
        .orEmpty()
        .sortedByDescending { if (it == keep) Long.MAX_VALUE else it.lastModified() }
        .forEach { file ->
            used += file.length()
            if (used > budgetBytes && file != keep) file.delete()
        }
}
