package com.glancemap.glancemapcompanionapp.hike

/** What the Activity panel offers with nothing open, besides Find trails. */
internal class PhoneHikeEmptyActions(
    /** Opens the Library's GPX picker. */
    val onOpenRoute: () -> Unit = {},
    /** Opens the route builder, as New > Route > Create a new route does. */
    val onCreateRoute: () -> Unit = {},
    val onTripPlan: () -> Unit = {},
)
