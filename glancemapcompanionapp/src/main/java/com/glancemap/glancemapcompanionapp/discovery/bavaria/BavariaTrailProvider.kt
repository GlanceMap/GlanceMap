package com.glancemap.glancemapcompanionapp.discovery.bavaria

import com.glancemap.glancemapcompanionapp.discovery.FoundTrail
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrail
import com.glancemap.glancemapcompanionapp.discovery.PublishedTrailProvider
import com.glancemap.glancemapcompanionapp.discovery.TrailBounds
import com.glancemap.glancemapcompanionapp.discovery.TrailDiscoveryQuery
import com.glancemap.glancemapcompanionapp.discovery.TrailEnds
import com.glancemap.glancemapcompanionapp.discovery.TrailOrigin
import com.glancemap.glancemapcompanionapp.discovery.TrailSearchResult
import com.glancemap.glancemapcompanionapp.discovery.TrailSource
import com.glancemap.glancemapcompanionapp.discovery.bounds
import com.glancemap.glancemapcompanionapp.discovery.hasTrailGaps
import com.glancemap.glancemapcompanionapp.discovery.isTrailLoop
import com.glancemap.glancemapcompanionapp.discovery.passedBy
import com.glancemap.glancemapcompanionapp.discovery.towards
import com.glancemap.glancemapcompanionapp.discovery.withoutElevationNoise
import com.glancemap.trailcore.geo.GeoPoint
import com.glancemap.trailcore.geo.haversineDistanceMeters
import com.glancemap.trailcore.profile.TrailPoint
import java.io.IOException
import kotlin.math.ceil

/** Bavaria's official trails from the file on the phone. A search and a trail's details need no network. */
internal class BavariaTrailProvider(
    private val file: () -> BavariaTrailFile?,
    /** The height at a point, from the elevation data on the phone; null where it has none. */
    private val heightAt: (GeoPoint) -> Double?,
) : PublishedTrailProvider {
    /** The trails of the last search, as opening one or filling its row follows soon. */
    @Volatile private var latest = emptyMap<Int, BavariaTrail>()

    override suspend fun discover(query: TrailDiscoveryQuery): TrailSearchResult {
        val area = query.bounds()
        val near = trails().trailsNear(area.onGrid())
        val drawn = near.map { it to it.geoLines(DRAWN_ERROR_METERS) }
        val inside = drawn.filter { (_, lines) -> lines.any(area::passedBy) }
        latest = inside.associate { (trail, _) -> trail.id to trail }
        return TrailSearchResult(inside.map { (trail, lines) -> FoundTrail(trail.published(), lines, trail.ends()) })
    }

    override suspend fun detail(
        trail: PublishedTrail,
        heights: Boolean,
    ): PublishedTrail {
        val id = trail.source.trailId.toInt()
        val stored = latest[id] ?: trails().trail(id) ?: throw IOException("Trail is gone")
        val lines = stored.geoLines()
        val points = (if (heights) lines.withHeights() else null) ?: lines.asPoints()
        return trail.copy(
            geometry = points,
            geometryComplete = true,
            hasGaps = points.hasTrailGaps(),
            measuredMeters = stored.lengthMeters.toDouble(),
        )
    }

    private fun trails() = file() ?: throw IOException("No trails on the phone")

    /** Null unless the whole trail has heights, as for every other source. */
    private fun List<List<GeoPoint>>.withHeights(): List<TrailPoint>? {
        val points = map { it.closer() }.asPoints().map { it.copy(elevationMeters = heightAt(it.location)) }
        return if (points.any { it.elevationMeters == null }) null else withoutElevationNoise(points)
    }

    private companion object {
        const val DRAWN_ERROR_METERS = 10.0
    }
}

/** The kept points can be far apart on a straight way, which may still go up and down. */
private fun List<GeoPoint>.closer(): List<GeoPoint> =
    zipWithNext().flatMap { (from, to) ->
        val steps = ceil(haversineDistanceMeters(from, to) / HEIGHT_STEP_METERS).toInt().coerceAtLeast(1)
        List(steps) { from.towards(to, it.toDouble() / steps) }
    } + last()

private fun List<List<GeoPoint>>.asPoints(): List<TrailPoint> =
    flatMapIndexed { line, points ->
        points.mapIndexed { index, point -> TrailPoint(point, null, startsNewSegment = line > 0 && index == 0) }
    }

private fun BavariaTrail.geoLines(errorMeters: Double = 0.0): List<List<GeoPoint>> =
    lines.map { whole ->
        val line = if (errorMeters > 0) whole.simplified(errorMeters) else whole
        List(line.size) { BavariaGrid.toGeoPoint(line.easts[it], line.norths[it]) }
    }

/** Known for a trail that is one walk. */
private fun BavariaTrail.ends(): TrailEnds? {
    val line = lines.singleOrNull() ?: return null
    val start = BavariaGrid.toGeoPoint(line.easts[0], line.norths[0])
    val finish = BavariaGrid.toGeoPoint(line.easts[line.lastIndex], line.norths[line.lastIndex])
    return TrailEnds(start, finish, isTrailLoop(start, finish, lengthMeters.toDouble()))
}

private fun BavariaTrail.published(): PublishedTrail {
    val spelled = bavariaName(name)
    return PublishedTrail(
        id = "by:$id",
        title = spelled.title.ifBlank { region },
        named = name.isNotBlank(),
        sign = spelled.sign,
        // Who looks after the trail, such as a town or a section of the alpine club.
        description = region.replace("/", " / "),
        source =
            TrailSource(
                name = "Freizeitwege Bayern",
                trailId = id.toString(),
                url = "https://geodaten.bayern.de/opengeodata/OpenDataDetail.html?pn=bvv_wanderwege",
                attribution = "Bayerische Vermessungsverwaltung – www.geodaten.bayern.de",
                license = "CC BY 4.0 — https://creativecommons.org/licenses/by/4.0/",
                origin = TrailOrigin.BAVARIA,
            ),
    )
}

/** The grid is turned a little against north, so all four corners count. */
private fun TrailBounds.onGrid(): GridBox {
    val corners =
        listOf(GeoPoint(south, west), GeoPoint(south, east), GeoPoint(north, west), GeoPoint(north, east))
            .map(BavariaGrid::fromGeoPoint)
    return GridBox(
        corners.minOf { it.first }.toInt() - GRID_MARGIN_METERS,
        corners.minOf { it.second }.toInt() - GRID_MARGIN_METERS,
        corners.maxOf { it.first }.toInt() + GRID_MARGIN_METERS,
        corners.maxOf { it.second }.toInt() + GRID_MARGIN_METERS,
    )
}

private const val GRID_MARGIN_METERS = 100
private const val HEIGHT_STEP_METERS = 40.0
