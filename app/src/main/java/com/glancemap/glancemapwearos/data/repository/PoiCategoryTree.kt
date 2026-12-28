package com.glancemap.glancemapwearos.data.repository

/**
 * Which listed categories lie inside which, to tick them together.
 *
 * Folders the app adds have negative ids and hold no places themselves, so their tick only says that something
 * inside them is ticked. A file's own category that has others inside keeps a tick of its own.
 */
internal class PoiCategoryTree(
    private val parentIds: Map<Int, Int?>,
) {
    private val childIds = parentIds.keys.groupBy { parentIds[it] }

    /** Everything ticked once [categoryId] and all inside it are switched on or off. */
    fun tickedAfter(
        ticked: Set<Int>,
        categoryId: Int,
        enabled: Boolean,
    ): Set<Int> {
        val switched = descendantsOf(categoryId) + categoryId
        return withFolderTicks(if (enabled) ticked + switched else ticked - switched)
    }

    /** [ticked] with the app's own folders following what is inside them. */
    fun withFolderTicks(ticked: Set<Int>): Set<Int> {
        val folders = parentIds.keys.filter(::isAppFolder)
        val withTicks = folders.filter { folder -> descendantsOf(folder).any { it in ticked && !isAppFolder(it) } }
        return ticked - folders.toSet() + withTicks
    }

    fun descendantsOf(categoryId: Int): Set<Int> {
        val found = mutableSetOf<Int>()

        // Merging same-named categories can put a category inside itself.
        fun walk(parentId: Int) {
            childIds[parentId].orEmpty().forEach { if (found.add(it)) walk(it) }
        }
        walk(categoryId)
        return found
    }

    private fun isAppFolder(id: Int): Boolean = id < 0 && id in childIds
}
