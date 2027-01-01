package com.glancemap.glancemapcompanionapp.discovery

/** Which filter shows its choices. */
internal class TrailFilterMenuState(
    val open: TrailFilterKind?,
    val onOpen: (TrailFilterKind?) -> Unit,
    val onClear: () -> Unit,
)
