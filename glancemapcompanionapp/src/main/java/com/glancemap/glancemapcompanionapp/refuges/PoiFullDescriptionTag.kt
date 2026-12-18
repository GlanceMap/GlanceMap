package com.glancemap.glancemapcompanionapp.refuges

/**
 * The whole imported description with its line breaks, for the phone's expanded POI card.
 *
 * POI tag data separates tags with line breaks, so a line break inside this value is stored as
 * U+2028 (line separator). The older `description` and `refuges_info:description` tags keep their
 * single-line text capped at 420 characters, so the watch and files imported before this tag
 * existed read exactly as before.
 */
internal const val POI_FULL_DESCRIPTION_TAG = "glancemap:description"

/** The stored value for [POI_FULL_DESCRIPTION_TAG], or null when there is no text. */
internal fun encodePoiFullDescription(raw: String?): String? {
    if (raw.isNullOrBlank()) return null
    val lines =
        raw
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .replace(POI_DESCRIPTION_LINE_SEPARATOR, '\n')
            .replace('\u0000', ' ')
            .split('\n')
            .map { line -> line.replace(HORIZONTAL_SPACE_RUN, " ").trim() }
    return lines
        .joinToString("\n")
        .replace(BLANK_LINE_RUN, "\n\n")
        .trim()
        .take(MAX_FULL_DESCRIPTION_CHARS)
        .trimEnd()
        .ifBlank { null }
        ?.replace('\n', POI_DESCRIPTION_LINE_SEPARATOR)
}

/** The text of a stored [POI_FULL_DESCRIPTION_TAG] value with its line breaks back. */
internal fun decodePoiFullDescription(stored: String?): String? =
    stored
        ?.replace(POI_DESCRIPTION_LINE_SEPARATOR, '\n')
        ?.trim()
        ?.ifBlank { null }

private const val POI_DESCRIPTION_LINE_SEPARATOR = '\u2028'

/** Long enough for a whole Refuges.info hut description, small enough for thousands of POIs. */
private const val MAX_FULL_DESCRIPTION_CHARS = 4000
private val HORIZONTAL_SPACE_RUN = Regex("[ \\t\\u000B\\f]+")
private val BLANK_LINE_RUN = Regex("\n{3,}")
