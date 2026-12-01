package com.glancemap.glancemapcompanionapp.routes

import org.junit.Assert.assertEquals
import org.junit.Test

class MissionMealChoiceTest {
    @Test
    fun aTapMovesAMealThroughPackProvidedAndNot() {
        assertEquals(MissionMeal.PACK, MissionMeal.UNPLANNED.nextMealChoice())
        assertEquals(MissionMeal.PROVIDED, MissionMeal.PACK.nextMealChoice())
        assertEquals(MissionMeal.NOT_NEEDED, MissionMeal.PROVIDED.nextMealChoice())
        assertEquals(MissionMeal.PACK, MissionMeal.NOT_NEEDED.nextMealChoice())
    }
}
