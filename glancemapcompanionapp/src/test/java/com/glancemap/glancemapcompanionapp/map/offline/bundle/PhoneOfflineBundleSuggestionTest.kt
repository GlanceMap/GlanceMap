package com.glancemap.glancemapcompanionapp.map.offline.bundle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneOfflineBundleSuggestionTest {
    @Test
    fun aKnownLocationSuggestsTheAreasCoveringIt() {
        val suggested = phoneOfflineBundleSuggestedAreas(latitude = 49.7913, longitude = 9.9534)

        assertTrue(suggested.any { it.id == "germany-bayern" })
        assertTrue(suggested.none { it.id == "germany-hessen" })
    }

    @Test
    fun noLocationOrAnInvalidOneSuggestsNothingSoTheManualListStaysAsItWas() {
        assertEquals(emptyList<Any>(), phoneOfflineBundleSuggestedAreas(latitude = null, longitude = null))
        assertEquals(emptyList<Any>(), phoneOfflineBundleSuggestedAreas(latitude = 45.0, longitude = null))
        assertEquals(emptyList<Any>(), phoneOfflineBundleSuggestedAreas(latitude = 91.0, longitude = 10.0))
    }
}
