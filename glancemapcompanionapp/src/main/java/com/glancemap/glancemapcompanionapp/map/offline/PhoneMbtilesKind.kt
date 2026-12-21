package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** What the 3D view needs to know about an MBTiles file: raster images can be draped, vector tiles cannot. */
internal enum class PhoneMbtilesKind { RASTER, VECTOR, INVALID }

internal fun phoneMbtilesKind(values: Map<String, String>): PhoneMbtilesKind =
    when {
        isVectorMbtiles(values) -> PhoneMbtilesKind.VECTOR
        rasterMbtilesMetadata(values) != null -> PhoneMbtilesKind.RASTER
        else -> PhoneMbtilesKind.INVALID
    }

/**
 * Only a file known to hold vector tiles is refused up front. One not read yet opens, and the 3D view
 * shows its own notice if the file then turns out not to be a raster map.
 */
internal fun phoneMbtilesSupports3d(kind: PhoneMbtilesKind?): Boolean = kind != PhoneMbtilesKind.VECTOR

/** Mapsforge maps always open in 3D; MBTiles maps unless they are known to be vector files. */
internal fun PhoneOfflineMap.supportsTerrain3d(): Boolean {
    val kind = if (isMbtiles) PhoneMbtilesKinds.cached(file) else null
    return phoneMbtilesSupports3d(kind)
}

/**
 * The kinds of the MBTiles files read so far, keyed by path, size and change time, so a replaced file is read
 * again. Snapshot state, so a screen that asked before the file was read updates once it is.
 */
internal object PhoneMbtilesKinds {
    private val kinds = mutableStateMapOf<String, PhoneMbtilesKind>()

    fun cached(file: File): PhoneMbtilesKind? = kinds[key(file)]

    /** Reads only the metadata table, once per file version; call it off the main thread. */
    fun read(file: File): PhoneMbtilesKind =
        cached(file) ?: (readPhoneMbtilesMetadata(file)?.let(::phoneMbtilesKind) ?: PhoneMbtilesKind.INVALID)
            .also { kinds[key(file)] = it }

    internal fun record(
        file: File,
        kind: PhoneMbtilesKind,
    ) {
        kinds[key(file)] = kind
    }

    private fun key(file: File): String = "${file.absolutePath}|${file.length()}|${file.lastModified()}"
}

/** The kind of [map] when it is an MBTiles file, read in the background; null while unread or for other maps. */
@Composable
internal fun rememberPhoneMbtilesKind(map: PhoneOfflineMap?): PhoneMbtilesKind? {
    val mbtiles = map?.takeIf { it.isMbtiles }
    LaunchedEffect(mbtiles?.file) {
        mbtiles?.let { withContext(Dispatchers.IO) { PhoneMbtilesKinds.read(it.file) } }
    }
    return mbtiles?.let { PhoneMbtilesKinds.cached(it.file) }
}
