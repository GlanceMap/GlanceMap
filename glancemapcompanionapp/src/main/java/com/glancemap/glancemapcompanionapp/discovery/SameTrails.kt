package com.glancemap.glancemapcompanionapp.discovery

import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import kotlin.math.ceil

/**
 * The trails of all sources, each walk once. Two entries are the same walk when they have the same number or name and
 * run along each other for nearly their whole way within the searched area. When that is not certain, both are kept.
 */
internal fun trailsShownOnce(
    sources: List<List<FoundTrail>>,
    query: TrailDiscoveryQuery,
): List<FoundTrail> =
    sources.fold(emptyList()) { shown, added ->
        val kept = shown.toMutableList()
        added.forEach { trail ->
            val twin = kept.indexOfFirst { it.isFromElsewhere(trail) && it.isSameWalk(trail, query) }
            when {
                twin < 0 -> kept += trail
                kept[twin].tellsLess(trail) -> kept[twin] = trail
            }
        }
        kept
    }

/** A line in pieces has no known start, length or climb. Else the first source, whose mappers also note difficulty. */
private fun FoundTrail.tellsLess(other: FoundTrail) = lines.size != 1 && other.lines.size == 1

private fun FoundTrail.isFromElsewhere(other: FoundTrail) = trail.source.origin != other.trail.source.origin

private fun FoundTrail.isSameWalk(
    other: FoundTrail,
    query: TrailDiscoveryQuery,
): Boolean {
    val numbers = setOfNotNull(trail.number, other.trail.number)
    val sameNumber = numbers.size == 1 && trail.number == other.trail.number
    val sameName = numbers.size < 2 && trail.nameKey.length >= MIN_NAME && trail.nameKey == other.trail.nameKey
    // A stage is not the long trail it belongs to, though both run along each other.
    val sameKind = trail.longDistance == other.trail.longDistance
    val oneStage = trail.isStage || other.trail.isStage
    return (sameName || sameNumber && sameKind) && (!oneStage || hasSameEndsAs(other)) && runsAlong(other, query)
}

private fun FoundTrail.runsAlong(
    other: FoundTrail,
    query: TrailDiscoveryQuery,
): Boolean {
    val mine = lines.pointsWithin(query)
    val theirs = other.lines.pointsWithin(query)
    if (minOf(mine.size, theirs.size) < MIN_COMPARED_POINTS) return false
    return mine.shareAlong(other.lines) >= SAME_SHARE && theirs.shareAlong(lines) >= SAME_SHARE
}

private val PublishedTrail.number: String?
    get() =
        sign
            ?.label
            ?.filterNot(Char::isWhitespace)
            ?.uppercase()
            ?.takeIf { it.any(Char::isDigit) }

/** The name without what mappers write differently, such as "König-Ludwig-Weg" and "König Ludwig Weg". */
private val PublishedTrail.nameKey: String
    get() = if (named) title.filter(Char::isLetterOrDigit).lowercase() else ""

private fun FoundTrail.hasSameEndsAs(other: FoundTrail): Boolean {
    val along = ends?.start.isNear(other.ends?.start) && ends?.finish.isNear(other.ends?.finish)
    val against = ends?.start.isNear(other.ends?.finish) && ends?.finish.isNear(other.ends?.start)
    return along || against
}

private fun GeoPoint?.isNear(other: GeoPoint?): Boolean {
    if (this == null || other == null) return false
    return haversineDistanceMeters(this, other) <= SAME_END_METERS
}

/** Points about every [COMPARED_STEP_METERS], only inside the area, as some sources cut their lines there. */
private fun TrailLines.pointsWithin(query: TrailDiscoveryQuery): List<GeoPoint> {
    val area = query.bounds()
    return flatMap { line ->
        line.zipWithNext().flatMap { (from, to) ->
            val steps = ceil(haversineDistanceMeters(from, to) / COMPARED_STEP_METERS).toInt().coerceAtLeast(1)
            List(steps) { from.towards(to, it.toDouble() / steps) }
        }
    }.filter(area::contains)
}

private fun List<GeoPoint>.shareAlong(lines: TrailLines): Double {
    val along = count { point -> lines.metersFrom(point).let { it != null && it <= ALONG_METERS } }
    return along.toDouble() / size
}

internal fun GeoPoint.towards(
    other: GeoPoint,
    share: Double,
) = GeoPoint(latitude + (other.latitude - latitude) * share, longitude + (other.longitude - longitude) * share)

private const val COMPARED_STEP_METERS = 100.0
private const val MIN_COMPARED_POINTS = 5
private const val ALONG_METERS = 60.0
private const val SAME_SHARE = 0.9

/** Shorter names, and a number alone, are not told apart by themselves. */
private const val MIN_NAME = 5
private const val SAME_END_METERS = 300.0
