package com.glancemap.glancemapwearos.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CompassHintSettingsTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test
    fun isOnByDefaultAndKeepsTheChoiceAndTheLastTime() =
        runBlocking {
            val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            try {
                val file = temporaryFolder.newFile("hint.preferences_pb")
                val settings = CompassHintSettingsStore(PreferenceDataStoreFactory.create(scope = scope) { file })
                assertEquals(CompassHintPreferences(enabled = true, lastShownAtMs = null), settings.preferences.first())
                settings.setShown(42L)
                settings.setEnabled(false)
                assertEquals(CompassHintPreferences(enabled = false, lastShownAtMs = 42L), settings.preferences.first())
            } finally {
                scope.cancel()
            }
        }
}
