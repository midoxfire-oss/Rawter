package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.FamilyRestroom
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RouterType
import com.example.data.network.ParentalDnsPresets
import com.example.ui.theme.LocalStatusColors
import com.example.util.FormatUtils

@Composable
fun ParentalDnsCard(
    routerType: RouterType,
    scheduledDevicesCount: Int,
    onApplyDns: (primary: String, secondary: String, name: String) -> Unit,
    onOpenWebPanel: () -> Unit,
    onOpenDevicesTab: () -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val status = LocalStatusColors.current
    var selectedId by remember { mutableStateOf(ParentalDnsPresets.all.first().id) }
    val selected = ParentalDnsPresets.byId(selectedId)
    val copiedMsg = stringResource(R.string.creds_copied_field)

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, status.online.copy(alpha = 0.4f)),
        modifier = modifier.fillMaxWidth(),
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
                    imageVector = Icons.Outlined.FamilyRestroom,
                    contentDescription = null,
                    tint = status.online,
                    modifier = Modifier.size(24.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "الحماية الأبوية وحظر المواقع الإباحية",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "اضبط DNS العائلي على الراوتر لحماية جميع أجهزة البيت تلقائياً",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            ParentalDnsPresets.all.forEach { preset ->
                val isSelected = preset.id == selectedId
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) status.onlineContainer.copy(alpha = 0.4f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                    border = BorderStroke(
                        1.dp,
                        if (isSelected) status.online else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedId = preset.id }
                        .testTag("dns_preset_${preset.id}"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = { selectedId = preset.id },
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.name, style = MaterialTheme.typography.titleSmall)
                            Text(
                                preset.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = FormatUtils.ltr("${preset.primaryDns}  •  ${preset.secondaryDns}"),
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = status.online,
                            )
                        }
                    }
                }
            }

            // Quick copy primary & secondary DNS chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DNS أساسي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FormatUtils.ltr(selected.primaryDns), style = MaterialTheme.typography.labelLarge)
                        }
                        IconButton(onClick = {
                            copyPlainOrSensitive(context, selected.primaryDns, sensitive = false)
                            onNotify(copiedMsg)
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ DNS الأساسي", modifier = Modifier.size(18.dp))
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.weight(1f),
                ) {
                    Row(
                        modifier = Modifier.padding(start = 10.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DNS ثانوي", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(FormatUtils.ltr(selected.secondaryDns), style = MaterialTheme.typography.labelLarge)
                        }
                        IconButton(onClick = {
                            copyPlainOrSensitive(context, selected.secondaryDns, sensitive = false)
                            onNotify(copiedMsg)
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "نسخ DNS الثانوي", modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            if (routerType == RouterType.WEB_ONLY) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "لتفعيل الفلتر على راوترات WE / Huawei / ZTE / TP-Link: انسخ العناوين أعلاه ثم افتح لوحة الراوتر ← إعدادات الإنترنت أو DHCP ← ضعها في خانة Primary وSecondary DNS ← احفظ وأعد تشغيل الراوتر.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = {
                        if (routerType == RouterType.WEB_ONLY) {
                            copyPlainOrSensitive(context, selected.primaryDns, sensitive = false)
                            onNotify("تم نسخ ${selected.primaryDns} — افتح إعدادات DNS في لوحة الراوتر")
                            onOpenWebPanel()
                        } else {
                            onApplyDns(selected.primaryDns, selected.secondaryDns, selected.name)
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("apply_family_dns_button"),
                ) {
                    Icon(
                        imageVector = if (routerType == RouterType.WEB_ONLY) Icons.Outlined.OpenInBrowser else Icons.Outlined.FamilyRestroom,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (routerType == RouterType.WEB_ONLY) "نسخ وفتح الراوتر" else "تطبيق على الراوتر",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
                OutlinedButton(
                    onClick = onOpenDevicesTab,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(0.9f)
                        .height(48.dp)
                        .testTag("open_schedules_button"),
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (scheduledDevicesCount > 0) "جدولة ($scheduledDevicesCount)" else "الجدولة",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}
