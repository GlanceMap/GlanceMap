package com.glancemap.trailcore.recording

/** Android stores up to 255 bytes, and a letter can take four. The rest is for the ending and what an edit adds. */
private const val GPX_FILE_STEM_MAX_BYTES = 200

/** This name, without its ending, cut to what a file name can hold in any language. */
fun String.limitedToGpxFileStem(): String {
    var end = 0
    var bytes = 0
    while (end < length) {
        val next = offsetByCodePoints(end, 1)
        bytes += substring(end, next).encodeToByteArray().size
        if (bytes > GPX_FILE_STEM_MAX_BYTES) break
        end = next
    }
    return substring(0, end)
}
