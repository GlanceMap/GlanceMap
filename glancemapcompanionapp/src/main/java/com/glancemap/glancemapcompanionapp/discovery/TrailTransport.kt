package com.glancemap.glancemapcompanionapp.discovery

import androidx.annotation.StringRes
import com.glancemap.glancemapcompanionapp.R
import com.google.gson.JsonObject

/** A ride that some published trails include. It is never part of the walking line, distance, climb or time. */
internal enum class TrailTransport(
    @param:StringRes val messageResource: Int,
) {
    CABLE_CAR(R.string.discovery_includes_cable_car),
    FERRY(R.string.discovery_includes_ferry),
    TRAIN(R.string.discovery_includes_train),
}

private val TRAIN_RAILWAYS = setOf("rail", "narrow_gauge", "light_rail", "subway", "tram", "monorail")

/** Reads OSM way tags. A way that is also a road or path is walked, for example beside tram rails. */
internal fun trailTransport(tags: JsonObject): TrailTransport? =
    when {
        tags.trailText("highway").isNotBlank() -> null
        tags.trailText("aerialway").isNotBlank() || tags.trailText("railway") == "funicular" -> TrailTransport.CABLE_CAR
        tags.trailText("route") == "ferry" -> TrailTransport.FERRY
        tags.trailText("railway") in TRAIN_RAILWAYS -> TrailTransport.TRAIN
        else -> null
    }
