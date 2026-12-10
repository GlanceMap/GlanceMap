package com.glancemap.glancemapcompanionapp.layout

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalMaterial3Api::class)
@RunWith(AndroidJUnit4::class)
class CompanionSheetNavigationBarUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    /** Red content taller than the screen, in a white sheet that opens at half height. */
    @Test
    fun halfOpenSheetKeepsItsContentAboveTheNavigationBar() {
        lateinit var sheet: SheetState
        composeRule.setContent {
            sheet = rememberModalBottomSheetState(skipPartiallyExpanded = false)
            ModalBottomSheet(onDismissRequest = {}, sheetState = sheet, containerColor = Color.White) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clipSheetContentAboveNavigationBar()
                        .verticalScroll(rememberScrollState()),
                ) {
                    Box(Modifier.fillMaxWidth().height(2_000.dp).background(Color.Red))
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { assertEquals(SheetValue.PartiallyExpanded, sheet.currentValue) }

        val navigationBarPx =
            composeRule.runOnIdle {
                ViewCompat
                    .getRootWindowInsets(composeRule.activity.window.decorView)
                    ?.getInsets(WindowInsetsCompat.Type.navigationBars())
                    ?.bottom ?: 0
            }
        assumeTrue("The device has no navigation bar at the bottom", navigationBarPx > 0)
        val screen = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        assertTrue("content shows above the bar", screen.isRedAt(screen.height - navigationBarPx - MARGIN_PX))
        assertFalse("content shows behind the bar", screen.isRedAt(screen.height - navigationBarPx + MARGIN_PX))
        assertFalse("content shows behind the bar", screen.isRedAt(screen.height - MARGIN_PX))
    }

    /** Near the left edge, clear of the system buttons. Tolerates the translucent bar some versions draw. */
    private fun Bitmap.isRedAt(y: Int): Boolean {
        val pixel = getPixel(width / 20, y)
        val red = android.graphics.Color.red(pixel)
        return red - android.graphics.Color.green(pixel) > RED_DIFFERENCE
    }

    private companion object {
        const val MARGIN_PX = 4
        const val RED_DIFFERENCE = 40
    }
}
