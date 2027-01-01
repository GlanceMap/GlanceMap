package com.glancemap.glancemapwearos.data.repository

/** The data pattern of the search query, then the two of [POI_NAME_MATCH_SQL]. */
internal const val POI_NAME_MATCH_ARGUMENTS = 3

private const val POI_TAG_LINES = "char(13) || replace(pd.data, char(10), char(13))"

/**
 * Matches a place's name tags only, so the row limit of a search counts names. Other tags often hold the same word:
 * every Refuges.info place has "refuges.info" as its source.
 */
internal val POI_NAME_MATCH_SQL = "${poiTagValueSql("name")} LIKE ? OR ${poiTagValueSql("name:en")} LIKE ?"

/**
 * SQLite only ignores the case of plain letters, so any other letter matches every character here: "étang" has to
 * find "Étang". The caller compares the names again.
 */
internal fun poiNameLikePattern(query: String): String {
    val letters = query.map { if (it.code < FIRST_NON_ASCII) it else '_' }
    return letters.joinToString("", prefix = "%", postfix = "%")
}

/** SQL for the value of one `key=value` line of `pd.data`. */
private fun poiTagValueSql(key: String): String {
    val valueStart = key.length + 2
    val tail = "substr($POI_TAG_LINES, instr($POI_TAG_LINES, char(13) || '$key=') + $valueStart)"
    return "substr($tail, 1, instr($tail || char(13), char(13)) - 1)"
}

private const val FIRST_NON_ASCII = 128
