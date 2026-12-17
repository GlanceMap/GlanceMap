package com.glancemap.glancemapcompanionapp.map.playback

import com.glancemap.glancemapcompanionapp.hike.ActivityPlaybackController
import com.glancemap.glancemapcompanionapp.map.controls.PhoneMapCameraCommand
import com.glancemap.glancemapcompanionapp.map.offline.PhoneMapOfflineSurfaceInputs

/** What one 2D map does for Activity playback. While two maps are compared, each has its own part. */
internal data class PhoneMapPlaybackInput(
    val controller: ActivityPlaybackController,
    val showsMarker: Boolean,
    /** Only the map that owns camera commands follows the marker. */
    val movesCamera: Boolean,
    /** The compared map follows the reported camera, so it has to be reported on every frame. */
    val reportsEveryFrame: Boolean,
) {
    val follows: Boolean get() = movesCamera && controller.run != null && controller.isFollowing

    /** A followed flyover reports the camera once it stops, so it does not recompose the map screen meanwhile. */
    val hidesCamera: Boolean get() = movesCamera && !reportsEveryFrame && controller.isFlying
}

/** A flyover places the camera every frame, which would cut a zoom button's animation short, so it zooms at once. */
internal fun PhoneMapPlaybackInput?.zooming(command: PhoneMapCameraCommand?): PhoneMapCameraCommand? {
    val isFlying = this != null && movesCamera && controller.isFlying
    return if (isFlying) command?.copy(instant = true) else command
}

internal fun PhoneMapOfflineSurfaceInputs.basePlayback(): PhoneMapPlaybackInput? =
    playback?.let {
        PhoneMapPlaybackInput(
            controller = it,
            showsMarker = handover.baseOverlays,
            movesCamera = !comparisonOwnsFollowAndCommands,
            reportsEveryFrame = comparisonOwnsUserCamera,
        )
    }

internal fun PhoneMapOfflineSurfaceInputs.comparisonPlayback(): PhoneMapPlaybackInput? =
    playback?.let {
        PhoneMapPlaybackInput(
            controller = it,
            showsMarker = handover.comparisonOverlays,
            movesCamera = comparisonOwnsFollowAndCommands,
            reportsEveryFrame = true,
        )
    }
