package com.glancemap.glancemapcompanionapp.routes

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf

/** A dropped night: what to restore on undo. */
internal class MissionNightUndo(
    val dayId: String,
    val previousGpxEndMeters: Double,
)

/**
 * The trip tab's dropped nights, newest last, so undo walks back one move at a time. Each move only changed its own
 * day's finish, so restoring them newest first returns the plan to how it was. The oldest is dropped past [limit].
 */
@Stable
internal class MissionNightUndoHistory(
    private val limit: Int = MISSION_NIGHT_UNDO_LIMIT,
) {
    private val moves = mutableStateListOf<MissionNightUndo>()

    /** The move undo would put back; null when there is nothing to undo. */
    val last: MissionNightUndo?
        get() = moves.lastOrNull()

    fun record(move: MissionNightUndo) {
        moves += move
        while (moves.size > limit) moves.removeAt(0)
    }

    fun pop(): MissionNightUndo? = moves.removeLastOrNull()

    fun clear() = moves.clear()

    private var owner: Any? = null

    /**
     * Keeps the history while [key] stays the same, and clears it when the key changes (another trip, or a day
     * ticked done), so a move is never undone underneath a later tick. The panel leaving the screen keeps it.
     */
    fun keepFor(key: Any) {
        if (owner != null && owner != key) moves.clear()
        owner = key
    }
}

private const val MISSION_NIGHT_UNDO_LIMIT = 20
