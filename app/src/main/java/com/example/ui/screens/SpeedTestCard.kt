package com.example.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.network.LiveTrafficSample
import com.example.data.network.SpeedTestPhase
import com.example.data.network.SpeedTestState
import com.example.ui.theme.LocalStatusColors
import com.example.util.FormatUtils
import java.util.Locale

@Composable
fun SpeedTestCard(
    state: SpeedTestState,
    liveTraffic: LiveTrafficSample,
    wifiLinkSpeedMbps: Int,
    onStart: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = LocalStatusColors.current

    val gaugeMax = maxOf(100f, state.downloadMbps * 1.25f, state.uploadMbps * 1.25f)
    val targetFraction = (state.liveGaugeMbps / gaugeMax).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "speed_gauge_fraction",
    )

    val phaseText = when (state.phase) {
        SpeedTestPhase.IDLE -> stringResource(R.string.speed_phase_idle)
        SpeedTestPhase.PING -> stringResource(R.string.speed_phase_ping)
        SpeedTestPhase.DOWNLOAD -> stringResource(R.string.speed_phase_download)
        SpeedTestPhase.UPLOAD -> stringResource(R.string.speed_phase_upload)
        SpeedTestPhase.DONE -> stringResource(R.string.speed_phase_done)
        SpeedTestPhase.ERROR -> stringResource(R.string.speed_phase_error)
    }

    val arcAccent = when (state.phase) {
        SpeedTestPhase.UPLOAD -> MaterialTheme.colorScheme.primary
        SpeedTestPhase.ERROR -> status.danger
        else -> status.online
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Speed,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Column {
                        Text(stringResource(R.string.speed_title), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.speed_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                StatusPill(
                    text = phaseText,
                    containerColor = arcAccent.copy(alpha = 0.16f),
                    contentColor = arcAccent,
                )
            }

            // Custom Canvas radial speedometer gauge (240° sweep)
            Box(
                modifier = Modifier
                    .size(190.dp)
                    .padding(top = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                val primaryColor = MaterialTheme.colorScheme.primary
                val secondaryColor = status.online
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 16.dp.toPx()
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    val topLeft = Offset(stroke / 2f, stroke / 2f)
                    val startAngle = 150f
                    val sweepTotal = 240f

                    drawArc(
                        color = trackColor,
                        startAngle = startAngle,
                        sweepAngle = sweepTotal,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round),
                    )

                    if (animatedFraction > 0.005f) {
                        drawArc(
                            brush = Brush.sweepGradient(
                                colors = listOf(secondaryColor, primaryColor, secondaryColor),
                            ),
                            startAngle = startAngle,
                            sweepAngle = sweepTotal * animatedFraction,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = FormatUtils.ltr(String.format(Locale.US, "%.1f", state.liveGaugeMbps)),
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = FormatUtils.ltr("Mbps"),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (wifiLinkSpeedMbps > 0) {
                        Text(
                            text = "ربط الواي فاي: ${FormatUtils.ltr("$wifiLinkSpeedMbps Mbps")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Measured Metrics Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpeedStatTile(
                    label = stringResource(R.string.speed_download),
                    value = if (state.downloadMbps > 0f) FormatUtils.ltr(String.format(Locale.US, "%.1f Mbps", state.downloadMbps)) else "—",
                    accent = status.online,
                    modifier = Modifier.weight(1f),
                )
                SpeedStatTile(
                    label = stringResource(R.string.speed_upload),
                    value = if (state.uploadMbps > 0f) FormatUtils.ltr(String.format(Locale.US, "%.1f Mbps", state.uploadMbps)) else "—",
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SpeedStatTile(
                    label = stringResource(R.string.speed_ping),
                    value = if (state.pingMs > 0) FormatUtils.ltr("${state.pingMs} ms") else "—",
                    accent = if (state.pingMs in 1..40) status.online else status.warn,
                    modifier = Modifier.weight(1f),
                )
                SpeedStatTile(
                    label = stringResource(R.string.speed_jitter),
                    value = if (state.pingMs > 0) FormatUtils.ltr("${state.jitterMs} ms") else "—",
                    accent = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }

            // Quality verdict after test completion
            if (state.phase == SpeedTestPhase.DONE) {
                val (verdict, verdictColor) = when {
                    state.downloadMbps >= 50f -> stringResource(R.string.speed_quality_excellent) to status.online
                    state.downloadMbps >= 20f -> stringResource(R.string.speed_quality_good) to MaterialTheme.colorScheme.primary
                    state.downloadMbps >= 6f -> stringResource(R.string.speed_quality_medium) to status.warn
                    else -> stringResource(R.string.speed_quality_low) to status.danger
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = verdictColor.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = verdict,
                        style = MaterialTheme.typography.labelLarge,
                        color = verdictColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            if (state.phase == SpeedTestPhase.ERROR && !state.errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = status.dangerContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = state.errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = status.danger,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Live device throughput strip from TrafficStats
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.speed_live_now),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ArrowDownward, contentDescription = null, tint = status.online, modifier = Modifier.size(14.dp))
                            Text(
                                FormatUtils.formatLiveRate(liveTraffic.rxKbps),
                                style = MaterialTheme.typography.labelMedium,
                                color = status.online,
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.ArrowUpward, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                            Text(
                                FormatUtils.formatLiveRate(liveTraffic.txKbps),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            Button(
                onClick = if (state.isRunning) onStop else onStart,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("start_speed_test_button"),
            ) {
                Icon(
                    imageVector = when {
                        state.isRunning -> Icons.Outlined.Stop
                        state.phase == SpeedTestPhase.DONE -> Icons.Outlined.Refresh
                        else -> Icons.Outlined.PlayArrow
                    },
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(
                        when {
                            state.isRunning -> R.string.speed_stop
                            state.phase == SpeedTestPhase.DONE -> R.string.speed_retest
                            else -> R.string.speed_start
                        }
                    ),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun SpeedStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = accent,
            maxLines = 1,
        )
    }
}
