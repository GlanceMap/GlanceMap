package com.glancemap.glancemapwearos.testing

import com.glancemap.glancemapwearos.data.repository.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class FakeSettingsRepositoryTest {
    @Test
    fun plainValuesBecomeChangeableFlowsAndGivenFlowsAreUsedAsIs() =
        runTest {
            val fake =
                FakeSettingsRepository(
                    mapOf(
                        "activityProfile" to SettingsRepository.ACTIVITY_PROFILE_BIKE,
                        "recordingSampleIntervalSeconds" to flowOf(7),
                    ),
                )

            assertEquals(SettingsRepository.ACTIVITY_PROFILE_BIKE, fake.repository.activityProfile.first())
            assertEquals(7, fake.repository.recordingSampleIntervalSeconds.first())
            fake.state<String>("activityProfile").value = SettingsRepository.ACTIVITY_PROFILE_HIKE
            assertEquals(SettingsRepository.ACTIVITY_PROFILE_HIKE, fake.repository.activityProfile.first())
        }

    @Test
    fun settersAreRecordedAndMissingSettingsFailLoudly() =
        runTest {
            val fake = FakeSettingsRepository()

            fake.repository.setActivityProfile(SettingsRepository.ACTIVITY_PROFILE_BIKE)

            assertEquals(
                listOf(FakeSettingsCall("setActivityProfile", listOf(SettingsRepository.ACTIVITY_PROFILE_BIKE))),
                fake.calls,
            )
            val error = assertThrows(UnsupportedOperationException::class.java) { fake.repository.activityProfile }
            assertEquals("FakeSettingsRepository does not provide activityProfile", error.message)
        }
}
