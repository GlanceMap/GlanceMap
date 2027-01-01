package com.glancemap.glancemapcompanionapp.discovery

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.google.gson.JsonObject
import kotlin.math.roundToInt

/** How hard a path is, easiest first, from the Swiss hiking scale its mappers use. */
internal enum class TrailDifficulty(
    @param:StringRes val nameResource: Int,
    @param:StringRes val shortResource: Int,
    @param:StringRes val adviceResource: Int,
) {
    HIKING(
        R.string.trails_difficulty_hiking,
        R.string.trails_difficulty_hiking_short,
        R.string.trails_difficulty_hiking_advice,
    ),
    MOUNTAIN(
        R.string.trails_difficulty_mountain,
        R.string.trails_difficulty_mountain_short,
        R.string.trails_difficulty_mountain_advice,
    ),
    DEMANDING(
        R.string.trails_difficulty_demanding,
        R.string.trails_difficulty_demanding_short,
        R.string.trails_difficulty_demanding_advice,
    ),
    ALPINE(
        R.string.trails_difficulty_alpine,
        R.string.trails_difficulty_alpine_short,
        R.string.trails_difficulty_alpine_advice,
    ),
}

internal enum class TrailSurface(
    @param:StringRes val shareResource: Int,
) {
    NATURAL(R.string.trails_surface_natural),
    GRAVEL(R.string.trails_surface_gravel),
    PAVED(R.string.trails_surface_paved),
    UNKNOWN(R.string.trails_surface_unknown),
}

internal data class TrailSurfaceShare(
    val surface: TrailSurface,
    val percent: Int,
)

/** Adds up what the walked ways of a trail are tagged with. */
internal class TrailTerrain {
    private val difficultyMeters = mutableMapOf<TrailDifficulty, Double>()
    private val surfaceMeters = mutableMapOf<TrailSurface, Double>()
    private var totalMeters = 0.0

    fun add(
        tags: JsonObject?,
        meters: Double,
    ) {
        totalMeters += meters
        difficultyOf(tags?.trailText("sac_scale"))?.let { difficultyMeters.merge(it, meters, Double::plus) }
        surfaceMeters.merge(surfaceOf(tags?.trailText("surface")), meters, Double::plus)
    }

    /**
     * The hardest part, however short, as that is what decides who can walk the trail. An easy trail is only called
     * easy when nearly all of it is graded: an ungraded part could be harder.
     */
    fun difficulty(): TrailDifficulty? {
        val hardest = difficultyMeters.keys.maxOrNull()
        val graded = difficultyMeters.values.sum()
        return hardest?.takeIf { it != TrailDifficulty.HIKING || graded >= totalMeters * MOSTLY }
    }

    /** Largest share first, the unrecorded part last; nothing when most of the trail is unrecorded. */
    fun surfaces(): List<TrailSurfaceShare> {
        if (totalMeters <= 0.0 || (surfaceMeters[TrailSurface.UNKNOWN] ?: 0.0) > totalMeters / 2) return emptyList()
        return surfaceMeters
            .map { (surface, meters) -> TrailSurfaceShare(surface, (meters * 100 / totalMeters).roundToInt()) }
            .filter { it.percent > 0 }
            .sortedByDescending { it.percent }
            .sortedBy { it.surface == TrailSurface.UNKNOWN }
    }

    private companion object {
        const val MOSTLY = 0.8
    }
}

private fun difficultyOf(sacScale: String?): TrailDifficulty? =
    when (sacScale) {
        "strolling", "hiking" -> TrailDifficulty.HIKING
        "mountain_hiking" -> TrailDifficulty.MOUNTAIN
        "demanding_mountain_hiking" -> TrailDifficulty.DEMANDING
        "alpine_hiking", "demanding_alpine_hiking", "difficult_alpine_hiking" -> TrailDifficulty.ALPINE
        else -> null
    }

private val naturalSurfaces =
    setOf("ground", "dirt", "earth", "grass", "sand", "mud", "rock", "stone", "unpaved", "woodchips", "snow")
private val gravelSurfaces = setOf("gravel", "fine_gravel", "compacted", "pebblestone")
private val pavedSurfaces =
    setOf("paved", "asphalt", "concrete", "paving_stones", "sett", "cobblestone", "chipseal", "wood", "metal")

private fun surfaceOf(tag: String?): TrailSurface =
    when (tag) {
        in naturalSurfaces -> TrailSurface.NATURAL
        in gravelSurfaces -> TrailSurface.GRAVEL
        in pavedSurfaces -> TrailSurface.PAVED
        else -> TrailSurface.UNKNOWN
    }
