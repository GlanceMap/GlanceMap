package com.glancemap.glancemapcompanionapp.map.controls

import android.view.ViewConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * While full screen hides the controls, a map tap brings them back only once it is known to open no popup. The
 * tap reaches the screen before its popup does: the offline renderer confirms a single tap after the double-tap
 * timeout and then looks up the tapped map feature, and POI markers open their card after the tap. A tap that
 * opens a popup leaves the controls hidden; a tap on an empty spot restores them.
 */
@Stable
internal class PhoneMapFullscreenTapRestore(
    private val restoreControls: () -> Unit,
) {
    /** The tap waiting to restore the controls, or null. */
    var pendingTap by mutableStateOf<Int?>(null)
        private set
    private var lastTap = 0
    private var lookupTap: Int? = null

    /** Called for an empty-spot tap while the controls are hidden, instead of showing them at once. */
    fun deferRestore() {
        lastTap++
        pendingTap = lastTap
        lookupTap = null
    }

    /** A popup opened from the tap: the controls stay hidden. */
    fun popupOpened() {
        pendingTap = null
        lookupTap = null
    }

    /** A map feature lookup started for the pending tap; returns the token to pass to [lookupFinished]. */
    fun lookupStarted(): Int? {
        lookupTap = pendingTap
        return pendingTap
    }

    /** The lookup found nothing to show (or was cancelled): restore the controls unless a newer tap took over. */
    fun lookupFinished(tap: Int?) {
        if (tap != null && tap == pendingTap) restore()
    }

    /** The tap's popup window passed; restore the controls unless a lookup for that tap is still running. */
    fun windowElapsed(tap: Int) {
        if (tap == pendingTap && lookupTap != tap) restore()
    }

    private fun restore() {
        pendingTap = null
        lookupTap = null
        restoreControls()
    }
}

/** Restores the controls once a pending tap's popup window passed without a popup or a running lookup. */
@Composable
internal fun PhoneMapFullscreenTapRestoreEffect(restore: PhoneMapFullscreenTapRestore) {
    val tap = restore.pendingTap
    LaunchedEffect(tap) {
        if (tap != null) {
            delay(phoneMapFullscreenTapRestoreWindowMillis())
            restore.windowElapsed(tap)
        }
    }
}

/** Outlasts the double-tap timeout after which the offline renderer confirms the tap and opens its popup. */
internal fun phoneMapFullscreenTapRestoreWindowMillis(): Long {
    val doubleTapTimeoutMillis = ViewConfiguration.getDoubleTapTimeout().toLong()
    return doubleTapTimeoutMillis + TAP_CONFIRMATION_MARGIN_MS
}

private const val TAP_CONFIRMATION_MARGIN_MS = 100L
