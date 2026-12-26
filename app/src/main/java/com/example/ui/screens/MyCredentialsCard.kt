package com.example.ui.screens

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.RouterConfig
import com.example.data.local.RouterType
import com.example.util.FormatUtils
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

@Composable
fun MyCredentialsCard(
    config: RouterConfig,
    detectedSsid: String?,
    revealedRouterPassword: String?,
    revealedWifiPassword: String?,
    isFetching: Boolean,
    onToggleRevealRouterPassword: () -> Unit,
    onToggleRevealWifiPassword: () -> Unit,
    onCopyRouterPassword: () -> Unit,
    onCopyWifiPassword: () -> Unit,
    onFetchFromRouter: () -> Unit,
    onSaveCredentials: (
        routerName: String,
        routerUsername: String,
        routerPasswordOrNull: String?,
        wifiSsid: String,
        wifiPasswordOrNull: String?,
    ) -> Unit,
    onNotify: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showEditDialog by remember { mutableStateOf(false) }
    var showWifiQr by remember { mutableStateOf(false) }
    val copiedMsg = stringResource(R.string.creds_copied_field)

    val effectiveWifiName = config.wifiSsid.ifBlank { detectedSsid.orEmpty() }
    val effectiveRouterName = config.routerName.ifBlank { config.gatewayIp }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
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
                    imageVector = Icons.Outlined.Wifi,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.creds_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.creds_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Router Name
            CredentialRow(
                label = stringResource(R.string.creds_router_name),
                value = effectiveRouterName.ifBlank { stringResource(R.string.creds_not_saved) },
                isPlaceholder = effectiveRouterName.isBlank(),
                isSecret = false,
                isRevealed = true,
                onToggleReveal = null,
                onCopy = if (effectiveRouterName.isNotBlank()) {
                    {
                        copyPlainOrSensitive(context, effectiveRouterName, sensitive = false)
                        onNotify(copiedMsg)
                    }
                } else null,
            )

            // Router Username
            CredentialRow(
                label = stringResource(R.string.creds_router_user),
                value = config.username.ifBlank { stringResource(R.string.creds_not_saved) },
                isPlaceholder = config.username.isBlank(),
                isSecret = false,
                isRevealed = true,
                onToggleReveal = null,
                onCopy = if (config.username.isNotBlank()) {
                    {
                        copyPlainOrSensitive(context, config.username, sensitive = false)
                        onNotify(copiedMsg)
                    }
                } else null,
            )

            // Router Admin Password
            CredentialRow(
                label = stringResource(R.string.creds_router_password),
                value = when {
                    !config.hasPassword -> stringResource(R.string.creds_not_saved)
                    revealedRouterPassword != null -> revealedRouterPassword.ifBlank { stringResource(R.string.creds_not_saved) }
                    else -> "••••••••••••"
                },
                isPlaceholder = !config.hasPassword,
                isSecret = true,
                isRevealed = revealedRouterPassword != null,
                onToggleReveal = if (config.hasPassword) onToggleRevealRouterPassword else null,
                onCopy = if (config.hasPassword) onCopyRouterPassword else null,
                revealTag = "reveal_router_password_button",
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

            // Wi-Fi SSID
            CredentialRow(
                label = stringResource(R.string.creds_wifi_name),
                value = effectiveWifiName.ifBlank { stringResource(R.string.creds_not_saved) },
                isPlaceholder = effectiveWifiName.isBlank(),
                isSecret = false,
                isRevealed = true,
                onToggleReveal = null,
                onCopy = if (effectiveWifiName.isNotBlank()) {
                    {
                        copyPlainOrSensitive(context, effectiveWifiName, sensitive = false)
                        onNotify(copiedMsg)
                    }
                } else null,
            )

            // Wi-Fi Password
            CredentialRow(
                label = stringResource(R.string.creds_wifi_password),
                value = when {
                    !config.hasWifiPassword -> stringResource(R.string.creds_not_saved)
                    revealedWifiPassword != null -> revealedWifiPassword.ifBlank { stringResource(R.string.creds_not_saved) }
                    else -> "••••••••••••"
                },
                isPlaceholder = !config.hasWifiPassword,
                isSecret = true,
                isRevealed = revealedWifiPassword != null,
                onToggleReveal = if (config.hasWifiPassword) onToggleRevealWifiPassword else null,
                onCopy = if (config.hasWifiPassword) onCopyWifiPassword else null,
                revealTag = "reveal_wifi_password_button",
            )

            if (effectiveWifiName.isNotBlank() && !revealedWifiPassword.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { showWifiQr = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("wifi_qr_button"),
                ) {
                    Text("مشاركة الواي فاي بـ QR", style = MaterialTheme.typography.labelMedium)
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        Icons.Outlined.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.creds_android_note),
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
                    onClick = { showEditDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("edit_credentials_button"),
                ) {
                    Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.creds_edit), style = MaterialTheme.typography.labelMedium)
                }
                if (config.routerType != RouterType.WEB_ONLY) {
                    OutlinedButton(
                        onClick = onFetchFromRouter,
                        enabled = !isFetching,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("fetch_credentials_button"),
                    ) {
                        if (isFetching) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.creds_fetch_from_router), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }


    if (showWifiQr && !revealedWifiPassword.isNullOrBlank()) {
        val qrBitmap = remember(effectiveWifiName, revealedWifiPassword) {
            runCatching {
                fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:")
                val payload = "WIFI:T:WPA;S:${esc(effectiveWifiName)};P:${esc(revealedWifiPassword)};;"
                val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 512, 512)
                Bitmap.createBitmap(512, 512, Bitmap.Config.RGB_565).apply {
                    for (x in 0 until 512) for (y in 0 until 512) {
                        setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
                    }
                }
            }.getOrNull()
        }
        AlertDialog(
            onDismissRequest = { showWifiQr = false },
            title = { Text(effectiveWifiName) },
            text = {
                if (qrBitmap != null) {
                    Image(bitmap = qrBitmap.asImageBitmap(), contentDescription = "Wi-Fi QR", modifier = Modifier.size(260.dp))
                } else {
                    Text("تعذّر توليد رمز QR")
                }
            },
            confirmButton = {
                TextButton(onClick = { showWifiQr = false }) { Text(stringResource(R.string.action_close)) }
            },
        )
    }

    if (showEditDialog) {
        var rName by remember { mutableStateOf(config.routerName) }
        var rUser by remember { mutableStateOf(config.username) }
        var rPass by remember { mutableStateOf("") }
        var wSsid by remember { mutableStateOf(effectiveWifiName) }
        var wPass by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showEditDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Outlined.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(stringResource(R.string.creds_title))
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    OutlinedTextField(
                        value = rName,
                        onValueChange = { rName = it },
                        label = { Text(stringResource(R.string.creds_router_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = rUser,
                        onValueChange = { rUser = it },
                        label = { Text(stringResource(R.string.creds_router_user)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = rPass,
                        onValueChange = { rPass = it },
                        label = { Text(stringResource(R.string.creds_router_password)) },
                        placeholder = { if (config.hasPassword) Text("اتركه فارغاً للإبقاء على الحالي") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = wSsid,
                        onValueChange = { wSsid = it },
                        label = { Text(stringResource(R.string.creds_wifi_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = wPass,
                        onValueChange = { wPass = it },
                        label = { Text(stringResource(R.string.creds_wifi_password)) },
                        placeholder = { if (config.hasWifiPassword) Text("اتركه فارغاً للإبقاء على الحالي") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onSaveCredentials(
                            rName,
                            rUser,
                            rPass.ifEmpty { null },
                            wSsid,
                            wPass.ifEmpty { null },
                        )
                        showEditDialog = false
                    }
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun CredentialRow(
    label: String,
    value: String,
    isPlaceholder: Boolean,
    isSecret: Boolean,
    isRevealed: Boolean,
    onToggleReveal: (() -> Unit)?,
    onCopy: (() -> Unit)?,
    revealTag: String = "",
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = if (isPlaceholder) value else FormatUtils.ltr(value),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = if (isSecret && isRevealed && !isPlaceholder) FontFamily.Monospace else FontFamily.Default,
                    ),
                    color = if (isPlaceholder) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
            if (onToggleReveal != null) {
                IconButton(
                    onClick = onToggleReveal,
                    modifier = if (revealTag.isNotBlank()) Modifier.testTag(revealTag) else Modifier,
                ) {
                    Icon(
                        imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = stringResource(R.string.cd_toggle_password),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (onCopy != null) {
                IconButton(onClick = onCopy) {
                    Icon(
                        imageVector = Icons.Outlined.ContentCopy,
                        contentDescription = stringResource(R.string.cd_copy_password),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

fun copyPlainOrSensitive(context: Context, text: String, sensitive: Boolean) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    val clip = ClipData.newPlainText(if (sensitive) "router_secret" else "router_info", text).apply {
        if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
    }
    clipboard.setPrimaryClip(clip)
}
