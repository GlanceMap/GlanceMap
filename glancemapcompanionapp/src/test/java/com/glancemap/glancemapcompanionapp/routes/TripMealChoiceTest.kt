package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Test

class TripMealChoiceTest {
    @Test
    fun aTapMovesAMealThroughPackProvidedAndNot() {
        assertEquals(TripMeal.PACK, TripMeal.UNPLANNED.nextMealChoice())
        assertEquals(TripMeal.PROVIDED, TripMeal.PACK.nextMealChoice())
        assertEquals(TripMeal.NOT_NEEDED, TripMeal.PROVIDED.nextMealChoice())
        assertEquals(TripMeal.PACK, TripMeal.NOT_NEEDED.nextMealChoice())
    }
}
