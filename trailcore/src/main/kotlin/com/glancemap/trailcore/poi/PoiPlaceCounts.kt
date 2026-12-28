package com.glancemap.trailcore.poi

/**
 * How many places a file holds for each combination of categories they are filed under.
 *
 * A place can be filed under several categories. Adding up the categories counts it several times;
 * the combinations give the number of different places in any set of categories without asking the file.
 */
data class PoiPlaceCounts(
    val byCategories: Map<Set<Int>, Int> = emptyMap(),
) {
    val categoryIds: Set<Int> by lazy { byCategories.keys.flatMapTo(mutableSetOf()) { it } }

    /** The number of different places filed under at least one of [categoryIds]. */
    fun placesIn(categoryIds: Set<Int>): Int =
        if (categoryIds.isEmpty()) {
            0
        } else {
            byCategories.entries.sumOf { (filedUnder, places) ->
                if (filedUnder.any(categoryIds::contains)) places else 0
            }
        }

    /** The same places under other categories; a category [target] gives nothing for is dropped. */
    fun regrouped(target: (Int) -> Int?): PoiPlaceCounts {
        val regrouped = mutableMapOf<Set<Int>, Int>()
        byCategories.forEach { (filedUnder, places) ->
            val targets = filedUnder.mapNotNullTo(mutableSetOf(), target)
            if (targets.isNotEmpty()) regrouped[targets] = (regrouped[targets] ?: 0) + places
        }
        return PoiPlaceCounts(regrouped)
    }

    companion object {
        /**
         * Reads a `.poi` file's rows for [of]: the joined [categoryIds] and a place count. One scan of the category
         * table gives every count the lists show, so nothing is counted again when a folder is opened or switched.
         */
        const val FILE_SQL =
            "SELECT filed_under, COUNT(*) FROM " +
                "(SELECT GROUP_CONCAT(category) AS filed_under FROM poi_category_map GROUP BY id) GROUP BY filed_under"

        /** Reads the categories of one place, or of a group of places, as SQLite's `GROUP_CONCAT` writes them. */
        fun categoryIds(joined: String): Set<Int> {
            val parts = joined.split(',')
            return parts.mapNotNullTo(mutableSetOf()) { it.trim().toIntOrNull() }
        }

        /** Adds up rows of [categoryIds] and place counts; the same categories may come in any order. */
        fun of(rows: Iterable<Pair<Set<Int>, Int>>): PoiPlaceCounts {
            val byCategories = mutableMapOf<Set<Int>, Int>()
            rows.forEach { (filedUnder, places) ->
                if (filedUnder.isNotEmpty()) byCategories[filedUnder] = (byCategories[filedUnder] ?: 0) + places
            }
            return PoiPlaceCounts(byCategories)
        }
    }
}
