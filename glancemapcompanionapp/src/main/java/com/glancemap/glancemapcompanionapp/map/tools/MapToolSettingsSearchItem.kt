package com.glancemap.glancemapcompanionapp.map.tools

import com.glancemap.glancemapcompanionapp.map.search.normalizePhoneMapSearch
import com.glancemap.glancemapcompanionapp.map.settings.PhoneActivityProfile

/** An entry in the app's language, ready to match and show. */
internal data class MapToolSettingsSearchItem(
    val entry: MapToolSettingsSearchEntry,
    val label: String,
    /** The pages that lead to it, such as "REC settings › Advanced". */
    val path: String,
    val related: String = "",
    /** A page's help text, searched only when no name matches. */
    val help: String = "",
) {
    val labelKey = settingsSearchKey(label)
    val labelWords = labelKey.settingsSearchWords()
    val ownKey = "$labelKey ${settingsSearchKey(related)}"
    val fullKey = "$ownKey ${settingsSearchKey(path)}"
    val helpKey = settingsSearchKey(help)
}

/**
 * Settings whose name has every word of [query], best first: words that start a word of the name, then words
 * inside it, then its options or page. Only when none match, the pages whose help text has the words.
 */
internal fun List<MapToolSettingsSearchItem>.matchingSettings(query: String): List<MapToolSettingsSearchItem> {
    val words = settingsSearchKey(query).settingsSearchWords()
    if (words.isEmpty()) return emptyList()
    return mapNotNull { item -> item.matchRank(words)?.let { rank -> rank to item } }
        .sortedBy { it.first }
        .map { it.second }
        .ifEmpty { filter { item -> words.all(item.helpKey::contains) } }
}

private fun MapToolSettingsSearchItem.matchRank(words: List<String>): Int? =
    when {
        words.all { word -> labelWords.any { it.startsWith(word) } } -> 0
        words.all(labelKey::contains) -> 1
        // A page's name alone does not list everything on that page.
        words.all(fullKey::contains) && words.any(ownKey::contains) -> 2
        else -> null
    }

/**
 * A setting's name without its value: "GPS profile: %1$s" is "GPS profile". Where the first value is the
 * activity ([activity] given), it stays, as in "Track smoothing for hike".
 */
internal fun settingsSearchLabel(
    text: String,
    activity: String? = null,
): String {
    val valueStart = text.indexOf(if (activity == null) "%" else "%2")
    val name = if (valueStart < 0) text else text.take(valueStart).trimEnd { it == ':' || it.isWhitespace() }
    return if (activity == null) name else name.format(activity)
}

/** The entries the pages show for [activity]. */
internal fun settingsSearchEntries(activity: PhoneActivityProfile): List<MapToolSettingsSearchEntry> {
    val shown = setOf(null, activity)
    return settingsSearchIndex.filter { it.activity in shown }
}

private fun settingsSearchKey(text: String): String = normalizePhoneMapSearch(text).replace('ł', 'l')

private fun String.settingsSearchWords(): List<String> = split(settingsWordSeparators).filter(String::isNotEmpty)

private val settingsWordSeparators = Regex("[^\\p{L}\\p{N}]+")
