package com.glancemap.glancemapcompanionapp.map.poi

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R
import com.glancemap.glancemapcompanionapp.refuges.isOsmClimbingSite
import java.util.Locale

/** A piece of a POI card's text, with grades and numbers as OpenStreetMap has them. */
internal data class PhoneMapPoiText(
    @param:StringRes val text: Int,
    val arguments: List<String> = emptyList(),
) {
    /** Texts use up to three arguments and ignore those they do not name. */
    fun argument(index: Int): String = arguments.getOrElse(index) { "" }
}

/** What OpenStreetMap records about a climbing or free flying site, and what it cannot tell. */
internal data class PhoneMapPoiNotes(
    val facts: List<PhoneMapPoiText>,
    @param:StringRes val reminder: Int,
)

/** Notes for the POI card; null for places that need none. */
internal fun phoneMapPoiNotes(tags: Map<String, String>): PhoneMapPoiNotes? =
    when {
        tags["source"] != "openstreetmap" -> null
        tags["free_flying:site"] != null ->
            PhoneMapPoiNotes(freeFlyingFacts(tags) + accessFacts(tags), R.string.map_poi_flying_reminder)
        isOsmClimbingSite(tags) ->
            PhoneMapPoiNotes(climbingFacts(tags) + accessFacts(tags), R.string.map_poi_climbing_reminder)
        else -> null
    }

private val CLIMBING_STYLES =
    listOf(
        "climbing:boulder" to R.string.map_poi_climbing_boulder,
        "climbing:sport" to R.string.map_poi_climbing_sport,
        "climbing:trad" to R.string.map_poi_climbing_trad,
        "climbing:multipitch" to R.string.map_poi_climbing_multipitch,
    )

/** Grading systems by their OpenStreetMap key, with the name climbers know them by. */
private val CLIMBING_GRADE_SYSTEMS =
    listOf("french" to "French", "uiaa" to "UIAA", "yds_class" to "YDS", "saxon" to "Saxon", "font" to "Font")

private fun climbingFacts(tags: Map<String, String>): List<PhoneMapPoiText> {
    val styles =
        CLIMBING_STYLES
            .filter { (key, _) -> tags.recorded(key).let { it != null && it != "no" && it != "0" } }
            .map { (_, text) -> PhoneMapPoiText(text) }
    val grades = CLIMBING_GRADE_SYSTEMS.mapNotNull { (key, name) -> climbingGrades(tags, key, name) }
    val routes =
        tags.recorded("climbing:routes")?.toIntOrNull()?.takeIf { it > 0 }?.let {
            PhoneMapPoiText(R.string.map_poi_climbing_routes, listOf(it.toString()))
        }
    return styles + grades + listOfNotNull(routes)
}

private fun climbingGrades(
    tags: Map<String, String>,
    key: String,
    system: String,
): PhoneMapPoiText? {
    fun grade(suffix: String) = tags["climbing:grade:$key$suffix"]?.trim()?.takeIf(String::isNotEmpty)
    val lowest = grade(":min")
    val highest = grade(":max")
    val single = grade("") ?: lowest ?: highest
    return when {
        single == null -> null
        lowest != null && highest != null && lowest != highest ->
            PhoneMapPoiText(R.string.map_poi_climbing_grade_range, listOf(lowest, highest, system))
        else -> PhoneMapPoiText(R.string.map_poi_climbing_grade, listOf(single, system))
    }
}

private fun freeFlyingFacts(tags: Map<String, String>): List<PhoneMapPoiText> {
    val paragliding =
        when (tags.recorded("free_flying:paragliding")) {
            null -> null
            "no" -> R.string.map_poi_flying_paragliding_no
            else -> R.string.map_poi_flying_paragliding_yes
        }
    val official =
        when (tags.recorded("free_flying:official")) {
            "yes" -> R.string.map_poi_flying_official_yes
            "no" -> R.string.map_poi_flying_official_no
            else -> null
        }
    return listOfNotNull(paragliding, official).map { PhoneMapPoiText(it) }
}

private fun accessFacts(tags: Map<String, String>): List<PhoneMapPoiText> {
    val text =
        when (tags.recorded("access")) {
            null, "unknown" -> null
            "yes", "public" -> R.string.map_poi_access_public
            "no" -> R.string.map_poi_access_closed
            "private" -> R.string.map_poi_access_private
            "permissive" -> R.string.map_poi_access_permissive
            "permit" -> R.string.map_poi_access_permit
            "customers" -> R.string.map_poi_access_customers
            else -> R.string.map_poi_access_restricted
        }
    return listOfNotNull(text).map { PhoneMapPoiText(it) }
}

private fun Map<String, String>.recorded(key: String): String? {
    val value = get(key)?.trim()?.lowercase(Locale.ROOT)
    return value?.takeIf(String::isNotEmpty)
}

@Composable
internal fun PhoneMapPoiNotesContent(notes: PhoneMapPoiNotes) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val facts = notes.facts.map { stringResource(it.text, it.argument(0), it.argument(1), it.argument(2)) }
        if (facts.isNotEmpty()) {
            Text(facts.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
        }
        Text(
            stringResource(notes.reminder),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
