package com.example.ui.screens

import android.annotation.SuppressLint
import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LinkOff
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PowerSettingsNew
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.data.local.RouterConfig
import com.example.data.local.RouterType
import com.example.data.network.LegacyRouterProxy
import com.example.data.network.NetworkTools
import com.example.data.network.RouterProbe
import com.example.ui.RouterUiState
import com.example.ui.theme.LocalStatusColors
import com.example.util.FormatUtils

@Composable
fun RouterScreen(
    uiState: RouterUiState,
    config: RouterConfig,
    onProbe: (gatewayIp: String, port: Int, useHttps: Boolean) -> Unit,
    onConnect: (
        gatewayIp: String,
        port: Int,
        useHttps: Boolean,
        routerType: RouterType,
        username: String,
        passwordOrNull: String?,
    ) -> Unit,
    onDisconnect: () -> Unit,
    onOpenWebPanel: (gatewayIp: String) -> Unit,
    onRebootRouter: () -> Unit,
    onHardenServices: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val status = LocalStatusColors.current
    var showRebootConfirm by remember { mutableStateOf(false) }

    var gatewayIp by remember(config.gatewayIp, uiState.networkInfo.gatewayIp) {
        mutableStateOf(config.gatewayIp.ifBlank { uiState.networkInfo.gatewayIp.ifBlank { "192.168.1.1" } })
    }
    var portText by remember(config.port) { mutableStateOf(config.port.toString()) }
    var useHttps by remember(config.useHttps) { mutableStateOf(config.useHttps) }
    var selectedType by remember(config.routerType) { mutableStateOf(config.routerType) }
    var username by remember(config.username) { mutableStateOf(config.username.ifBlank { "admin" }) }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    val parsedPort = portText.toIntOrNull()?.coerceIn(1, 65535) ?: if (useHttps) 443 else 80

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Column {
                Text(stringResource(R.string.router_title), style = MaterialTheme.typography.headlineSmall)
                Text(
                    stringResource(R.string.router_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item(key = "quick_controls") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text("التحكم السريع بالراوتر من داخل التطبيق", style = MaterialTheme.typography.titleMedium)
                    Button(
                        onClick = { onOpenWebPanel(gatewayIp) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("quick_open_web_panel_button"),
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_open_web_panel))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedButton(
                            onClick = { showRebootConfirm = true },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("reboot_router_button"),
                        ) {
                            Icon(Icons.Outlined.PowerSettingsNew, contentDescription = null, tint = status.danger, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("إعادة تشغيل", color = status.danger, style = MaterialTheme.typography.labelMedium)
                        }
                        if (config.routerType == RouterType.MIKROTIK_REST) {
                            OutlinedButton(
                                onClick = onHardenServices,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("router_harden_button"),
                            ) {
                                Icon(Icons.Outlined.Shield, contentDescription = null, tint = status.online, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("إغلاق Telnet/FTP", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }

        item(key = "form_card") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = gatewayIp,
                            onValueChange = { gatewayIp = it.trim() },
                            label = { Text(stringResource(R.string.router_gateway_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier
                                .weight(1.8f)
                                .testTag("router_gateway_input"),
                        )
                        OutlinedTextField(
                            value = portText,
                            onValueChange = { portText = it.filter { ch -> ch.isDigit() }.take(5) },
                            label = { Text(stringResource(R.string.router_port_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("router_port_input"),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(stringResource(R.string.router_https_label), style = MaterialTheme.typography.bodyLarge)
                        Switch(
                            checked = useHttps,
                            onCheckedChange = {
                                useHttps = it
                                if (portText == "80" && it) portText = "443"
                                else if (portText == "443" && !it) portText = "80"
                            },
                            modifier = Modifier.testTag("router_https_switch"),
                        )
                    }

                    if (!useHttps) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = status.warnContainer.copy(alpha = 0.65f),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Outlined.Info, contentDescription = null, tint = status.warn, modifier = Modifier.size(18.dp))
                                Text(
                                    stringResource(R.string.router_http_warning),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                    }

                    // Probe button + result
                    OutlinedButton(
                        onClick = { onProbe(gatewayIp, parsedPort, useHttps) },
                        enabled = !uiState.isProbingRouter,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("probe_router_button"),
                    ) {
                        if (uiState.isProbingRouter) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_detect_router))
                    }

                    AnimatedVisibility(visible = uiState.probeResult != null) {
                        uiState.probeResult?.let { probe ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (probe.reachable) status.onlineContainer else status.dangerContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (probe.reachable) selectedType = probe.suggestedType
                                    },
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = if (probe.reachable) Icons.Outlined.CheckCircle else Icons.Outlined.ErrorOutline,
                                            contentDescription = null,
                                            tint = if (probe.reachable) status.online else status.danger,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Text(probe.detectedLabel, style = MaterialTheme.typography.labelLarge)
                                    }
                                    Text(probe.details, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }

                    Text(
                        text = stringResource(R.string.router_type_label),
                        style = MaterialTheme.typography.labelLarge,
                    )

                    val types = listOf(
                        RouterType.MIKROTIK_REST to stringResource(R.string.router_type_mikrotik),
                        RouterType.OPENWRT_UBUS to stringResource(R.string.router_type_openwrt),
                        RouterType.WEB_ONLY to stringResource(R.string.router_type_web),
                    )
                    types.forEach { (type, label) ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selectedType == type) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (selectedType == type) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedType = type }
                                .testTag("router_type_${type.name.lowercase()}"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(
                                    selected = selectedType == type,
                                    onClick = { selectedType = type },
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = selectedType != RouterType.WEB_ONLY) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = username,
                                onValueChange = { username = it },
                                label = { Text(stringResource(R.string.router_user_label)) },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("router_username_input"),
                            )
                            OutlinedTextField(
                                value = password,
                                onValueChange = { password = it },
                                label = { Text(stringResource(R.string.router_password_label)) },
                                placeholder = {
                                    if (config.hasPassword) Text(stringResource(R.string.router_password_saved))
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                trailingIcon = {
                                    IconButton(onClick = { showPassword = !showPassword }) {
                                        Icon(
                                            imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                            contentDescription = stringResource(R.string.cd_toggle_password),
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("router_password_input"),
                            )
                        }
                    }

                    AnimatedVisibility(visible = uiState.connectionMessage != null) {
                        uiState.connectionMessage?.let { msg ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (uiState.connectionIsError) status.dangerContainer else status.onlineContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (uiState.connectionIsError) status.danger else status.online,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = {
                                onConnect(
                                    gatewayIp,
                                    parsedPort,
                                    useHttps,
                                    selectedType,
                                    username,
                                    password.ifEmpty { if (config.hasPassword) null else "" },
                                )
                            },
                            enabled = !uiState.isTestingConnection,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("connect_router_button"),
                        ) {
                            if (uiState.isTestingConnection) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Outlined.Router, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_connect))
                        }

                        if (config.routerType != RouterType.WEB_ONLY) {
                            OutlinedButton(
                                onClick = onDisconnect,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("disconnect_router_button"),
                            ) {
                                Icon(Icons.Outlined.LinkOff, contentDescription = stringResource(R.string.action_disconnect))
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { onOpenWebPanel(gatewayIp) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_web_panel_button"),
                    ) {
                        Icon(Icons.Outlined.OpenInBrowser, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.action_open_web_panel))
                    }
                }
            }
        }

        item(key = "compat_guide") {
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
                    Text(
                        stringResource(R.string.router_compat_title),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    CompatBullet(stringResource(R.string.router_compat_mikrotik), status.online)
                    CompatBullet(stringResource(R.string.router_compat_openwrt), MaterialTheme.colorScheme.primary)
                    CompatBullet(stringResource(R.string.router_compat_isp), status.warn)
                }
            }
        }
    }

    if (showRebootConfirm) {
        AlertDialog(
            onDismissRequest = { showRebootConfirm = false },
            title = { Text("إعادة تشغيل الراوتر؟") },
            text = { Text("سينقطع الإنترنت عن جميع الأجهزة مؤقتاً لمدة دقيقة إلى دقيقتين حتى يكتمل تشغيل الراوتر.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRebootConfirm = false
                        if (config.routerType == RouterType.WEB_ONLY) {
                            onOpenWebPanel(gatewayIp)
                        } else {
                            onRebootRouter()
                        }
                    }
                ) {
                    Text(
                        if (config.routerType == RouterType.WEB_ONLY) "فتح لوحة الراوتر" else "إعادة التشغيل الآن",
                        color = status.danger,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showRebootConfirm = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun CompatBullet(text: String, accent: androidx.compose.ui.graphics.Color) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.1f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(12.dp),
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RouterWebViewScreen(
    url: String,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    val allowedHost = remember(url) {
        runCatching { android.net.Uri.parse(url).host.orEmpty() }.getOrDefault("")
    }
    // Set by the WebView factory; lets the top bar start legacy mode manually
    // and lets disposal stop the proxy.
    val legacyHolder = remember {
        object {
            var start: (() -> Unit)? = null
            var stop: (() -> Unit)? = null
        }
    }

    BackHandler {
        val wv = webViewRef
        if (wv != null && wv.canGoBack()) wv.goBack() else onClose()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("close_webview_button")) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = stringResource(R.string.cd_back),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.webview_title), style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = FormatUtils.ltr(url),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { legacyHolder.start?.invoke() }) {
                    Text("توافق قديم")
                }
                IconButton(onClick = { webViewRef?.reload() }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(R.string.cd_reload_page))
                }
            }
        }

        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    // The panel is plain HTTP on the LAN (cleartext allowed in
                    // the manifest); its own subresources must load too.
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    val panelClient = object : WebViewClient() {
                        // Routers that force http -> https with legacy TLS make
                        // WebView fail with ERR_SSL_VERSION_OR_CIPHER_MISMATCH.
                        // Keep the panel on HTTP: rewrite https navigations to
                        // the router back to http, with a loop guard in case
                        // the router truly refuses to serve HTTP at all.
                        private val downgradeTimes = mutableListOf<Long>()
                        private var httpsFallbackTried = false
                        private var httpsWorks = false
                        private var legacyProxy: LegacyRouterProxy? = null
                        private var legacyStarted = false

                        private fun isSafeHost(host: String): Boolean =
                            host.equals(allowedHost, ignoreCase = true) ||
                                host == "127.0.0.1" ||
                                RouterProbe.isPrivateLanHost(host)

                        // Last resort when the router forces legacy HTTPS and
                        // serves no HTTP at all: proxy the panel through a
                        // loopback server whose TLS client still speaks the
                        // old protocols/ciphers WebView refuses. No router
                        // setting needs changing.
                        fun startLegacyMode(view: WebView) {
                            if (legacyStarted) {
                                legacyProxy?.let { view.loadUrl(it.start()) }
                                return
                            }
                            legacyStarted = true
                            view.loadDataWithBaseURL(
                                null,
                                "<html dir=\"rtl\" lang=\"ar\"><body style=\"font-family:sans-serif;padding:24px\">" +
                                    "<h3>جاري فتح لوحة الراوتر بوضع التوافق القديم…</h3>" +
                                    "<p>التطبيق بيتصل بالراوتر بتشفير قديم متوافق، من غير ما تغيّر أي إعدادات في الراوتر.</p></body></html>",
                                "text/html",
                                "utf-8",
                                null,
                            )
                            Thread {
                                val proxy = LegacyRouterProxy(allowedHost)
                                legacyProxy = proxy
                                val proxyUrl = runCatching { proxy.start() }.getOrNull()
                                view.post {
                                    if (proxyUrl != null) view.loadUrl(proxyUrl)
                                }
                            }.apply { isDaemon = true }.start()
                        }

                        fun stopLegacyMode() {
                            runCatching { legacyProxy?.stop() }
                            legacyProxy = null
                            legacyStarted = false
                        }

                        private fun downgradeToHttp(view: WebView, httpsUrl: String): Boolean {
                            val httpUrl = NetworkTools.downgradeHttpsToHttp(httpsUrl) ?: return false
                            val now = System.currentTimeMillis()
                            downgradeTimes.removeAll { now - it > 15_000 }
                            downgradeTimes.add(now)
                            if (downgradeTimes.size > 3) {
                                // Router forces legacy HTTPS and serves no
                                // HTTP: switch to the in-app legacy proxy
                                // instead of asking the user to change
                                // router settings they may not even find.
                                startLegacyMode(view)
                                return true
                            }
                            view.loadUrl(httpUrl)
                            return true
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?,
                        ): Boolean {
                            val reqUri = request?.url ?: return true
                            val scheme = reqUri.scheme?.lowercase()
                            val host = reqUri.host.orEmpty()
                            if (!isSafeHost(host)) return true
                            if (legacyStarted && view != null &&
                                host.equals(allowedHost, ignoreCase = true)
                            ) {
                                // Absolute router link escaped rewriting;
                                // send it through the legacy proxy instead.
                                val path = reqUri.encodedPath.orEmpty().ifBlank { "/" } +
                                    (reqUri.encodedQuery?.let { "?$it" } ?: "")
                                legacyProxy?.let { view.loadUrl(it.urlFor(path)) }
                                return true
                            }
                            if (scheme == "https" && view != null && !httpsWorks) {
                                return downgradeToHttp(view, reqUri.toString())
                            }
                            // Allow HTTP always; HTTPS only once it has proven
                            // to load (modern router with HTTP disabled).
                            return !(scheme == "http" || (scheme == "https" && httpsWorks))
                        }

                        override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                            super.onPageFinished(view, finishedUrl)
                            if (finishedUrl?.startsWith("https://", ignoreCase = true) == true) {
                                httpsWorks = true
                            }
                        }

                        override fun onReceivedError(
                            view: WebView?,
                            request: WebResourceRequest?,
                            error: WebResourceError?,
                        ) {
                            super.onReceivedError(view, request, error)
                            if (view == null || request?.isForMainFrame != true) return
                            val reqUrl = request.url?.toString().orEmpty()
                            val host = request.url?.host.orEmpty()
                            if (!isSafeHost(host)) return
                            when {
                                // Server-side redirect to legacy https is not
                                // seen by shouldOverrideUrlLoading; the TLS
                                // handshake failure lands here instead.
                                reqUrl.startsWith("https://", ignoreCase = true) &&
                                    error?.errorCode == ERROR_FAILED_SSL_HANDSHAKE ->
                                    downgradeToHttp(view, reqUrl)
                                // HTTP panel not answering at all: try https
                                // once (modern routers with HTTP disabled).
                                reqUrl.startsWith("http://", ignoreCase = true) &&
                                    !httpsFallbackTried &&
                                    (error?.errorCode == ERROR_CONNECT ||
                                        error?.errorCode == ERROR_TIMEOUT ||
                                        error?.errorCode == ERROR_HOST_LOOKUP) -> {
                                    httpsFallbackTried = true
                                    NetworkTools.upgradeHttpToHttps(reqUrl)?.let { view.loadUrl(it) }
                                }
                            }
                        }

                        override fun onReceivedSslError(
                            view: WebView?,
                            handler: SslErrorHandler?,
                            error: SslError?,
                        ) {
                            // Router panels use self-signed certificates; the
                            // user explicitly opened this private-LAN panel.
                            val host = runCatching {
                                android.net.Uri.parse(error?.url.orEmpty()).host.orEmpty()
                            }.getOrDefault("")
                            if (isSafeHost(host)) handler?.proceed() else handler?.cancel()
                        }
                    }
                    webViewClient = panelClient
                    legacyHolder.start = { panelClient.startLegacyMode(this) }
                    legacyHolder.stop = { panelClient.stopLegacyMode() }
                    loadUrl(url)
                    webViewRef = this
                }
            },
            onRelease = { wv ->
                legacyHolder.stop?.invoke()
                wv.stopLoading()
                wv.destroy()
            },
        )
    }
}
