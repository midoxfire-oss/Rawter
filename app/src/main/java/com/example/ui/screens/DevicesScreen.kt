package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Radar
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.SignalWifi4Bar
import androidx.compose.material.icons.outlined.SignalWifiOff
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.local.DeviceEntity
import com.example.data.local.RouterConfig
import com.example.data.local.RouterType
import com.example.data.network.LiveTrafficSample
import com.example.data.network.LocalNetworkInfo
import com.example.ui.DeviceFilter
import com.example.ui.RouterUiState
import com.example.ui.theme.LocalStatusColors
import com.example.util.FormatUtils

@Composable
fun DevicesScreen(
    uiState: RouterUiState,
    config: RouterConfig,
    devices: List<DeviceEntity>,
    liveTraffic: LiveTrafficSample,
    onFilterChange: (DeviceFilter) -> Unit,
    onScanClick: () -> Unit,
    onCancelScan: () -> Unit,
    onSyncApiClick: () -> Unit,
    onDeviceClick: (DeviceEntity) -> Unit,
    onQuickRename: (DeviceEntity, String) -> Unit,
    onToggleBlock: (DeviceEntity) -> Unit,
    onOpenRouterTab: () -> Unit,
    onOpenSpeedTest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = LocalStatusColors.current
    var renamingDevice by remember { mutableStateOf<DeviceEntity?>(null) }
    val filteredDevices = devices.filter { d ->
        when (uiState.selectedFilter) {
            DeviceFilter.ALL -> true
            DeviceFilter.ONLINE -> d.isOnline
            DeviceFilter.LIMITED -> d.hasSpeedLimit
            DeviceFilter.BLOCKED -> d.isBlocked
            DeviceFilter.QUOTA -> d.hasQuota
        }
    }

    val onlineCount = devices.count { it.isOnline }
    val totalBytes = devices.sumOf { it.cycleTotalBytes }
    val limitedOrBlockedCount = devices.count { it.hasSpeedLimit || it.isBlocked }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hero") {
            NetworkHeroCard(
                networkInfo = uiState.networkInfo,
                config = config,
                liveTraffic = liveTraffic,
                isScanning = uiState.isScanning,
                scanProgress = uiState.scanProgress,
                isSyncingApi = uiState.isSyncingApi,
                onScanClick = onScanClick,
                onCancelScan = onCancelScan,
                onSyncApiClick = onSyncApiClick,
                onOpenSpeedTest = onOpenSpeedTest,
            )
        }

        item(key = "metrics") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                MetricTile(
                    label = stringResource(R.string.metric_online),
                    value = "$onlineCount",
                    accent = status.online,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.metric_total_usage),
                    value = if (totalBytes > 0L) FormatUtils.formatBytes(totalBytes) else FormatUtils.ltr("0 MB"),
                    accent = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                MetricTile(
                    label = stringResource(R.string.metric_limited),
                    value = "$limitedOrBlockedCount",
                    accent = if (limitedOrBlockedCount > 0) status.warn else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        item(key = "filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val filterLabels = listOf(
                    DeviceFilter.ALL to stringResource(R.string.filter_all),
                    DeviceFilter.ONLINE to stringResource(R.string.filter_online),
                    DeviceFilter.LIMITED to stringResource(R.string.filter_limited),
                    DeviceFilter.QUOTA to stringResource(R.string.filter_quota),
                    DeviceFilter.BLOCKED to stringResource(R.string.filter_blocked),
                )
                filterLabels.forEach { (filter, label) ->
                    FilterChip(
                        selected = uiState.selectedFilter == filter,
                        onClick = { onFilterChange(filter) },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.testTag("filter_${filter.name.lowercase()}"),
                    )
                }
            }
        }

        if (filteredDevices.isEmpty()) {
            item(key = "empty") {
                EmptyDevicesCard(
                    hasAnyDevices = devices.isNotEmpty(),
                    onScanClick = onScanClick,
                    onOpenRouterTab = onOpenRouterTab,
                )
            }
        } else {
            items(filteredDevices, key = { it.deviceKey }) { device ->
                DeviceCard(
                    device = device,
                    onClick = { onDeviceClick(device) },
                    onRenameClick = { renamingDevice = device },
                    onToggleBlock = { onToggleBlock(device) },
                )
            }
        }
    }

    renamingDevice?.let { target ->
        var draftName by remember(target.deviceKey) { mutableStateOf(target.customName) }
        AlertDialog(
            onDismissRequest = { renamingDevice = null },
            title = { Text("تسمية الجهاز") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = FormatUtils.ltr(target.ipAddress) +
                            if (target.macAddress.isNotBlank()) " • ${FormatUtils.ltr(target.macAddress.uppercase())}" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text(stringResource(R.string.control_nickname_label)) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_rename_input"),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onQuickRename(target, draftName)
                        renamingDevice = null
                    },
                    modifier = Modifier.testTag("quick_rename_save_button"),
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { renamingDevice = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun NetworkHeroCard(
    networkInfo: LocalNetworkInfo,
    config: RouterConfig,
    liveTraffic: LiveTrafficSample,
    isScanning: Boolean,
    scanProgress: Float,
    isSyncingApi: Boolean,
    onScanClick: () -> Unit,
    onCancelScan: () -> Unit,
    onSyncApiClick: () -> Unit,
    onOpenSpeedTest: () -> Unit,
) {
    val status = LocalStatusColors.current
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_router_hero_1798271304138)
    } else null

    val modeLabel = when (config.routerType) {
        RouterType.MIKROTIK_REST -> stringResource(R.string.mode_mikrotik)
        RouterType.OPENWRT_UBUS -> stringResource(R.string.mode_openwrt)
        RouterType.WEB_ONLY -> stringResource(R.string.mode_lan_only)
    }

    val animatedProgress by animateFloatAsState(
        targetValue = scanProgress.coerceIn(0f, 1f),
        label = "scan_progress",
    )

    Card(
        shape = RoundedCornerShape(24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            AsyncImage(
                model = R.drawable.img_router_hero_1798271304138,
                contentDescription = stringResource(R.string.cd_hero_bg),
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize(),
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xCC0A131A),
                                Color(0xE80A1218),
                            )
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (networkInfo.isWifiConnected) status.online.copy(alpha = 0.2f)
                                    else status.warn.copy(alpha = 0.2f)
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (networkInfo.isWifiConnected) {
                                    Icons.Outlined.SignalWifi4Bar
                                } else {
                                    Icons.Outlined.SignalWifiOff
                                },
                                contentDescription = null,
                                tint = if (networkInfo.isWifiConnected) status.online else status.warn,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Column {
                            Text(
                                text = networkInfo.ssid ?: if (networkInfo.isWifiConnected) {
                                    stringResource(R.string.hero_connected_wifi)
                                } else {
                                    stringResource(R.string.hero_no_wifi)
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = Color(0xFFEFF6FA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = networkInfo.bandLabel.ifBlank { modeLabel },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFA7C0CE),
                            )
                        }
                    }

                    StatusPill(
                        text = modeLabel,
                        containerColor = Color(0x3322D3EE),
                        contentColor = Color(0xFF7BE8FA),
                    )
                }

                // Real telemetry chips row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    HeroTelemetryChip(
                        label = stringResource(R.string.hero_gateway_label),
                        value = FormatUtils.ltr(
                            config.gatewayIp.ifBlank { networkInfo.gatewayIp }.ifBlank { "—" }
                        ),
                        modifier = Modifier.weight(1.2f),
                    )
                    HeroTelemetryChip(
                        label = stringResource(R.string.hero_signal_label),
                        value = if (networkInfo.isWifiConnected && networkInfo.signalPercent > 0) {
                            FormatUtils.ltr("${networkInfo.signalPercent}%")
                        } else "—",
                        modifier = Modifier.weight(0.9f),
                    )
                    HeroTelemetryChip(
                        label = stringResource(R.string.hero_link_speed_label),
                        value = if (networkInfo.linkSpeedMbps > 0) {
                            FormatUtils.ltr("${networkInfo.linkSpeedMbps} Mbps")
                        } else "—",
                        modifier = Modifier.weight(1f),
                    )
                }

                AnimatedVisibility(visible = isScanning) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            color = Color(0xFF22D3EE),
                            trackColor = Color(0x33FFFFFF),
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                        Text(
                            text = "${stringResource(R.string.action_scanning)} ${FormatUtils.ltr("${(animatedProgress * 100).toInt()}%")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFA7C0CE),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = if (isScanning) onCancelScan else onScanClick,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF22D3EE),
                            contentColor = Color(0xFF042029),
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("scan_network_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Radar,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = stringResource(
                                if (isScanning) R.string.action_stop_scan else R.string.action_scan
                            ),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }

                    if (config.routerType != RouterType.WEB_ONLY) {
                        OutlinedButton(
                            onClick = onSyncApiClick,
                            enabled = !isSyncingApi,
                            border = BorderStroke(1.dp, Color(0x667BE8FA)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("sync_router_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = stringResource(R.string.action_refresh),
                                tint = Color(0xFF7BE8FA),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = onOpenSpeedTest,
                        border = BorderStroke(1.dp, Color(0x6634D399)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("hero_speed_test_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Speed,
                            contentDescription = stringResource(R.string.speed_title),
                            tint = Color(0xFF34D399),
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = FormatUtils.formatLiveRate(liveTraffic.rxKbps),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF34D399),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroTelemetryChip(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0x28FFFFFF))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF9AB4C3),
            maxLines = 1,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = Color(0xFFF3FAFD),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DeviceCard(
    device: DeviceEntity,
    onClick: () -> Unit,
    onRenameClick: () -> Unit,
    onToggleBlock: () -> Unit,
) {
    val status = LocalStatusColors.current
    val badgeBg = when {
        device.isBlocked -> status.dangerContainer
        device.isOnline -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val badgeTint = when {
        device.isBlocked -> status.danger
        device.isOnline -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (device.isBlocked) status.danger.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("device_card_${device.ipAddress}"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DeviceIconBadge(
                    category = device.categoryEnum,
                    containerColor = badgeBg,
                    iconTint = badgeTint,
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        device.isBlocked -> status.danger
                                        device.isOnline -> status.online
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                    }
                                )
                        )
                        Text(
                            text = device.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = buildString {
                            append(FormatUtils.ltr(device.ipAddress))
                            if (device.macAddress.isNotBlank()) {
                                append("  •  ")
                                append(FormatUtils.ltr(device.macAddress.uppercase()))
                            }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRenameClick,
                        modifier = Modifier.testTag("rename_device_${device.ipAddress}"),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = "تسمية الجهاز",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                    if (!device.isGateway && !device.isCurrentDevice) {
                        IconButton(
                            onClick = onToggleBlock,
                            modifier = Modifier.testTag("toggle_block_${device.ipAddress}"),
                        ) {
                            Icon(
                                imageVector = if (device.isBlocked) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                                contentDescription = stringResource(
                                    if (device.isBlocked) R.string.action_restore_internet else R.string.action_cut_internet
                                ),
                                tint = if (device.isBlocked) status.online else status.danger,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    } else {
                        IconButton(onClick = onClick) {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = stringResource(R.string.control_device_title),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            // Status pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                if (device.isGateway) {
                    StatusPill(
                        text = stringResource(R.string.status_gateway),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
                if (device.isCurrentDevice) {
                    StatusPill(
                        text = stringResource(R.string.status_this_phone),
                        containerColor = status.onlineContainer,
                        contentColor = status.online,
                    )
                }
                if (device.isBlocked) {
                    StatusPill(
                        text = stringResource(R.string.status_blocked),
                        containerColor = status.dangerContainer,
                        contentColor = status.danger,
                    )
                }
                if (device.hasSpeedLimit) {
                    StatusPill(
                        text = "↓ ${FormatUtils.formatSpeedKbps(device.downloadLimitKbps)} / ↑ ${FormatUtils.formatSpeedKbps(device.uploadLimitKbps)}",
                        containerColor = status.warnContainer,
                        contentColor = status.warn,
                    )
                }
                if (device.hasQuota) {
                    StatusPill(
                        text = "حد الباقة: ${FormatUtils.formatQuotaMb(device.quotaLimitMb)}",
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                    )
                }
                if (device.scheduleEnabled) {
                    val label = device.scheduleLabel.ifBlank { "مجدول" }
                    StatusPill(
                        text = "$label ${FormatUtils.ltr("${com.example.data.network.ScheduleEvaluator.formatTime(device.scheduleStartHour, device.scheduleStartMinute)}–${com.example.data.network.ScheduleEvaluator.formatTime(device.scheduleEndHour, device.scheduleEndMinute)}")}",
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                }
            }

            // Live speed & quota progress (shown when router reports data or quota is set)
            if (device.cycleTotalBytes > 0L || device.rxRateKbps > 0L || device.txRateKbps > 0L || device.hasQuota) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (device.hasQuota) {
                                "${FormatUtils.formatMb(device.cycleUsedMb)} / ${FormatUtils.formatQuotaMb(device.quotaLimitMb)}"
                            } else {
                                "المستهلك: ${FormatUtils.formatBytes(device.cycleTotalBytes)}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (device.rxRateKbps > 0L || device.txRateKbps > 0L) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.ArrowDownward,
                                        contentDescription = null,
                                        tint = status.online,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = FormatUtils.formatLiveRate(device.rxRateKbps),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = status.online,
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                    Text(
                                        text = FormatUtils.formatLiveRate(device.txRateKbps),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }

                    if (device.hasQuota) {
                        val barColor = when {
                            device.quotaProgress >= 1f -> status.danger
                            device.quotaProgress >= 0.8f -> status.warn
                            else -> MaterialTheme.colorScheme.primary
                        }
                        LinearProgressIndicator(
                            progress = { device.quotaProgress.coerceIn(0f, 1f) },
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyDevicesCard(
    hasAnyDevices: Boolean,
    onScanClick: () -> Unit,
    onOpenRouterTab: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Speed,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(32.dp),
                )
            }
            Text(
                text = if (hasAnyDevices) "لا توجد أجهزة مطابقة للفلتر الحالي" else stringResource(R.string.empty_devices_title),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.empty_devices_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (!hasAnyDevices) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = onScanClick,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_scan_button"),
                    ) {
                        Icon(Icons.Outlined.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_scan))
                    }
                    OutlinedButton(
                        onClick = onOpenRouterTab,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("empty_connect_router_button"),
                    ) {
                        Icon(Icons.Outlined.Router, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.nav_router))
                    }
                }
            }
        }
    }
}
