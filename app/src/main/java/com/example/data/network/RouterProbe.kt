package com.example.data.network

import com.example.data.local.RouterType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class RouterProbeResult(
    val reachable: Boolean,
    val detectedLabel: String,
    val suggestedType: RouterType,
    val details: String,
)

class RouterProbe {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    suspend fun probe(gatewayIp: String, port: Int, useHttps: Boolean): RouterProbeResult =
        withContext(Dispatchers.IO) {
            val cleanIp = gatewayIp.trim()
            if (!isValidHost(cleanIp)) {
                return@withContext RouterProbeResult(
                    reachable = false,
                    detectedLabel = "عنوان غير صالح",
                    suggestedType = RouterType.WEB_ONLY,
                    details = "أدخل عنوان IP محلي صحيح مثل 192.168.1.1",
                )
            }
            val scheme = if (useHttps) "https" else "http"
            val defaultPort = if (useHttps) 443 else 80
            val portSuffix = if (port <= 0 || port == defaultPort) "" else ":$port"
            val baseUrl = "$scheme://$cleanIp$portSuffix"

            val request = Request.Builder().url(baseUrl).get().build()
            val responseResult = runCatching {
                client.newCall(request).execute().use { resp ->
                    val server = resp.header("Server").orEmpty()
                    val body = resp.body?.string().orEmpty().take(6000)
                    Triple(resp.code, server, body)
                }
            }

            if (responseResult.isFailure) {
                val err = responseResult.exceptionOrNull()?.localizedMessage ?: "تعذّر الوصول إلى البوابة"
                return@withContext RouterProbeResult(
                    reachable = false,
                    detectedLabel = "تعذّر الوصول للراوتر",
                    suggestedType = RouterType.WEB_ONLY,
                    details = err,
                )
            }

            val (code, server, body) = responseResult.getOrThrow()
            val haystack = "$server $body".lowercase()

            val (label, type, details) = when {
                haystack.contains("routeros") || haystack.contains("mikrotik") || haystack.contains("webfig") ->
                    Triple(
                        "MikroTik RouterOS",
                        RouterType.MIKROTIK_REST,
                        "تم اكتشاف واجهة MikroTik. تأكد من تفعيل REST API (www أو www-ssl) على RouterOS v7+.",
                    )
                haystack.contains("openwrt") || haystack.contains("luci") || haystack.contains("ubus") ->
                    Triple(
                        "OpenWrt / LuCI",
                        RouterType.OPENWRT_UBUS,
                        "تم اكتشاف OpenWrt. يمكنك الاتصال عبر ubus لقراءة الأجهزة وإدارة الحظر.",
                    )
                haystack.contains("zte") || haystack.contains("zxhn") ->
                    Triple(
                        "ZTE (WE / ISP)",
                        RouterType.WEB_ONLY,
                        "راوتر ZTE منزلي (HTTP $code). استخدم «فتح لوحة الراوتر» للتحكم الكامل.",
                    )
                haystack.contains("huawei") || haystack.contains("hg630") || haystack.contains("dn8245") ->
                    Triple(
                        "Huawei (WE / ISP)",
                        RouterType.WEB_ONLY,
                        "راوتر Huawei منزلي (HTTP $code). استخدم «فتح لوحة الراوتر» للتحكم الكامل.",
                    )
                haystack.contains("tp-link") || haystack.contains("tplink") || haystack.contains("archer") ->
                    Triple(
                        "TP-Link",
                        RouterType.WEB_ONLY,
                        "راوتر TP-Link (HTTP $code). استخدم «فتح لوحة الراوتر» للوصول لإعدادات السرعة والحظر.",
                    )
                haystack.contains("d-link") || haystack.contains("dlink") ->
                    Triple(
                        "D-Link",
                        RouterType.WEB_ONLY,
                        "راوتر D-Link (HTTP $code). استخدم «فتح لوحة الراوتر» للتحكم بالإعدادات.",
                    )
                else ->
                    Triple(
                        "راوتر متصل (HTTP $code)",
                        RouterType.WEB_ONLY,
                        server.ifBlank { "تم الوصول للبوابة بنجاح. اختر نوع الراوتر أو افتح لوحته الداخلية." },
                    )
            }

            RouterProbeResult(
                reachable = true,
                detectedLabel = label,
                suggestedType = type,
                details = details,
            )
        }

    companion object {
        fun isValidHost(host: String): Boolean {
            val h = host.trim()
            if (h.isBlank() || h.contains("/") || h.contains("@") || h.contains(" ")) return false
            val ipv4 = h.split(".")
            if (ipv4.size == 4 && ipv4.all { it.toIntOrNull() in 0..255 }) return true
            return h.matches(Regex("^[a-zA-Z0-9][a-zA-Z0-9.-]{1,62}$"))
        }

        fun isPrivateLanHost(host: String): Boolean {
            val parts = host.trim().split(".")
            if (parts.size != 4) return host.trim().endsWith(".local", ignoreCase = true)
            val a = parts[0].toIntOrNull() ?: return false
            val b = parts[1].toIntOrNull() ?: return false
            val c = parts[2].toIntOrNull() ?: return false
            val d = parts[3].toIntOrNull() ?: return false
            if (a !in 0..255 || b !in 0..255 || c !in 0..255 || d !in 0..255) return false
            return a == 10 || (a == 192 && b == 168) || (a == 172 && b in 16..31)
        }
    }
}
