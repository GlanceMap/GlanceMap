package com.glancemap.glancemapcompanionapp.map.recording

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.glancemap.glancemapcompanionapp.R

/**
 * The live dashboard's rows. All rows stack, or one shows at a time and a swipe moves between them, with dots
 * below as on the watch.
 */
@Composable
internal fun PhoneRecordingDashboardRows(
    rows: List<List<PhoneActivityMetric>>,
    showMode: PhoneDashboardShowMode,
    modifier: Modifier = Modifier,
) {
    if (showMode == PhoneDashboardShowMode.ALL || rows.size <= 1) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { PhoneRecordingDashboardRow(it) }
        }
        return
    }
    val pager = rememberPagerState { rows.size }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        HorizontalPager(state = pager, pageSpacing = 8.dp, modifier = Modifier.testTag("recording-dashboard-pager")) {
            PhoneRecordingDashboardRow(rows[it])
        }
        PhoneRecordingDashboardDots(count = rows.size, current = pager.currentPage)
    }
}

/**
 * One dashboard row. Its metric count sets the layout, as on the watch: one very large number, two or three
 * side by side, or four as two by two. Fewer metrics show bigger numbers.
 */
@Composable
internal fun PhoneRecordingDashboardRow(
    metrics: List<PhoneActivityMetric>,
    modifier: Modifier = Modifier,
) {
    val columns = phoneDashboardRowColumns(metrics.size)
    val valueStyle = phoneDashboardValueStyle(metrics.size)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        metrics.chunked(columns).forEach { line ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                line.forEach { metric ->
                    PhoneRecordingDashboardTile(metric, valueStyle, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

/** Four metrics sit two by two; one to three share a single line. */
internal fun phoneDashboardRowColumns(metricCount: Int): Int =
    when {
        metricCount >= MAX_PHONE_DASHBOARD_ROW_METRICS -> 2
        else -> metricCount.coerceAtLeast(1)
    }

@Composable
private fun phoneDashboardValueStyle(metricCount: Int): TextStyle =
    when (metricCount) {
        1 -> MaterialTheme.typography.displaySmall
        2 -> MaterialTheme.typography.headlineSmall
        3 -> MaterialTheme.typography.titleLarge
        else -> MaterialTheme.typography.titleMedium
    }

@Composable
private fun PhoneRecordingDashboardTile(
    metric: PhoneActivityMetric,
    valueStyle: TextStyle,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier.testTag("recording-metric-${metric.label}"),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(
            Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = metric.value,
                style = valueStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(metric.label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 2,
            )
        }
    }
}

@Composable
private fun PhoneRecordingDashboardDots(
    count: Int,
    current: Int,
) {
    val description = stringResource(R.string.phone_rec_dashboard_page, current + 1, count)
    Row(
        Modifier.fillMaxWidth().semantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        repeat(count) { index ->
            Box(
                Modifier
                    .size(6.dp)
                    .background(
                        color =
                            if (index == current) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        shape = CircleShape,
                    ),
            )
        }
    }
}
