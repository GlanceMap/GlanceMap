package com.glancemap.glancemapcompanionapp.map.poi

import com.glancemap.glancemapcompanionapp.refuges.PoiSqliteFiling
import com.glancemap.trailcore.poi.PoiFileCategory
import com.glancemap.trailcore.poi.PoiPlaceCounts

/**
 * A small file sorted as OpenAndroMaps sorts them: drinking water, springs and huts repeat under several
 * activities, and one place can be in two kinds.
 */
internal object OamPoiFixture {
    const val FILE = "region.osm.poi"
    const val CYCLING_WATER = 2
    const val CYCLING_SPRINGS = 3
    const val HIKING_WATER = 5
    const val HIKING_SPRINGS = 6
    const val HIKING_HUTS = 7
    const val CAMPING_HUTS = 9
    const val SHOPS_BAKERIES = 11
    const val SHOPS_NEW_KIND = 12
    const val NOTES = 14

    val filing =
        PoiSqliteFiling(
            categories =
                listOf(
                    PoiFileCategory(1, "010: Cycling / Radfahren", 15),
                    PoiFileCategory(CYCLING_WATER, "Drinking water / Trinkwasser", 1),
                    PoiFileCategory(CYCLING_SPRINGS, "Springs / Quellen", 1),
                    PoiFileCategory(4, "020: Hiking / Wandern", 15),
                    PoiFileCategory(HIKING_WATER, "Drinking water / Trinkwasser", 4),
                    PoiFileCategory(HIKING_SPRINGS, "Springs / Quellen", 4),
                    PoiFileCategory(HIKING_HUTS, "Alpine Huts / Alpenhütten", 4),
                    PoiFileCategory(8, "040: Camping + Picnic / Camping + Picknick", 15),
                    PoiFileCategory(CAMPING_HUTS, "Alpine Huts / Alpenhütten", 8),
                    PoiFileCategory(10, "130: Shops / Geschäfte", 15),
                    PoiFileCategory(SHOPS_BAKERIES, "Bakeries / Bäckereien", 10),
                    PoiFileCategory(SHOPS_NEW_KIND, "Cheese Cellars / Käsekeller", 10),
                    PoiFileCategory(13, "300: MappersInformation / MappersInformation", 15),
                    PoiFileCategory(NOTES, "noexit yes / noexit yes", 13),
                    PoiFileCategory(15, "root", null),
                ),
            places =
                PoiPlaceCounts.of(
                    listOf(
                        setOf(CYCLING_WATER, HIKING_WATER) to 10,
                        setOf(CYCLING_SPRINGS, HIKING_SPRINGS) to 4,
                        // Springs one can drink from.
                        setOf(CYCLING_WATER, HIKING_WATER, CYCLING_SPRINGS, HIKING_SPRINGS) to 2,
                        setOf(HIKING_HUTS, CAMPING_HUTS) to 3,
                        // A hut with drinking water.
                        setOf(HIKING_HUTS, CAMPING_HUTS, CYCLING_WATER, HIKING_WATER) to 1,
                        setOf(SHOPS_BAKERIES) to 5,
                        setOf(SHOPS_NEW_KIND) to 1,
                        setOf(NOTES) to 6,
                    ),
                ),
        )

    /** 32 rows in the file's index, 6 of them only notes. */
    val contents = filing.toFileContents(poiCount = 32)

    val source =
        PhoneMapPoiSource(
            fileName = FILE,
            isReadable = true,
            poiCount = contents.poiCount,
            categories = contents.categories,
            places = contents.places,
            leftOutCategoryIds = contents.leftOutCategoryIds,
        )
}
