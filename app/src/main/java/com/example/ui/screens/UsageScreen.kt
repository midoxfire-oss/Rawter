package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DeviceEntity
import com.example.data.local.EventType
import com.example.data.local.RouterEventEntity
import com.example.data.network.LiveTrafficSample
import com.example.data.network.SpeedTestState
import com.example.ui.theme.LocalStatusColors
import com.example.util.FormatUtils

@Composable
fun UsageScreen(
    devices: List<DeviceEntity>,
    events: List<RouterEventEntity>,
    speedTest: SpeedTestState,
    liveTraffic: LiveTrafficSample,
    wifiLinkSpeedMbps: Int,
    onStartSpeedTest: () -> Unit,
    onStopSpeedTest: () -> Unit,
    onDeviceClick: (DeviceEntity) -> Unit,
    onResetAllCounters: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = LocalStatusColors.current
    val totalDownload = devices.sumOf { it.rxBytesTotal }
    val totalUpload = devices.sumOf { it.txBytesTotal }
    val totalCycleBytes = devices.sumOf { it.cycleTotalBytes }
    val consumers = devices
        .filter { it.cycleTotalBytes > 0L }
        .sortedByDescending { it.cycleTotalBytes }

    val sliceColors = listOf(
        MaterialTheme.colorScheme.primary,
        status.online,
        status.warn,
        Color(0xFF60A5FA),
        Color(0xFFA78BFA),
        status.danger,
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.usage_title), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        stringResource(R.string.usage_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (totalCycleBytes > 0L) {
                    OutlinedButton(
                        onClick = onResetAllCounters,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("reset_all_counters_button"),
                    ) {
                        Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_reset_counter), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        item(key = "speed_test") {
            SpeedTestCard(
                state = speedTest,
                liveTraffic = liveTraffic,
                wifiLinkSpeedMbps = wifiLinkSpeedMbps,
                onStart = onStartSpeedTest,
                onStop = onStopSpeedTest,
            )
        }

        item(key = "donut_card") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (consumers.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            Icons.Outlined.DataUsage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(40.dp),
                        )
                        Text(
                            text = stringResource(R.string.usage_empty_chart),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(18.dp),
                        ) {
                            Box(
                                modifier = Modifier.size(124.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val strokeWidth = 18.dp.toPx()
                                    val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                                    val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                                    var startAngle = -90f
                                    consumers.take(6).forEachIndexed { idx, d ->
                                        val sweep = ((d.cycleTotalBytes.toFloat() / totalCycleBytes.toFloat()) * 360f)
                                            .coerceAtLeast(3f)
                                        drawArc(
                                            color = sliceColors[idx % sliceColors.size],
                                            startAngle = startAngle,
                                            sweepAngle = sweep,
                                            useCenter = false,
                                            topLeft = topLeft,
                                            size = arcSize,
                                            style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
                                        )
                                        startAngle += sweep
                                    }
                                }
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = FormatUtils.formatBytes(totalCycleBytes),
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    )
                                    Text(
                                        text = "الدورة",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                UsageLegendStat(
                                    label = stringResource(R.string.usage_download),
                                    value = FormatUtils.formatBytes(totalDownload),
                                    dotColor = status.online,
                                )
                                UsageLegendStat(
                                    label = stringResource(R.string.usage_upload),
                                    value = FormatUtils.formatBytes(totalUpload),
                                    dotColor = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (consumers.isNotEmpty()) {
            item(key = "top_title") {
                Text(
                    text = stringResource(R.string.usage_top_consumers),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(consumers, key = { "c_${it.deviceKey}" }) { device ->
                val share = (device.cycleTotalBytes.toFloat() / totalCycleBytes.coerceAtLeast(1L).toFloat())
                    .coerceIn(0f, 1f)
                val barColor = sliceColors[consumers.indexOf(device) % sliceColors.size]

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onDeviceClick(device) },
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = device.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "${FormatUtils.formatBytes(device.cycleTotalBytes)} (${FormatUtils.ltr("${(share * 100).toInt()}%")})",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { share },
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                    }
                }
            }
        }

        item(key = "events_title") {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.usage_events_title),
                style = MaterialTheme.typography.titleMedium,
            )
        }

        if (events.isEmpty()) {
            item(key = "events_empty") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = stringResource(R.string.usage_empty_events),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(18.dp),
                    )
                }
            }
        } else {
            items(events, key = { it.id }) { event ->
                EventRow(event = event)
            }
        }
    }
}

@Composable
private fun UsageLegendStat(
    label: String,
    value: String,
    dotColor: Color,
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
private fun EventRow(event: RouterEventEntity) {
    val status = LocalStatusColors.current
    val (icon, tint) = when (event.typeEnum) {
        EventType.SCAN -> Icons.Outlined.Radar to MaterialTheme.colorScheme.primary
        EventType.SYNC -> Icons.Outlined.Sync to status.online
        EventType.LIMIT -> Icons.Outlined.Speed to status.warn
        EventType.BLOCK, EventType.QUOTA_CUT -> Icons.Outlined.Block to status.danger
        EventType.SCHEDULE_CUT -> Icons.Outlined.Speed to status.warn
        EventType.UNBLOCK -> Icons.Outlined.CheckCircle to status.online
        EventType.RESET -> Icons.Outlined.RestartAlt to MaterialTheme.colorScheme.primary
        EventType.ERROR -> Icons.Outlined.ErrorOutline to status.danger
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = event.deviceName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = event.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = FormatUtils.formatTimestamp(event.timestampMs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
