package com.glancemap.glancemapcompanionapp.transfer

import com.glancemap.glancemapcompanionapp.testing.InMemorySharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchHeldGpxTest {
    private val preferences = InMemorySharedPreferences()
    private var now = 1_000L

    private fun held() = WatchHeldGpx(preferences) { now }

    @Test
    fun aFileFromTheWatchIsAddedAndAListReplacesIt() {
        held().listed("w1", setOf("AA"))
        held().received("w1", "BB")
        held().received("w2", "cc")
        assertEquals(setOf("aa", "bb", "cc"), held().load())

        held().listed("w1", emptySet())
        assertEquals(setOf("cc"), held().load())
    }

    @Test
    fun aWatchNotHeardFromForAMonthIsForgotten() {
        held().listed("old", setOf("aa"))
        now += WatchHeldGpx.FORGET_AFTER_MS
        assertEquals(setOf("aa"), held().load())

        now += 1
        held().received("new", "bb")
        assertEquals(setOf("bb"), held().load())
    }
}
