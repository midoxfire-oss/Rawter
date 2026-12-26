package com.example.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.DeviceEntity
import com.example.data.local.RouterConfig
import com.example.data.local.RouterType
import com.example.data.network.FindingSeverity
import com.example.data.network.HardeningItem
import com.example.data.network.PortCheckResult
import com.example.data.network.SecurityAuditor
import com.example.data.network.StrengthLevel
import com.example.ui.RouterUiState
import com.example.ui.theme.LocalStatusColors
import com.example.util.FormatUtils

@Composable
fun SecurityScreen(
    uiState: RouterUiState,
    config: RouterConfig,
    devices: List<DeviceEntity>,
    onRunAudit: () -> Unit,
    onHardenServices: () -> Unit,
    onBlockUntrusted: () -> Unit,
    onToggleHardening: (String) -> Unit,
    onOpenDevicesTab: () -> Unit,
    onOpenWebPanel: () -> Unit,
    onNotify: (String) -> Unit,
    onToggleRevealRouterPassword: () -> Unit,
    onToggleRevealWifiPassword: () -> Unit,
    onCopyRouterPassword: () -> Unit,
    onCopyWifiPassword: () -> Unit,
    onFetchCredentials: () -> Unit,
    onSaveCredentials: (
        routerName: String,
        routerUsername: String,
        routerPasswordOrNull: String?,
        wifiSsid: String,
        wifiPasswordOrNull: String?,
    ) -> Unit,
    onApplyFamilyDns: (primary: String, secondary: String, name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val status = LocalStatusColors.current

    val untrustedOnline = devices.count {
        it.isOnline && !it.isGateway && !it.isCurrentDevice && !it.isBlocked && it.customName.isBlank()
    }
    val score = SecurityAuditor.computeScore(
        completedChecklistIds = config.completedHardeningIds,
        report = uiState.securityReport,
        useHttpsInConfig = config.useHttps,
        untrustedOnlineCount = untrustedOnline,
    )
    val scoreColor = when {
        score >= 80 -> status.online
        score >= 50 -> status.warn
        else -> status.danger
    }
    val scoreLabel = when {
        score >= 80 -> stringResource(R.string.security_score_excellent)
        score >= 50 -> stringResource(R.string.security_score_good)
        else -> stringResource(R.string.security_score_needs_work)
    }

    var pwLength by remember { mutableFloatStateOf(18f) }
    var useUpper by remember { mutableStateOf(true) }
    var useLower by remember { mutableStateOf(true) }
    var useDigits by remember { mutableStateOf(true) }
    var useSymbols by remember { mutableStateOf(true) }
    var generatedPassword by remember {
        mutableStateOf(SecurityAuditor.generateStrongPassword(18))
    }
    var customCheckPw by remember { mutableStateOf("") }

    val pwCopiedMsg = stringResource(R.string.security_pw_copied)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column {
                Text(stringResource(R.string.security_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.security_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Security Score Gauge Card
        item(key = "score_card") {
            SecurityScoreCard(
                score = score,
                scoreLabel = scoreLabel,
                scoreColor = scoreColor,
                gatewayIp = config.gatewayIp.ifBlank { uiState.networkInfo.gatewayIp }.ifBlank { "—" },
                isAuditing = uiState.isAuditingSecurity,
                onRunAudit = onRunAudit,
                onOpenWebPanel = onOpenWebPanel,
            )
        }

        // My Network & Router Credentials Vault Card
        item(key = "my_credentials") {
            MyCredentialsCard(
                config = config,
                detectedSsid = uiState.networkInfo.ssid,
                revealedRouterPassword = uiState.revealedRouterPassword,
                revealedWifiPassword = uiState.revealedWifiPassword,
                isFetching = uiState.isFetchingCredentials,
                onToggleRevealRouterPassword = onToggleRevealRouterPassword,
                onToggleRevealWifiPassword = onToggleRevealWifiPassword,
                onCopyRouterPassword = onCopyRouterPassword,
                onCopyWifiPassword = onCopyWifiPassword,
                onFetchFromRouter = onFetchCredentials,
                onSaveCredentials = onSaveCredentials,
                onNotify = onNotify,
            )
        }

        // Parental Control & Family DNS Protection Card
        item(key = "parental_dns") {
            ParentalDnsCard(
                routerType = config.routerType,
                scheduledDevicesCount = devices.count { it.scheduleEnabled },
                onApplyDns = onApplyFamilyDns,
                onOpenWebPanel = onOpenWebPanel,
                onOpenDevicesTab = onOpenDevicesTab,
                onNotify = onNotify,
            )
        }

        // Untrusted / Unnamed Devices Alert
        item(key = "untrusted_alert") {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (untrustedOnline > 0) status.warnContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surface,
                ),
                border = BorderStroke(
                    1.dp,
                    if (untrustedOnline > 0) status.warn.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = if (untrustedOnline > 0) Icons.Outlined.WarningAmber else Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (untrustedOnline > 0) status.warn else status.online,
                            modifier = Modifier.size(24.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.security_untrusted_title), style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (untrustedOnline > 0) {
                                    stringResource(R.string.security_untrusted_count, untrustedOnline)
                                } else {
                                    stringResource(R.string.security_untrusted_none)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onOpenDevicesTab,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("security_review_devices_button"),
                        ) {
                            Icon(Icons.Outlined.Devices, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.security_review_devices), style = MaterialTheme.typography.labelMedium)
                        }
                        if (untrustedOnline > 0) {
                            Button(
                                onClick = onBlockUntrusted,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = status.danger,
                                    contentColor = Color.White,
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("security_block_untrusted_button"),
                            ) {
                                Icon(Icons.Outlined.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("قطع غير المسمّاة", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        // Port Audit Results Card
        item(key = "port_audit") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.security_ports_title), style = MaterialTheme.typography.titleMedium)
                        if (config.routerType == RouterType.MIKROTIK_REST) {
                            OutlinedButton(
                                onClick = onHardenServices,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("harden_services_button"),
                            ) {
                                Text("تعطيل Telnet/FTP", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    val report = uiState.securityReport
                    if (report == null) {
                        Text(
                            text = stringResource(R.string.security_ports_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        if (report.openRiskyCount == 0) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = status.onlineContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = stringResource(R.string.security_ports_clean),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = status.online,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }
                        report.portResults.forEach { res ->
                            PortResultRow(result = res)
                        }
                    }
                }
            }
        }

        // Strong Password Generator Card (defensive — for the user's own router)
        item(key = "password_generator") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Key,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Column {
                            Text(stringResource(R.string.security_pw_gen_title), style = MaterialTheme.typography.titleMedium)
                            Text(
                                stringResource(R.string.security_pw_gen_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    // Generated password box
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = FormatUtils.ltr(generatedPassword),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = {
                                    generatedPassword = SecurityAuditor.generateStrongPassword(
                                        length = pwLength.toInt(),
                                        includeUpper = useUpper,
                                        includeLower = useLower,
                                        includeDigits = useDigits,
                                        includeSymbols = useSymbols,
                                    )
                                },
                                modifier = Modifier.testTag("generate_password_button"),
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_refresh_password))
                            }
                            IconButton(
                                onClick = {
                                    copySensitive(context, generatedPassword)
                                    onNotify(pwCopiedMsg)
                                },
                                modifier = Modifier.testTag("copy_password_button"),
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = stringResource(R.string.cd_copy_password))
                            }
                        }
                    }

                    // Strength bar
                    val evalTarget = customCheckPw.ifEmpty { generatedPassword }
                    val strength = SecurityAuditor.evaluatePasswordStrength(evalTarget)
                    val (strengthColor, strengthText, progress) = when (strength.level) {
                        StrengthLevel.WEAK -> Triple(status.danger, stringResource(R.string.security_pw_strength_weak), 0.25f)
                        StrengthLevel.MEDIUM -> Triple(status.warn, stringResource(R.string.security_pw_strength_medium), 0.5f)
                        StrengthLevel.STRONG -> Triple(MaterialTheme.colorScheme.primary, stringResource(R.string.security_pw_strength_strong), 0.78f)
                        StrengthLevel.VERY_STRONG -> Triple(status.online, stringResource(R.string.security_pw_strength_very_strong), 1f)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.security_pw_entropy, strength.entropyBits),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = strengthText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = strengthColor,
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            color = strengthColor,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant,
                            strokeCap = StrokeCap.Round,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                        )
                    }

                    Text(
                        text = stringResource(R.string.security_pw_length, pwLength.toInt()),
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Slider(
                        value = pwLength,
                        onValueChange = {
                            pwLength = it
                            generatedPassword = SecurityAuditor.generateStrongPassword(
                                length = it.toInt(),
                                includeUpper = useUpper,
                                includeLower = useLower,
                                includeDigits = useDigits,
                                includeSymbols = useSymbols,
                            )
                        },
                        valueRange = 12f..32f,
                        steps = 19,
                    )

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = useUpper,
                            onClick = { useUpper = !useUpper },
                            label = { Text(stringResource(R.string.security_pw_upper)) },
                        )
                        FilterChip(
                            selected = useLower,
                            onClick = { useLower = !useLower },
                            label = { Text(stringResource(R.string.security_pw_lower)) },
                        )
                        FilterChip(
                            selected = useDigits,
                            onClick = { useDigits = !useDigits },
                            label = { Text(stringResource(R.string.security_pw_digits)) },
                        )
                        FilterChip(
                            selected = useSymbols,
                            onClick = { useSymbols = !useSymbols },
                            label = { Text(stringResource(R.string.security_pw_symbols)) },
                        )
                    }

                    OutlinedTextField(
                        value = customCheckPw,
                        onValueChange = { customCheckPw = it },
                        label = { Text(stringResource(R.string.security_pw_check_label)) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("password_strength_input"),
                    )
                }
            }
        }

        // Hardening Checklist header
        item(key = "checklist_header") {
            val doneCount = config.completedHardeningIds.size
            val totalCount = SecurityAuditor.hardeningChecklist.size
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.security_checklist_title, doneCount, totalCount),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = stringResource(R.string.security_checklist_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        items(SecurityAuditor.hardeningChecklist, key = { it.id }) { item ->
            val checked = item.id in config.completedHardeningIds
            HardeningRow(
                item = item,
                checked = checked,
                onToggle = { onToggleHardening(item.id) },
            )
        }
    }
}

@Composable
private fun SecurityScoreCard(
    score: Int,
    scoreLabel: String,
    scoreColor: Color,
    gatewayIp: String,
    isAuditing: Boolean,
    onRunAudit: () -> Unit,
    onOpenWebPanel: () -> Unit,
) {
    val sweep by animateFloatAsState(targetValue = (score / 100f) * 360f, label = "security_score_sweep")

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, scoreColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier.size(96.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val trackColor = MaterialTheme.colorScheme.surfaceVariant
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val stroke = 10.dp.toPx()
                        val arcSize = Size(size.width - stroke, size.height - stroke)
                        val offset = Offset(stroke / 2f, stroke / 2f)
                        drawArc(
                            color = trackColor,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = offset,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                        drawArc(
                            color = scoreColor,
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = offset,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round),
                        )
                    }
                    Text(
                        text = "$score%",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = scoreColor,
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.security_score_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = scoreLabel,
                        style = MaterialTheme.typography.headlineSmall,
                        color = scoreColor,
                    )
                    Text(
                        text = "البوابة: ${FormatUtils.ltr(gatewayIp)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onRunAudit,
                    enabled = !isAuditing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("run_security_audit_button"),
                ) {
                    if (isAuditing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(Icons.Outlined.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(
                            if (isAuditing) R.string.security_scanning_ports else R.string.security_scan_ports
                        ),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                OutlinedButton(
                    onClick = onOpenWebPanel,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("security_open_panel_button"),
                ) {
                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("لوحة الراوتر", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun PortResultRow(result: PortCheckResult) {
    val status = LocalStatusColors.current
    val tint = when {
        !result.isOpen -> status.online
        result.severity == FindingSeverity.HIGH -> status.danger
        result.severity == FindingSeverity.MEDIUM -> status.warn
        result.severity == FindingSeverity.LOW -> MaterialTheme.colorScheme.primary
        else -> status.online
    }
    val pillText = if (result.isOpen) "مفتوح" else "مغلق"

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = tint.copy(alpha = 0.08f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = if (result.isOpen && (result.severity == FindingSeverity.HIGH || result.severity == FindingSeverity.MEDIUM)) {
                    Icons.Outlined.WarningAmber
                } else {
                    Icons.Outlined.CheckCircle
                },
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(18.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = FormatUtils.ltr("${result.serviceName} (${result.port})"),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    StatusPill(
                        text = pillText,
                        containerColor = tint.copy(alpha = 0.2f),
                        contentColor = tint,
                    )
                }
                Text(
                    text = result.recommendation,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun HardeningRow(
    item: HardeningItem,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val status = LocalStatusColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (checked) status.onlineContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (checked) status.online.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .testTag("hardening_${item.id}"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = { onToggle() })
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private fun copySensitive(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText("router_password", text).apply {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
    }
    clipboard.setPrimaryClip(clip)
}
