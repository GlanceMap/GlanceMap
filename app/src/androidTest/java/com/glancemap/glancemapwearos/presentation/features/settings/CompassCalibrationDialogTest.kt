package com.glancemap.glancemapwearos.presentation.features.settings

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.glancemap.glancemapwearos.R
import com.glancemap.glancemapwearos.domain.sensors.MagneticCalibrationState
import com.glancemap.glancemapwearos.presentation.design.theme.GlanceMapTheme
import com.glancemap.glancemapwearos.test.SmallRoundWatchMaxText
import com.glancemap.glancemapwearos.test.withWearDeviceConfig
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CompassCalibrationDialogTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private var closed = 0

    @Test
    fun theResultShowsDoneOnASmallWatchAndClosesWithIt() {
        showCalibratedHint()

        composeRule.onNodeWithText(context.getString(R.string.compass_calibration_success_title)).assertIsDisplayed()
        composeRule.onNodeWithText(context.getString(R.string.common_done)).assertIsDisplayed().performClick()

        composeRule.runOnIdle { assertEquals(1, closed) }
    }

    @Test
    fun theResultStaysTenSecondsWithoutATap() {
        composeRule.mainClock.autoAdvance = false
        showCalibratedHint()

        composeRule.mainClock.advanceTimeBy(9_000)
        composeRule.runOnIdle { assertEquals(0, closed) }
        composeRule.mainClock.advanceTimeBy(1_500)
        composeRule.runOnIdle { assertEquals(1, closed) }
    }

    private fun showCalibratedHint() {
        composeRule.setContent {
            withWearDeviceConfig(SmallRoundWatchMaxText) {
                GlanceMapTheme {
                    CompassCalibrationDialog(
                        calibration = MutableStateFlow(MagneticCalibrationState.CALIBRATED),
                        isHint = true,
                        onClose = { closed += 1 },
                    )
                }
            }
        }
    }
}
