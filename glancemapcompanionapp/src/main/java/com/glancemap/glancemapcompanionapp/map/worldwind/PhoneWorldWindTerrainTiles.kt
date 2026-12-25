package com.glancemap.glancemapcompanionapp.map.worldwind

import earth.worldwind.geom.Sector
import earth.worldwind.geom.TileMatrix
import earth.worldwind.geom.TileMatrixSet
import earth.worldwind.globe.Globe
import earth.worldwind.globe.elevation.ElevationSourceFactory
import earth.worldwind.globe.elevation.coverage.ElevationImage
import earth.worldwind.globe.elevation.coverage.TiledElevationCoverage
import earth.worldwind.globe.terrain.BasicTessellator
import earth.worldwind.globe.terrain.TerrainTile
import earth.worldwind.render.RenderContext
import earth.worldwind.util.Level

/** Counts the reads that found no loaded elevation grid, which tells a terrain tile whether its heights are final. */
internal class PhoneWorldWindElevationCoverage(
    matrices: TileMatrixSet,
    factory: ElevationSourceFactory,
) : TiledElevationCoverage(matrices, factory) {
    /** Read and written on the main thread, where WorldWind prepares its frames. */
    var missedReads = 0L
        private set

    override fun fetchTileImage(
        tileMatrix: TileMatrix,
        row: Int,
        column: Int,
    ): ElevationImage? = super.fetchTileImage(tileMatrix, row, column).also { if (it == null) missedReads++ }
}

private const val PHONE_WORLDWIND_TERRAIN_DETAIL = 12.0

/** Without elevation the terrain never changes, so WorldWind's own tiles serve. */
internal fun phoneWorldWindTessellator(coverage: PhoneWorldWindElevationCoverage?): BasicTessellator =
    (coverage?.let(::PhoneWorldWindTessellator) ?: BasicTessellator())
        .apply { detailControl = PHONE_WORLDWIND_TERRAIN_DETAIL }

/**
 * WorldWind rebuilds the mesh of every visible terrain tile, on the main thread, whenever any elevation grid
 * loads anywhere. Loading a view or panning brings dozens of grids, each one costing a rebuild of the whole view.
 * These tiles rebuild only when elevation changed under them.
 */
internal class PhoneWorldWindTessellator(
    private val coverage: PhoneWorldWindElevationCoverage,
) : BasicTessellator() {
    override fun createTile(
        sector: Sector,
        level: Level,
        row: Int,
        column: Int,
    ): TerrainTile = PhoneWorldWindTerrainTile(sector, level, row, column, coverage::missedReads)
}

internal class PhoneWorldWindTerrainTile(
    sector: Sector,
    level: Level,
    row: Int,
    column: Int,
    missedReads: () -> Long,
) : TerrainTile(sector, level, row, column) {
    private val tileHeights = PhoneWorldWindTileHeights(sector, missedReads)

    override fun prepare(rc: RenderContext) {
        val timestamp = rc.elevationModelTimestamp
        when {
            timestamp == heightTimestamp -> super.prepare(rc)
            tileHeights.areCurrent(rc.globe, heightTimestamp) -> {
                heightTimestamp = timestamp
                super.prepare(rc)
            }
            else -> tileHeights.read(rc.globe) { super.prepare(rc) }
        }
    }

    override fun computeNormals(globe: Globe) = tileHeights.readMore { super.computeNormals(globe) }
}

/** Knows whether the heights a terrain tile was built from are still the ones to show. */
internal class PhoneWorldWindTileHeights(
    private val sector: Sector,
    /** How many elevation reads found no loaded grid so far. */
    private val missedReads: () -> Long,
) {
    /**
     * True once every height, those around the edges included, came from the grid the tile asked for. Until then it
     * is rebuilt on every change, as WorldWind does: a grid refused because too many others were loading is only
     * asked for again when the heights are read again.
     */
    private var settled = false

    fun areCurrent(
        globe: Globe,
        readAt: Long,
    ): Boolean = settled && !globe.isElevationChangedSince(readAt, sector)

    fun read(
        globe: Globe,
        build: () -> Unit,
    ) {
        // Heights read before the geoid has loaded lack its offset, and its loading is not an elevation change.
        settled = globe.geoid.isLoaded
        readMore(build)
    }

    fun readMore(build: () -> Unit) {
        val missed = missedReads()
        build()
        if (missedReads() != missed) settled = false
    }
}
