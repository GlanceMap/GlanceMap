package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MissionDayRowNameTest {
    @Test
    fun `names made of a GPX timestamp are hidden`() {
        listOf("26 11:20", "2026-11-26", "26/11 08.15", " 7 ").forEach { assertTrue(it, it.looksLikeTimestamp()) }
    }

    @Test
    fun `real day names are kept`() {
        listOf("Refuge du Goûter", "Day 2", "Plitvice 2", "", "  ").forEach { assertFalse(it, it.looksLikeTimestamp()) }
    }
}
