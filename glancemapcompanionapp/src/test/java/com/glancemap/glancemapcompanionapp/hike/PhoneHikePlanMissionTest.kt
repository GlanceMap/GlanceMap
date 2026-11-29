package com.glancemap.glancemapcompanionapp.hike

import com.glancemap.glancemapcompanionapp.routes.MissionPlanRepository
import com.glancemap.glancemapcompanionapp.routes.MissionStageSplit
import com.glancemap.glancemapcompanionapp.routes.missionAdventureUpdateForRoute
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import kotlin.io.path.createTempDirectory

class PhoneHikePlanMissionTest {
    @Test
    fun suggestedDaysAreAboutSevenHoursEachWithinTheDialogRange() {
        assertEquals(1, phoneHikeMissionSuggestedDays(0.0))
        assertEquals(1, phoneHikeMissionSuggestedDays(7 * 3_600.0))
        assertEquals(2, phoneHikeMissionSuggestedDays(7 * 3_600.0 + 60))
        assertEquals(8, phoneHikeMissionSuggestedDays(52 * 3_600.0))
        assertEquals(PHONE_HIKE_MISSION_MAX_DAYS, phoneHikeMissionSuggestedDays(1_000 * 3_600.0))
    }

    @Test
    fun aNewMissionHasOneDatedHikingDayPerChosenDayAndTheActivityStart() =
        runBlocking {
            val directory = createTempDirectory("plan-mission").toFile()
            try {
                val update =
                    missionAdventureUpdateForRoute(
                        "Tour",
                        LocalDate.parse("2026-11-29"),
                        3,
                        "08:00",
                        MissionStageSplit.DISTANCE,
                    )
                val index = MissionPlanRepository(directory, "Legacy").saveAdventure(null, update)
                val adventure = index.adventures.single { it.id == index.selectedAdventureId }
                assertEquals("Tour", adventure.name)
                assertEquals("08:00", adventure.defaultStartTime)
                assertEquals(MissionStageSplit.DISTANCE, adventure.stageSplit)
                val days = index.days.filter { it.adventureId == adventure.id }
                assertEquals(listOf("2026-11-29", "2026-11-30", "2026-12-01"), days.map { it.plannedDate })
                assertEquals(listOf(false, false, false), days.map { it.isRestDay })
            } finally {
                directory.deleteRecursively()
            }
        }
}
