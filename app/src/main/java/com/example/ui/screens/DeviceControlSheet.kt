package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DeviceCategory
import com.example.data.local.DeviceEntity
import com.example.data.local.RouterType
import com.example.data.local.TrafficSnapshotEntity
import com.example.data.network.ScheduleEvaluator
import com.example.ui.theme.LocalStatusColors
import com.example.util.FormatUtils

private val SPEED_STEPS_KBPS = listOf(0L, 512L, 1000L, 2000L, 4000L, 5000L, 10000L, 15000L, 20000L, 30000L, 50000L, 100000L)
private val QUOTA_PRESETS_MB = listOf(0L, 512L, 1024L, 2048L, 5120L, 10240L, 20480L)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeviceControlSheet(
    device: DeviceEntity,
    routerType: RouterType,
    trafficHistory: List<TrafficSnapshotEntity>,
    onDismiss: () -> Unit,
    onSave: (
        customName: String,
        category: DeviceCategory,
        downloadKbps: Long,
        uploadKbps: Long,
        quotaMb: Long,
        autoCut: Boolean,
        scheduleEnabled: Boolean,
        scheduleLabel: String,
        scheduleStartHour: Int,
        scheduleStartMinute: Int,
        scheduleEndHour: Int,
        scheduleEndMinute: Int,
        scheduleDaysMask: Int,
    ) -> Unit,
    onToggleBlock: (Boolean) -> Unit,
    onResetCounter: () -> Unit,
) {
    val status = LocalStatusColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var customName by remember(device.deviceKey) { mutableStateOf(device.customName) }
    var category by remember(device.deviceKey) { mutableStateOf(device.categoryEnum) }
    var downIndex by remember(device.deviceKey) {
        mutableFloatStateOf(nearestSpeedIndex(device.downloadLimitKbps).toFloat())
    }
    var upIndex by remember(device.deviceKey) {
        mutableFloatStateOf(nearestSpeedIndex(device.uploadLimitKbps).toFloat())
    }
    var quotaText by remember(device.deviceKey) {
        mutableStateOf(if (device.quotaLimitMb > 0L) device.quotaLimitMb.toString() else "")
    }
    var autoCut by remember(device.deviceKey) { mutableStateOf(device.autoCutOnQuota) }
    var schedEnabled by remember(device.deviceKey) { mutableStateOf(device.scheduleEnabled) }
    var schedLabel by remember(device.deviceKey) { mutableStateOf(device.scheduleLabel.ifBlank { "وقت النوم" }) }
    var schedStartHour by remember(device.deviceKey) { mutableStateOf(device.scheduleStartHour) }
    var schedStartMin by remember(device.deviceKey) { mutableStateOf(device.scheduleStartMinute) }
    var schedEndHour by remember(device.deviceKey) { mutableStateOf(device.scheduleEndHour) }
    var schedEndMin by remember(device.deviceKey) { mutableStateOf(device.scheduleEndMinute) }
    var schedDaysMask by remember(device.deviceKey) { mutableStateOf(device.scheduleDaysMask) }

    val selectedDownKbps = SPEED_STEPS_KBPS[downIndex.toInt().coerceIn(0, SPEED_STEPS_KBPS.lastIndex)]
    val selectedUpKbps = SPEED_STEPS_KBPS[upIndex.toInt().coerceIn(0, SPEED_STEPS_KBPS.lastIndex)]

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DeviceIconBadge(
                    category = category,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    iconTint = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.control_device_title),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = "${FormatUtils.ltr(device.ipAddress)} ${if (device.macAddress.isNotBlank()) "• ${FormatUtils.ltr(device.macAddress.uppercase())}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (routerType == RouterType.WEB_ONLY) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = status.warnContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, status.warn.copy(alpha = 0.4f)),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = status.warn,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.control_lan_notice),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            // Usage & Sparkline
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth(),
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
                            text = if (device.cycleTotalBytes > 0L) {
                                stringResource(R.string.control_quota_used, FormatUtils.formatMb(device.cycleUsedMb))
                            } else {
                                stringResource(R.string.control_no_usage_yet)
                            },
                            style = MaterialTheme.typography.titleSmall,
                        )
                        if (device.cycleTotalBytes > 0L) {
                            OutlinedButton(
                                onClick = onResetCounter,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("reset_device_counter_button"),
                            ) {
                                Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(stringResource(R.string.action_reset_counter), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                    if (device.hasQuota) {
                        LinearProgressIndicator(
                            progress = { device.quotaProgress.coerceIn(0f, 1f) },
                            color = when {
                                device.quotaProgress >= 1f -> status.danger
                                device.quotaProgress >= 0.8f -> status.warn
                                else -> MaterialTheme.colorScheme.primary
                            },
                            trackColor = MaterialTheme.colorScheme.surface,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                    }
                    if (trafficHistory.size >= 2) {
                        TrafficSparkline(
                            snapshots = trafficHistory,
                            lineColor = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Rename & Category
            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it },
                label = { Text(stringResource(R.string.control_nickname_label)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("device_nickname_input"),
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.control_category_label),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeviceCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label()) },
                            leadingIcon = {
                                Icon(cat.icon(), contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Speed limits section
            Text(
                text = stringResource(R.string.control_speed_section),
                style = MaterialTheme.typography.titleMedium,
            )

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.control_download_limit), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = FormatUtils.formatSpeedKbps(selectedDownKbps),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = downIndex,
                    onValueChange = { downIndex = it },
                    valueRange = 0f..(SPEED_STEPS_KBPS.lastIndex).toFloat(),
                    steps = SPEED_STEPS_KBPS.size - 2,
                    modifier = Modifier.testTag("download_speed_slider"),
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(stringResource(R.string.control_upload_limit), style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = FormatUtils.formatSpeedKbps(selectedUpKbps),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = status.online,
                    )
                }
                Slider(
                    value = upIndex,
                    onValueChange = { upIndex = it },
                    valueRange = 0f..(SPEED_STEPS_KBPS.lastIndex).toFloat(),
                    steps = SPEED_STEPS_KBPS.size - 2,
                    modifier = Modifier.testTag("upload_speed_slider"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            // Data Quota & Auto-Cutoff
            Text(
                text = stringResource(R.string.control_quota_section),
                style = MaterialTheme.typography.titleMedium,
            )

            OutlinedTextField(
                value = quotaText,
                onValueChange = { v -> quotaText = v.filter { it.isDigit() }.take(7) },
                label = { Text(stringResource(R.string.control_quota_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("quota_mb_input"),
            )

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                QUOTA_PRESETS_MB.forEach { preset ->
                    FilterChip(
                        selected = (quotaText.toLongOrNull() ?: 0L) == preset,
                        onClick = { quotaText = if (preset == 0L) "" else preset.toString() },
                        label = { Text(FormatUtils.formatQuotaMb(preset)) },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.control_auto_cut), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.control_auto_cut_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = autoCut,
                    onCheckedChange = { autoCut = it },
                    modifier = Modifier.testTag("auto_cut_switch"),
                )
            }

            // Study / Bedtime Schedule Section
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column {
                        Text("جدولة وقت المذاكرة / النوم", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "قطع الإنترنت تلقائياً في أوقات محددة وإعادته بعدها",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Switch(
                    checked = schedEnabled,
                    onCheckedChange = { schedEnabled = it },
                    modifier = Modifier.testTag("schedule_enabled_switch"),
                )
            }

            if (schedEnabled) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ScheduleEvaluator.presets.forEach { p ->
                        FilterChip(
                            selected = schedLabel == p.label && schedStartHour == p.startHour && schedEndHour == p.endHour,
                            onClick = {
                                schedLabel = p.label
                                schedStartHour = p.startHour
                                schedStartMin = p.startMinute
                                schedEndHour = p.endHour
                                schedEndMin = p.endMinute
                                schedDaysMask = p.daysMask
                            },
                            label = { Text(p.label) },
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TimeStepperBox(
                        label = "بداية القطع",
                        hour = schedStartHour,
                        minute = schedStartMin,
                        onHourChange = { schedStartHour = (it + 24) % 24 },
                        modifier = Modifier.weight(1f),
                    )
                    TimeStepperBox(
                        label = "نهاية القطع",
                        hour = schedEndHour,
                        minute = schedEndMin,
                        onHourChange = { schedEndHour = (it + 24) % 24 },
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ScheduleEvaluator.weekdayShortLabels.forEachIndexed { idx, label ->
                        FilterChip(
                            selected = ScheduleEvaluator.isDayEnabled(schedDaysMask, idx),
                            onClick = { schedDaysMask = ScheduleEvaluator.toggleDay(schedDaysMask, idx) },
                            label = { Text(label) },
                        )
                    }
                }

                val currentlyInWindow = ScheduleEvaluator.isInBlockedWindow(
                    startHour = schedStartHour,
                    startMinute = schedStartMin,
                    endHour = schedEndHour,
                    endMinute = schedEndMin,
                    daysMask = schedDaysMask,
                )
                StatusPill(
                    text = if (currentlyInWindow) {
                        "داخل وقت القطع الآن (${FormatUtils.ltr("${ScheduleEvaluator.formatTime(schedStartHour, schedStartMin)}–${ScheduleEvaluator.formatTime(schedEndHour, schedEndMin)}")})"
                    } else {
                        "مجدول يومياً (${FormatUtils.ltr("${ScheduleEvaluator.formatTime(schedStartHour, schedStartMin)}–${ScheduleEvaluator.formatTime(schedEndHour, schedEndMin)}")})"
                    },
                    containerColor = if (currentlyInWindow) status.warnContainer else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (currentlyInWindow) status.warn else MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }

            // Cut / Restore internet button
            if (!device.isGateway && !device.isCurrentDevice) {
                OutlinedButton(
                    onClick = { onToggleBlock(!device.isBlocked) },
                    border = BorderStroke(
                        1.dp,
                        if (device.isBlocked) status.online else status.danger,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("sheet_block_button"),
                ) {
                    Icon(
                        imageVector = if (device.isBlocked) Icons.Outlined.CheckCircle else Icons.Outlined.Block,
                        contentDescription = null,
                        tint = if (device.isBlocked) status.online else status.danger,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(
                            if (device.isBlocked) R.string.action_restore_internet else R.string.action_cut_internet
                        ),
                        color = if (device.isBlocked) status.online else status.danger,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            // Primary Save + Cancel
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.8f)
                        .height(50.dp),
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = {
                        onSave(
                            customName,
                            category,
                            selectedDownKbps,
                            selectedUpKbps,
                            quotaText.toLongOrNull() ?: 0L,
                            autoCut,
                            schedEnabled,
                            schedLabel,
                            schedStartHour,
                            schedStartMin,
                            schedEndHour,
                            schedEndMin,
                            schedDaysMask,
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                        .testTag("save_device_rules_button"),
                ) {
                    Text(stringResource(R.string.action_save), style = MaterialTheme.typography.labelLarge)
                }
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun TimeStepperBox(
    label: String,
    hour: Int,
    minute: Int,
    onHourChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(onClick = { onHourChange(hour - 1) }) {
                    Icon(Icons.Outlined.Remove, contentDescription = "إنقاص ساعة", modifier = Modifier.size(18.dp))
                }
                Text(
                    text = FormatUtils.ltr(ScheduleEvaluator.formatTime(hour, minute)),
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                )
                IconButton(onClick = { onHourChange(hour + 1) }) {
                    Icon(Icons.Outlined.Add, contentDescription = "زيادة ساعة", modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

private fun nearestSpeedIndex(kbps: Long): Int {
    if (kbps <= 0L) return 0
    return SPEED_STEPS_KBPS.indices.minByOrNull { kotlin.math.abs(SPEED_STEPS_KBPS[it] - kbps) } ?: 0
}
