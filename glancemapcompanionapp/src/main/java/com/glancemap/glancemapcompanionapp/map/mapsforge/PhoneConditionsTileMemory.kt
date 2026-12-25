package com.glancemap.glancemapcompanionapp.map.mapsforge

import com.glancemap.glancemapcompanionapp.map.conditions.PhoneConditionsImage
import com.glancemap.glancemapcompanionapp.map.conditions.conditionsImageToKeep
import org.mapsforge.core.model.Tile
import java.time.Instant

/** One tile of one radar or lightning frame, or hotspot or snow day. */
internal data class PhoneConditionsTileKey(
    val image: PhoneConditionsImage,
    val tile: Tile,
)

/** What one drawing of the map shows, and the tiles it still needs. */
internal class PhoneConditionsFrame<T>(
    val tiles: Map<Tile, T>,
    val missing: Set<PhoneConditionsTileKey>,
)

/**
 * The tiles of the current image, and of the one before it until the new one covers the view: the map then changes
 * from one image to the next as a whole, without a gap and without a mix of two times. Used from Mapsforge's drawing
 * thread, the download threads and the main thread; nothing here waits.
 */
internal class PhoneConditionsTileMemory<T : Any>(
    private val keptTiles: Int = KEPT_TILES,
) {
    private val tiles = LinkedHashMap<PhoneConditionsTileKey, T>(keptTiles, 0.75f, true)
    private val failed = mutableSetOf<PhoneConditionsTileKey>()
    private var current: PhoneConditionsImage? = null
    private var previous: PhoneConditionsImage? = null

    /** Returns the older image that stays up while the tiles of [next] load. */
    @Synchronized
    fun show(
        next: PhoneConditionsImage?,
        now: Instant,
    ): PhoneConditionsImage? {
        if (next != current) {
            previous = conditionsImageToKeep(previous ?: current, next, now)
            current = next
            tiles.keys.retainAll { it.image == current || it.image == previous }
            failed.clear()
        }
        return previous
    }

    /** Ends the wait for the new image: from here on only its own tiles are drawn. */
    @Synchronized
    fun dropPrevious() {
        previous = null
        tiles.keys.retainAll { it.image == current }
    }

    @Synchronized
    fun isCurrent(key: PhoneConditionsTileKey): Boolean = key.image == current

    /** Null when there is no image, or when it is too old to be shown. */
    @Synchronized
    fun frame(
        view: Set<Tile>,
        now: Instant,
    ): PhoneConditionsFrame<T>? {
        val image = current?.takeIf { now.isBefore(it.expiresAt) } ?: return null
        val loaded = view.loadedOf(image)
        val missing = view.map { PhoneConditionsTileKey(image, it) }.filter { it.tile !in loaded && it !in failed }
        if (missing.isEmpty() && previous != null) dropPrevious()
        val older = previous?.takeIf { now.isBefore(it.expiresAt) }
        val shown = older?.let { view.loadedOf(it) } ?: loaded
        forgetBeyond(maxOf(keptTiles, view.size * 2))
        return PhoneConditionsFrame(shown, missing.toSet())
    }

    @Synchronized
    fun loaded(
        key: PhoneConditionsTileKey,
        tile: T,
    ) {
        if (isCurrent(key)) tiles[key] = tile
    }

    /** A tile that failed is not asked for again before [retryFailed]. */
    @Synchronized
    fun failed(key: PhoneConditionsTileKey) {
        if (isCurrent(key)) failed += key
    }

    /** Returns whether there is something to ask for again. */
    @Synchronized
    fun retryFailed(): Boolean {
        val any = failed.isNotEmpty()
        failed.clear()
        return any
    }

    private fun Set<Tile>.loadedOf(image: PhoneConditionsImage): Map<Tile, T> {
        val loaded = mapNotNull { tile -> tiles[PhoneConditionsTileKey(image, tile)]?.let { tile to it } }
        return loaded.toMap()
    }

    /** Drops the tiles drawn longest ago; the ones of this view have just been read, so they stay. */
    private fun forgetBeyond(limit: Int) {
        val oldestFirst = tiles.keys.iterator()
        while (tiles.size > limit && oldestFirst.hasNext()) {
            oldestFirst.next()
            oldestFirst.remove()
        }
    }
}

/** A quarter of a megabyte each; a phone screen shows about twenty. */
private const val KEPT_TILES = 48
