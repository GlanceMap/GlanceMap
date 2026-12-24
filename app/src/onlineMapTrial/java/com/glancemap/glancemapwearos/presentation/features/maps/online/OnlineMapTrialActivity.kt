package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import com.glancemap.glancemapwearos.presentation.features.maps.DisplayFrameMapView
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.mapsforge.map.android.graphics.AndroidGraphicFactory
import org.mapsforge.map.android.view.MapView

/** Runs the speed and battery tests on a map of its own, away from the Navigate screen. */
class OnlineMapTrialActivity : ComponentActivity() {
    private var progress by mutableStateOf("")
    private var report by mutableStateOf<List<String>>(emptyList())
    private var running by mutableStateOf(false)
    private var job: Job? = null
    private lateinit var mapView: MapView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AndroidGraphicFactory.createInstance(application)
        mapView = DisplayFrameMapView(this).apply { mapScaleBar.isVisible = false }
        setContent {
            MaterialTheme {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    AndroidView(factory = { mapView }, modifier = Modifier.fillMaxSize())
                    if (running) RunningTest() else TestMenu()
                }
            }
        }
    }

    override fun onStop() {
        if (running) {
            job?.cancel()
            report = listOf("The test stopped because the screen closed.")
        }
        super.onStop()
    }

    override fun onDestroy() {
        job?.cancel()
        mapView.destroyAll()
        super.onDestroy()
    }

    private fun startTest(test: suspend OnlineMapTrialRun.() -> List<String>) {
        if (running) return
        running = true
        report = emptyList()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        job =
            lifecycleScope.launch {
                val trial = OnlineMapTrialRun(this@OnlineMapTrialActivity, mapView) { progress = it }
                try {
                    report = trial.test()
                } finally {
                    trial.close()
                    running = false
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
    }

    @Composable
    private fun RunningTest() {
        Box(Modifier.fillMaxSize().padding(vertical = 24.dp)) {
            Text(
                text = progress,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                textAlign = TextAlign.Center,
                fontSize = 12.sp,
            )
            OnlineMapCreditText(Modifier.align(Alignment.BottomCenter))
        }
    }

    @Composable
    private fun TestMenu() {
        val listState = rememberScalingLazyListState()
        // Results and refusals stand at the top, above the buttons that lead to them.
        LaunchedEffect(report) { listState.scrollToItem(0) }
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().background(Color.Black),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 32.dp),
        ) {
            items(report) { line -> MenuText(line) }
            item { MenuText("Speed test, about 1 min") }
            items(TrialConnection.entries) { connection ->
                MenuButton(connection.label) { startTest { loadingTest(connection) } }
            }
            item { MenuText("Battery test, 20 min off the charger, screen on") }
            items(TrialConnection.entries) { connection ->
                MenuButton(connection.label) { startTest { batteryTest(connection) } }
            }
        }
    }

    @Composable
    private fun MenuText(text: String) {
        Text(
            text = text,
            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
            textAlign = TextAlign.Center,
            fontSize = 12.sp,
        )
    }

    @Composable
    private fun MenuButton(
        label: String,
        onClick: () -> Unit,
    ) {
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth(), label = { Text(label) })
    }
}
