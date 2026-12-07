package com.glancemap.glancemapcompanionapp.map.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneMapOfflineFeatureTapSettingTest {
    @Test
    fun `tapping offline map features is on by default and survives normalising`() {
        assertTrue(PhoneMapSettings().offlineFeatureTapEnabled)
        assertTrue(PhoneMapSettings().normalized().offlineFeatureTapEnabled)
    }

    @Test
    fun `turning it off is kept through normalising`() {
        assertFalse(PhoneMapSettings(offlineFeatureTapEnabled = false).normalized().offlineFeatureTapEnabled)
    }
}
