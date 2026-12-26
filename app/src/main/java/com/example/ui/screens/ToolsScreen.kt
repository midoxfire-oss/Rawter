package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.WifiManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.network.NetworkTools
import kotlinx.coroutines.launch

@Composable
fun ToolsScreen(modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var host by remember { mutableStateOf("192.168.1.1") }
    var mac by remember { mutableStateOf("") }
    var subnetInput by remember { mutableStateOf("192.168.1.0/24") }
    var result by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun run(block: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            result = try { block() } catch (e: Exception) { "خطأ: ${e.message}" }
            busy = false
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("tools_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
                Text("أدوات الشبكة", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "فحص وأدوات تشخيص تعمل فعلياً من هاتفك على شبكتك",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item {
            ToolCard(title = "فحص عنوان / نطاق") {
                OutlinedTextField(host, { host = it }, label = { Text("IP أو اسم نطاق") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { run { NetworkTools.ping(host) } }, modifier = Modifier.weight(1f)) { Text("Ping") }
                    Button(onClick = { run { NetworkTools.dnsLookup(host) } }, modifier = Modifier.weight(1f)) { Text("بحث DNS") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { run { NetworkTools.portCheck(host, listOf(80, 443, 53, 22, 23, 8080, 8291, 8728)) } }, modifier = Modifier.weight(1f)) { Text("فحص منافذ") }
                    OutlinedButton(onClick = { run { NetworkTools.dnsBenchmark(host) } }, modifier = Modifier.weight(1f)) { Text("أسرع DNS") }
                }
                OutlinedButton(onClick = { run { NetworkTools.publicIp() } }, modifier = Modifier.fillMaxWidth()) { Text("عنواني العام على الإنترنت") }
            }
        }
        item {
            ToolCard(title = "إيقاظ جهاز Wake-on-LAN + شركة الجهاز") {
                OutlinedTextField(mac, { mac = it }, label = { Text("MAC الجهاز AA:BB:CC:DD:EE:FF") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { run { NetworkTools.wakeOnLan(mac) } }, modifier = Modifier.weight(1f)) { Text("إيقاظ") }
                    OutlinedButton(onClick = { result = NetworkTools.macVendor(mac) }, modifier = Modifier.weight(1f)) { Text("الشركة المصنّعة") }
                }
            }
        }
        item {
            ToolCard(title = "حاسبة الشبكة الفرعية") {
                OutlinedTextField(subnetInput, { subnetInput = it }, label = { Text("IP/CIDR مثال 192.168.1.0/24") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Button(
                    onClick = {
                        val parts = subnetInput.trim().split('/')
                        val info = if (parts.size == 2) NetworkTools.subnet(parts[0], parts[1].toIntOrNull() ?: -1) else null
                        result = if (info == null) "صيغة غير صحيحة" else
                            "الشبكة: ${info.network}\nالقناع: ${info.netmask}\nأول جهاز: ${info.firstHost}\nآخر جهاز: ${info.lastHost}\nالبث: ${info.broadcast}\nعدد الأجهزة المتاحة: ${info.usableHosts}"
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("احسب") }
            }
        }
        item {
            ToolCard(title = "محلل قنوات الواي فاي") {
                Text(
                    "يعرض الشبكات القريبة وقنواتها وقوة إشارتها، ويرشح أقل قناة 2.4GHz ازدحاماً. يحتاج إذن الموقع من الإعدادات.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(onClick = { run { wifiChannelReport(context) } }, modifier = Modifier.fillMaxWidth()) { Text("تحليل القنوات") }
            }
        }
        if (busy || result.isNotBlank()) {
            item {
                ToolCard(title = "النتيجة") {
                    if (busy) CircularProgressIndicator(modifier = Modifier.height(28.dp))
                    if (result.isNotBlank()) Text(result, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun ToolCard(title: String, content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

private fun wifiChannelReport(context: Context): String {
    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    if (!granted) return "فعّل إذن الموقع من تبويب الإعدادات أولاً لقراءة شبكات الواي فاي القريبة"
    val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        ?: return "خدمة الواي فاي غير متاحة"
    @Suppress("DEPRECATION")
    wifi.startScan()
    @Suppress("DEPRECATION")
    val results = wifi.scanResults.orEmpty().sortedByDescending { it.level }
    if (results.isEmpty()) return "لا شبكات ظاهرة الآن — جرّب بعد ثوانٍ (أندرويد يحدّ عدد مرات الفحص)"
    val channels24 = results.filter { it.frequency in 2400..2500 }.map { NetworkTools.channelFromFrequency(it.frequency) }
    val recommended = NetworkTools.recommend24Channel(channels24)
    return buildString {
        append("أقل قناة 2.4GHz ازدحاماً: $recommended\n\n")
        results.take(25).forEach {
            val band = if (it.frequency < 3000) "2.4GHz" else if (it.frequency < 5900) "5GHz" else "6GHz"
            append("${it.SSID.ifBlank { "(مخفية)" }} — قناة ${NetworkTools.channelFromFrequency(it.frequency)} — $band — ${it.level} dBm\n")
        }
    }.trim()
}
