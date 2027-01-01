package com.glancemap.glancemapwearos.data.repository

import com.glancemap.trailcore.poi.PoiPlaceCounts
import java.io.DataInputStream
import java.io.DataOutputStream

/**
 * A small file sorted as OpenAndroMaps sorts them: drinking water, springs and huts repeat under several
 * activities, and one place can be in two kinds.
 */
internal object OamPoiFixture {
    const val CYCLING_WATER = 2
    const val CYCLING_SPRINGS = 3
    const val HIKING_WATER = 5
    const val HIKING_SPRINGS = 6
    const val HIKING_HUTS = 7
    const val CAMPING_HUTS = 9
    const val BAKERIES = 11
    const val NEW_KIND = 12
    const val NOTES = 14

    private val categories =
        listOf(
            RawPoiCategory(1, "010: Cycling / Radfahren", 15),
            RawPoiCategory(CYCLING_WATER, "Drinking water / Trinkwasser", 1),
            RawPoiCategory(CYCLING_SPRINGS, "Springs / Quellen", 1),
            RawPoiCategory(4, "020: Hiking / Wandern", 15),
            RawPoiCategory(HIKING_WATER, "Drinking water / Trinkwasser", 4),
            RawPoiCategory(HIKING_SPRINGS, "Springs / Quellen", 4),
            RawPoiCategory(HIKING_HUTS, "Alpine Huts / Alpenhütten", 4),
            RawPoiCategory(8, "040: Camping + Picnic / Camping + Picknick", 15),
            RawPoiCategory(CAMPING_HUTS, "Alpine Huts / Alpenhütten", 8),
            RawPoiCategory(10, "130: Shops / Geschäfte", 15),
            RawPoiCategory(BAKERIES, "Bakeries / Bäckereien", 10),
            RawPoiCategory(NEW_KIND, "Cheese Cellars / Käsekeller", 10),
            RawPoiCategory(13, "300: MappersInformation / MappersInformation", 15),
            RawPoiCategory(NOTES, "noexit yes / noexit yes", 13),
            RawPoiCategory(15, "root", null),
        )

    /** 26 places and 6 notes. */
    private val places =
        PoiPlaceCounts.of(
            listOf(
                setOf(CYCLING_WATER, HIKING_WATER) to 10,
                setOf(CYCLING_SPRINGS, HIKING_SPRINGS) to 4,
                // Springs one can drink from.
                setOf(CYCLING_WATER, HIKING_WATER, CYCLING_SPRINGS, HIKING_SPRINGS) to 2,
                setOf(HIKING_HUTS, CAMPING_HUTS) to 3,
                // A hut with drinking water.
                setOf(HIKING_HUTS, CAMPING_HUTS, CYCLING_WATER, HIKING_WATER) to 1,
                setOf(BAKERIES) to 5,
                setOf(NEW_KIND) to 1,
                setOf(NOTES) to 6,
            ),
        )

    val metadata = poiCategoryMetadata(categories, places)
}

/** A file from another source, with categories of its own inside each other. */
internal object OtherPoiFixture {
    const val FOOD = 1
    const val BAKERY = 2
    const val SPRING = 3
    const val FOUNTAIN = 4

    val metadata =
        poiCategoryMetadata(
            listOf(
                RawPoiCategory(FOOD, "Food", null),
                RawPoiCategory(BAKERY, "Bakery", FOOD),
                RawPoiCategory(SPRING, "Spring", null),
                RawPoiCategory(FOUNTAIN, "Fountain", null),
            ),
            PoiPlaceCounts.of(
                listOf(
                    setOf(FOOD) to 7,
                    setOf(BAKERY) to 2,
                    setOf(SPRING) to 4,
                    setOf(SPRING, FOUNTAIN) to 1,
                    setOf(FOUNTAIN) to 3,
                ),
            ),
        )
}

internal object WholeNumberCodec : PoiMetadataCodec<Int> {
    override fun read(input: DataInputStream): Int = input.readInt()

    override fun write(
        output: DataOutputStream,
        value: Int,
    ) = output.writeInt(value)
}
