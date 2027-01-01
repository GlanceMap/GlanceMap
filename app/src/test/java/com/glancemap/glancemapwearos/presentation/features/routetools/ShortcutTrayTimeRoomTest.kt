package com.glancemap.glancemapwearos.presentation.features.routetools

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortcutTrayTimeRoomTest {
    @Test
    fun largeWatchKeepsTheGridOnTheSideButtonsLine() {
        val room = shortcutTrayTimeRoom(screenHeight = 233.dp, actionHeight = 30.dp)

        assertEquals(1.5f, room.fullDrop.value, 0.01f)
        assertEquals(0f, room.trayDrop.value, 0.01f)
    }

    @Test
    fun tallScreenMovesNothing() {
        assertEquals(ShortcutTrayTimeRoom(), shortcutTrayTimeRoom(screenHeight = 260.dp, actionHeight = 30.dp))
    }

    @Test
    fun fullStaysClearOfTheTimeAndTheGridClearOfTheBottomButton() {
        // Screen height, side button, and where the bottom button starts above the lower edge.
        val roundWatches =
            listOf(
                Triple(192.dp, 26.dp, 26.dp),
                Triple(205.dp, 28.dp, 29.dp),
                Triple(216.dp, 28.dp, 29.dp),
                Triple(225.dp, 30.dp, 32.dp),
                Triple(233.dp, 30.dp, 32.dp),
            )

        roundWatches.forEach { (height, action, bottomButton) ->
            val room = shortcutTrayTimeRoom(height, action)
            val chip: Dp = action + 6.dp
            val fullTop = height / 2 - 96.dp + (48.dp - chip) / 2 + room.fullDrop + room.trayDrop
            val gridBottom = height / 2 + 24.dp + chip / 2 + room.trayDrop

            assertTrue("time overlaps at $height", fullTop >= 28.dp)
            assertTrue("bottom button overlaps at $height", gridBottom <= height - bottomButton)
            assertTrue("Full overlaps the grid at $height", room.fullDrop <= (48.dp - chip) / 2)
        }
    }
}
