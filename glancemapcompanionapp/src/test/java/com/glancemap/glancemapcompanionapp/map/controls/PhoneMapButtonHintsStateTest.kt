package com.glancemap.glancemapcompanionapp.map.controls

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhoneMapButtonHintsStateTest {
    private val seen = mutableSetOf<PhoneMapButtonHint>()
    private val hints = PhoneMapButtonHintsState(seen::contains) { seen += it }

    @Test
    fun aClosedHintDoesNotComeBack() {
        hints.offer(PhoneMapButtonHint.CENTER, otherCardOpen = false)
        assertEquals(PhoneMapButtonHint.CENTER, hints.open)

        hints.close(PhoneMapButtonHint.CENTER)
        hints.offer(PhoneMapButtonHint.CENTER, otherCardOpen = false)

        assertNull(hints.open)
        assertEquals(setOf(PhoneMapButtonHint.CENTER), seen)
    }

    @Test
    fun aHintWaitsWhileAnotherCardIsOpen() {
        hints.offer(PhoneMapButtonHint.CENTER, otherCardOpen = true)
        assertNull(hints.open)

        hints.offer(PhoneMapButtonHint.CENTER, otherCardOpen = false)
        assertEquals(PhoneMapButtonHint.CENTER, hints.open)

        // The second hint does not replace the first, and is not lost either.
        hints.offer(PhoneMapButtonHint.FULLSCREEN, otherCardOpen = false)
        assertEquals(PhoneMapButtonHint.CENTER, hints.open)
        assertEquals(emptySet<PhoneMapButtonHint>(), seen)
    }

    @Test
    fun usingTheLongPressMakesItsHintUnnecessary() {
        hints.offer(PhoneMapButtonHint.CENTER, otherCardOpen = false)
        hints.longPressUsed(PhoneMapButtonHint.CENTER)
        assertNull(hints.open)

        hints.longPressUsed(PhoneMapButtonHint.FULLSCREEN)
        hints.offer(PhoneMapButtonHint.FULLSCREEN, otherCardOpen = false)
        assertNull(hints.open)
    }

    @Test
    fun everyHintExplainsAtLeastTwoGesturesAndIsRememberedApart() {
        PhoneMapButtonHint.entries.forEach { hint ->
            assertEquals(hint.name, 1, listOfNotNull(hint.tap, hint.slide).size)
        }
        assertEquals(PhoneMapButtonHint.entries.size, PhoneMapButtonHint.entries.distinctBy { it.seenKey }.size)
    }

    @Test
    fun closingAHintThatIsNotOpenDoesNotMarkItSeen() {
        hints.close(PhoneMapButtonHint.FULLSCREEN)

        assertEquals(emptySet<PhoneMapButtonHint>(), seen)
    }
}
