package com.glancemap.glancemapcompanionapp.map.offline

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * What an MBTiles file holds, from its metadata alone. The 3D view can drape raster images but not vector tiles, and
 * only [VECTOR] gets contours and hill shading from the phone's elevation data (`PreparedMbtiles.drawsRelief`).
 */
internal enum class PhoneMbtilesKind {
    RASTER,

    /** OpenMapTiles layers, drawn with the bundled style. */
    VECTOR,

    /** Vector tiles with other layers, drawn plainly. */
    PLAIN_VECTOR,
    INVALID,
}

internal fun phoneMbtilesKind(values: Map<String, String>): PhoneMbtilesKind =
    when {
        isVectorMbtiles(values) ->
            when (mbtilesVectorScheme(mbtilesVectorLayers(values["json"]).orEmpty())) {
                MbtilesVectorScheme.OPEN_MAP_TILES -> PhoneMbtilesKind.VECTOR
                MbtilesVectorScheme.OTHER -> PhoneMbtilesKind.PLAIN_VECTOR
            }
        rasterMbtilesMetadata(values) != null -> PhoneMbtilesKind.RASTER
        else -> PhoneMbtilesKind.INVALID
    }

/**
 * Only a file known to hold vector tiles is refused up front. One not read yet opens, and the 3D view
 * shows its own notice if the file then turns out not to be a raster map.
 */
internal fun phoneMbtilesSupports3d(kind: PhoneMbtilesKind?): Boolean =
    when (kind) {
        PhoneMbtilesKind.VECTOR, PhoneMbtilesKind.PLAIN_VECTOR -> false
        PhoneMbtilesKind.RASTER, PhoneMbtilesKind.INVALID, null -> true
    }

/** Contours stay available until the file is read, like 3D, and then only where they are drawn. */
internal fun phoneMbtilesDrawsContours(kind: PhoneMbtilesKind?): Boolean =
    when (kind) {
        PhoneMbtilesKind.VECTOR, null -> true
        PhoneMbtilesKind.RASTER, PhoneMbtilesKind.PLAIN_VECTOR, PhoneMbtilesKind.INVALID -> false
    }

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
