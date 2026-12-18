package com.glancemap.glancemapcompanionapp.map.poi

/** The phone's POI files as [PhoneMapPoiViewModel] reads them; [PhoneMapPoiRepository] keeps them in app storage. */
internal interface PhoneMapPoiFiles {
    suspend fun queryViewport(
        viewport: PhoneMapViewport,
        limit: Int,
        enabledSourceFileNames: Set<String>? = null,
        disabledCategoryIds: Map<String, Set<Int>> = emptyMap(),
        oneByOne: PhoneMapPoiOneByOne = PhoneMapPoiOneByOne(),
    ): PhoneMapPoiQueryResult

    /** The POI files' names from the folder listing alone, without opening any of them. */
    suspend fun sourceFileNames(): List<String>

    suspend fun sources(
        disabledSourceFileNames: Set<String> = emptySet(),
        disabledCategoryIds: Map<String, Set<Int>> = emptyMap(),
        oneByOne: PhoneMapPoiOneByOne = PhoneMapPoiOneByOne(),
    ): List<PhoneMapPoiSource>

    /** Re-reads one POI file, so an edit to it does not rescan every region file; `null` once it is gone. */
    suspend fun source(
        fileName: String,
        disabledSourceFileNames: Set<String> = emptySet(),
        disabledCategoryIds: Map<String, Set<Int>> = emptyMap(),
        oneByOne: PhoneMapPoiOneByOne = PhoneMapPoiOneByOne(),
    ): PhoneMapPoiSource?

    /** The categories one POI is filed under, to count it once it is switched on its own. */
    suspend fun poiCategoryIds(
        fileName: String,
        poiId: Long,
    ): Set<Int>

    /** POIs in a category and its sub-categories, for the Library's category list. */
    suspend fun categoryPois(
        fileName: String,
        categoryIds: Set<Int>,
        limit: Int,
    ): List<PhoneMapPoi>

    suspend fun renameSource(
        fileName: String,
        newName: String,
    ): String

    suspend fun deleteSource(fileName: String)
}
