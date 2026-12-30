package com.example.ui.screens

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RouterConfig
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.ThemeMode
import com.example.util.SupportContact

@Composable
fun SettingsScreen(
    config: RouterConfig,
    hasLocationPermission: Boolean,
    onPollingChange: (Int) -> Unit,
    onAutoCutChange: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSupportPhoneChange: (String) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onClearLocalData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = LocalStatusColors.current
    var showConfirmClear by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column {
                Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.settings_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }


        item(key = "support") {
            val context = LocalContext.current
            var phoneInput by remember(config.supportPhone) { mutableStateOf(config.supportPhone) }
            var supportMessage by remember { mutableStateOf<String?>(null) }
            val notSetMsg = stringResource(R.string.support_not_set)
            val noAppMsg = stringResource(R.string.support_no_app)
            val savedMsg = stringResource(R.string.support_saved)

            fun openSupport(whatsApp: Boolean) {
                val digits = SupportContact.normalize(phoneInput)
                if (digits == null) {
                    supportMessage = notSetMsg
                    return
                }
                val intent = if (whatsApp) {
                    Intent(Intent.ACTION_VIEW, Uri.parse(SupportContact.whatsAppUrl(digits)))
                } else {
                    Intent(Intent.ACTION_DIAL, Uri.parse(SupportContact.dialUri(digits)))
                }
                try {
                    context.startActivity(intent)
                    supportMessage = null
                } catch (e: ActivityNotFoundException) {
                    supportMessage = noAppMsg
                }
            }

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
                    Text(stringResource(R.string.support_title), style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = phoneInput,
                        onValueChange = { phoneInput = it },
                        label = { Text(stringResource(R.string.support_phone_label)) },
                        placeholder = { Text("+20…") },
                        supportingText = { Text(stringResource(R.string.support_phone_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_phone_field"),
                    )
                    OutlinedButton(
                        onClick = {
                            onSupportPhoneChange(phoneInput)
                            supportMessage =
                                if (SupportContact.normalize(phoneInput) == null) notSetMsg else savedMsg
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("support_save_button"),
                    ) {
                        Text(stringResource(R.string.support_save))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = { openSupport(whatsApp = true) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("support_whatsapp_button"),
                        ) {
                            Icon(Icons.Outlined.ChatBubbleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.support_whatsapp))
                        }
                        Button(
                            onClick = { openSupport(whatsApp = false) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("support_call_button"),
                        ) {
                            Icon(Icons.Outlined.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.support_call))
                        }
                    }
                    supportMessage?.let { msg ->
                        Text(
                            msg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("support_message"),
                        )
                    }
                }
            }
        }

        item(key = "monitoring") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(stringResource(R.string.settings_polling_label), style = MaterialTheme.typography.titleMedium)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        val options = listOf(
                            0 to stringResource(R.string.polling_manual),
                            10 to stringResource(R.string.polling_10s),
                            30 to stringResource(R.string.polling_30s),
                            60 to stringResource(R.string.polling_60s),
                        )
                        options.forEach { (sec, label) ->
                            FilterChip(
                                selected = config.pollingSeconds == sec,
                                onClick = { onPollingChange(sec) },
                                label = { Text(label) },
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                stringResource(R.string.settings_autocut_master),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                            Text(
                                stringResource(R.string.settings_autocut_master_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = config.autoCutEnabled,
                            onCheckedChange = onAutoCutChange,
                            modifier = Modifier.testTag("master_autocut_switch"),
                        )
                    }
                }
            }
        }

        item(key = "theme") {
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
                    Text(stringResource(R.string.settings_theme_label), style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            ThemeMode.DARK to stringResource(R.string.theme_dark),
                            ThemeMode.LIGHT to stringResource(R.string.theme_light),
                            ThemeMode.SYSTEM to stringResource(R.string.theme_system),
                        ).forEach { (mode, label) ->
                            FilterChip(
                                selected = config.themeMode == mode,
                                onClick = { onThemeModeChange(mode) },
                                label = { Text(label) },
                                modifier = Modifier.testTag("theme_${mode.name.lowercase()}"),
                            )
                        }
                    }
                }
            }
        }

        item(key = "ssid_permission") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        Icons.Outlined.LocationOn,
                        contentDescription = null,
                        tint = if (hasLocationPermission) status.online else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_location_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.settings_location_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (hasLocationPermission) {
                        StatusPill(
                            text = stringResource(R.string.settings_location_granted),
                            containerColor = status.onlineContainer,
                            contentColor = status.online,
                        )
                    } else {
                        OutlinedButton(
                            onClick = onRequestLocationPermission,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("request_location_button"),
                        ) {
                            Text(stringResource(R.string.action_enable_location), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        item(key = "privacy") {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.settings_privacy_title), style = MaterialTheme.typography.titleSmall)
                        Text(
                            stringResource(R.string.settings_privacy_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        item(key = "clear_data") {
            OutlinedButton(
                onClick = { showConfirmClear = true },
                border = BorderStroke(1.dp, status.danger.copy(alpha = 0.6f)),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("clear_data_button"),
            ) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = status.danger, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_clear_devices), color = status.danger)
            }
        }
    }

    if (showConfirmClear) {
        AlertDialog(
            onDismissRequest = { showConfirmClear = false },
            title = { Text(stringResource(R.string.settings_reset_confirm_title)) },
            text = { Text(stringResource(R.string.settings_reset_confirm_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClear = false
                        onClearLocalData()
                    }
                ) {
                    Text(stringResource(R.string.action_delete), color = status.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClear = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}
