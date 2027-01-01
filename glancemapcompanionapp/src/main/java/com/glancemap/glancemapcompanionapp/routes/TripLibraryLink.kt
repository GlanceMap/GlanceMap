package com.glancemap.glancemapcompanionapp.routes

import android.content.Context
import com.google.gson.Gson
import com.google.gson.annotations.SerializedName

/**
 * What the Library holds for one trip: its route and POI folders and the files the trip wrote there.
 * Trip edits rewrite these files; Library edits never flow back. Links are kept apart from the trip plan,
 * keyed by trip id, so a duplicated trip starts unlinked and gets folders of its own.
 */
internal data class TripLibraryLink(
    @field:SerializedName("routeFolderId")
    val routeFolderId: String? = null,
    /** The name the trip gave its route folder; a folder still carrying it follows a trip rename. */
    @field:SerializedName("routeFolderName")
    val routeFolderName: String? = null,
    @field:SerializedName("poiFolderId")
    val poiFolderId: String? = null,
    @field:SerializedName("poiFolderName")
    val poiFolderName: String? = null,
    /** The user deleted the route folder in the Library, so the trip stops filling it. */
    @field:SerializedName("routeFolderRemoved")
    val routeFolderRemoved: Boolean? = null,
    @field:SerializedName("poiFolderRemoved")
    val poiFolderRemoved: Boolean? = null,
    /** Day id to the day's GPX in the route folder. */
    @field:SerializedName("days")
    val savedDays: Map<String, TripLibraryDayFile>? = null,
    @field:SerializedName("poiFileName")
    val poiFileName: String? = null,
    @field:SerializedName("poiContentKey")
    val poiContentKey: String? = null,
    /** The full GPX files the days are cut from; the map hid them when they joined the trip. */
    @field:SerializedName("sourceRouteIds")
    val savedSourceRouteIds: Set<String>? = null,
) {
    val days: Map<String, TripLibraryDayFile>
        get() = savedDays.orEmpty()

    val sourceRouteIds: Set<String>
        get() = savedSourceRouteIds.orEmpty()
}

internal data class TripLibraryDayFile(
    @field:SerializedName("routeId")
    val routeId: String,
    /** What the file was cut from; a day whose key changed gets its GPX rewritten. */
    @field:SerializedName("contentKey")
    val contentKey: String,
) {
    /** Its id was saved before its GPX was written and filed; the next sync rewrites and files it. */
    val isUnfiled: Boolean
        get() = contentKey == UNFILED_DAY_CONTENT_KEY
}

/** The content key of a day file whose id is reserved but whose GPX may not be written or filed yet. */
internal const val UNFILED_DAY_CONTENT_KEY = ""

/** Trip links in their own preferences file, so the trip plan's format and its edits stay unchanged. */
internal class TripLibraryLinkStore(
    context: Context,
) {
    private val preferences =
        context.applicationContext.getSharedPreferences("trip_library_links", Context.MODE_PRIVATE)

    /** Unreadable links stop the sync rather than reading as none, which would file every trip again. */
    fun load(): Map<String, TripLibraryLink> =
        checkNotNull(decodeTripLibraryLinks(preferences.getString(KEY_LINKS, null))) {
            "Could not read the trip Library links."
        }

    fun save(links: Map<String, TripLibraryLink>) {
        check(preferences.edit().putString(KEY_LINKS, encodeTripLibraryLinks(links)).commit()) {
            "Could not save the trip Library links."
        }
    }

    private companion object {
        const val KEY_LINKS = "links"
    }
}

private data class SavedTripLibraryLinks(
    @field:SerializedName("links")
    val links: Map<String, TripLibraryLink>? = null,
)

/** Nothing saved means no trip is linked yet; `null` means saved links that cannot be read. */
internal fun decodeTripLibraryLinks(json: String?): Map<String, TripLibraryLink>? {
    if (json == null) return emptyMap()
    val saved = runCatching { Gson().fromJson(json, SavedTripLibraryLinks::class.java) }.getOrNull()
    return saved?.links
}

internal fun encodeTripLibraryLinks(links: Map<String, TripLibraryLink>): String {
    val saved = SavedTripLibraryLinks(links)
    return Gson().toJson(saved)
}
