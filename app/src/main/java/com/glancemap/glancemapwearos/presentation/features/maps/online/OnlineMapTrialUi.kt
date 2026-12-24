package com.glancemap.glancemapwearos.presentation.features.maps.online

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.SwitchButton
import androidx.wear.compose.material3.Text
import com.glancemap.glancemapwearos.BuildConfig
import kotlinx.coroutines.delay

internal const val ONLINE_MAP_TRIAL_ACTION = "com.glancemap.glancemapwearos.action.ONLINE_MAP_TRIAL"
private const val CREDIT_VISIBLE_MS = 6_000L

/** The online map and its tests at the end of the Maps list. Trial builds only, so the texts are not translated. */
internal fun ScalingLazyListScope.onlineMapTrialItems(
    selectedMap: String?,
    onSelect: (String?) -> Unit,
) {
    if (!BuildConfig.WATCH_ONLINE_MAP_TRIAL) return
    item {
        Text(
            text = "Online (trial)",
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
        )
    }
    item {
        SwitchButton(
            modifier = Modifier.fillMaxWidth(),
            checked = isOnlineMapSelection(selectedMap),
            onCheckedChange = { onSelect(if (it) OPEN_TOPO_MAP_SELECTION else null) },
            label = { Text(OPEN_TOPO_MAP_NAME) },
            secondaryLabel = { Text(text = OPEN_TOPO_MAP_CREDIT, fontSize = 9.sp, maxLines = 3) },
        )
    }
    item {
        val context = LocalContext.current
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                context.startActivity(Intent(ONLINE_MAP_TRIAL_ACTION).setPackage(context.packageName))
            },
            label = { Text("Speed and battery test") },
        )
    }
}

/** Names the map's makers for a few seconds; the Maps list always shows the same credit. */
@Composable
internal fun OnlineMapCredit(selectedMap: String?) {
    if (!isOnlineMapSelection(selectedMap)) return
    var visible by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(CREDIT_VISIBLE_MS)
        visible = false
    }
    if (visible) {
        Box(Modifier.fillMaxSize().padding(bottom = 44.dp), contentAlignment = Alignment.BottomCenter) {
            OnlineMapCreditText()
        }
    }
}

@Composable
internal fun OnlineMapCreditText(modifier: Modifier = Modifier) {
    Text(
        text = OPEN_TOPO_MAP_CREDIT,
        modifier =
            modifier
                .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        color = Color.White,
        fontSize = 8.sp,
        lineHeight = 10.sp,
        textAlign = TextAlign.Center,
    )
}
