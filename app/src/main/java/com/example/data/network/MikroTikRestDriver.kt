package com.example.data.network

import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceSource
import com.example.data.local.RouterConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real MikroTik RouterOS v7+ REST API driver.
 * Reads DHCP leases, ARP entries, Simple Queue counters & speed limits,
 * and manages per-device firewall filter drop rules for quota/manual cutoffs.
 */
class MikroTikRestDriver(
    private val config: RouterConfig,
    private val password: String,
) : RouterDriver {

    override val capabilities = DriverCapabilities(
        supportsDeviceList = true,
        supportsUsageCounters = true,
        supportsSpeedLimit = true,
        supportsBlockDevice = true,
        supportsReboot = true,
        supportsHardenServices = true,
        modeLabel = "MikroTik REST",
    )

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val authHeader = Credentials.basic(config.username, password)

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(6, TimeUnit.SECONDS)
        .build()

    private fun restUrl(path: String): String = "${config.baseUrl.trimEnd('/')}/rest/$path"

    private fun baseRequest(url: String): Request.Builder =
        Request.Builder()
            .url(url)
            .header("Authorization", authHeader)
            .header("Accept", "application/json")

    override suspend fun testConnection(): DriverResult<String> = withContext(Dispatchers.IO) {
        if (!RouterProbe.isValidHost(config.gatewayIp)) {
            return@withContext DriverResult.Failure("عنوان الراوتر غير صالح")
        }
        runCatching {
            val req = baseRequest(restUrl("system/resource")).get().build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext DriverResult.Failure("فشل الاتصال (HTTP ${resp.code}): تحقق من الاسم وكلمة المرور وتفعيل REST API")
                }
                val obj = JSONObject(resp.body?.string().orEmpty().ifBlank { "{}" })
                val board = obj.optString("board-name", "MikroTik")
                val version = obj.optString("version", "")
                DriverResult.Success("متصل بنجاح بـ $board $version".trim())
            }
        }.getOrElse { ex ->
            DriverResult.Failure("تعذّر الاتصال بـ MikroTik: ${ex.localizedMessage ?: "خطأ شبكة"}")
        }
    }

    override suspend fun fetchDevices(): DriverResult<List<RemoteDevice>> = withContext(Dispatchers.IO) {
        runCatching {
            val leases = getJsonArray("ip/dhcp-server/lease")
            val arps = getJsonArray("ip/arp")
            val queues = getJsonArray("queue/simple")
            val blocks = getJsonArray("ip/firewall/filter")

            val queueByKey = mutableMapOf<String, JSONObject>()
            val queueByIp = mutableMapOf<String, JSONObject>()
            for (i in 0 until queues.length()) {
                val q = queues.optJSONObject(i) ?: continue
                val comment = q.optString("comment")
                if (comment.startsWith(QUEUE_PREFIX)) {
                    queueByKey[comment.removePrefix(QUEUE_PREFIX).lowercase()] = q
                }
                val target = q.optString("target").substringBefore("/").trim()
                if (target.isNotBlank()) queueByIp[target] = q
            }

            val blockedKeys = mutableSetOf<String>()
            val blockedIps = mutableSetOf<String>()
            for (i in 0 until blocks.length()) {
                val rule = blocks.optJSONObject(i) ?: continue
                if (rule.optString("disabled") == "true") continue
                val comment = rule.optString("comment")
                if (comment.startsWith(BLOCK_PREFIX)) {
                    blockedKeys.add(comment.removePrefix(BLOCK_PREFIX).lowercase())
                }
                if (rule.optString("action") == "drop") {
                    val srcIp = rule.optString("src-address").substringBefore("/")
                    if (srcIp.isNotBlank()) blockedIps.add(srcIp)
                }
            }

            val devicesByKey = linkedMapOf<String, RemoteDevice>()

            // Parse DHCP leases
            for (i in 0 until leases.length()) {
                val lease = leases.optJSONObject(i) ?: continue
                val ip = lease.optString("address").ifBlank { lease.optString("active-address") }
                val mac = lease.optString("mac-address").ifBlank { lease.optString("active-mac-address") }.lowercase()
                if (ip.isBlank() && mac.isBlank()) continue
                val key = mac.ifBlank { ip }
                val host = lease.optString("host-name").ifBlank { lease.optString("comment") }
                val status = lease.optString("status")
                val online = status.equals("bound", ignoreCase = true) || lease.optString("active-address").isNotBlank()

                val q = queueByKey[key] ?: queueByIp[ip]
                val (upBytes, downBytes) = parseSlashPair(q?.optString("bytes").orEmpty())
                val (upBps, downBps) = parseSlashPair(q?.optString("rate").orEmpty())
                val (maxUpBps, maxDownBps) = parseRateLimitPair(q?.optString("max-limit").orEmpty())

                devicesByKey[key] = RemoteDevice(
                    deviceKey = key,
                    ipAddress = ip,
                    macAddress = mac,
                    hostname = host,
                    isOnline = online,
                    rxBytesTotal = downBytes,
                    txBytesTotal = upBytes,
                    rxRateKbps = downBps / 1000L,
                    txRateKbps = upBps / 1000L,
                    downloadLimitKbps = maxDownBps?.div(1000L),
                    uploadLimitKbps = maxUpBps?.div(1000L),
                    isBlocked = blockedKeys.contains(key) || blockedIps.contains(ip),
                    source = DeviceSource.MIKROTIK,
                )
            }

            // Merge ARP devices not in DHCP leases
            for (i in 0 until arps.length()) {
                val arp = arps.optJSONObject(i) ?: continue
                val ip = arp.optString("address")
                val mac = arp.optString("mac-address").lowercase()
                if (ip.isBlank()) continue
                val key = mac.ifBlank { ip }
                if (devicesByKey.containsKey(key)) continue
                val complete = arp.optString("complete") != "false"
                val q = queueByKey[key] ?: queueByIp[ip]
                val (upBytes, downBytes) = parseSlashPair(q?.optString("bytes").orEmpty())
                val (upBps, downBps) = parseSlashPair(q?.optString("rate").orEmpty())
                val (maxUpBps, maxDownBps) = parseRateLimitPair(q?.optString("max-limit").orEmpty())

                devicesByKey[key] = RemoteDevice(
                    deviceKey = key,
                    ipAddress = ip,
                    macAddress = mac,
                    hostname = arp.optString("comment"),
                    isOnline = complete,
                    rxBytesTotal = downBytes,
                    txBytesTotal = upBytes,
                    rxRateKbps = downBps / 1000L,
                    txRateKbps = upBps / 1000L,
                    downloadLimitKbps = maxDownBps?.div(1000L),
                    uploadLimitKbps = maxUpBps?.div(1000L),
                    isBlocked = blockedKeys.contains(key) || blockedIps.contains(ip),
                    source = DeviceSource.MIKROTIK,
                )
            }

            DriverResult.Success(devicesByKey.values.toList())
        }.getOrElse { ex ->
            DriverResult.Failure("خطأ أثناء جلب أجهزة MikroTik: ${ex.localizedMessage ?: "تعذّر الاتصال"}")
        }
    }

    override suspend fun applySpeedLimit(
        device: DeviceEntity,
        downloadKbps: Long,
        uploadKbps: Long,
    ): DriverResult<Unit> = withContext(Dispatchers.IO) {
        if (device.ipAddress.isBlank()) {
            return@withContext DriverResult.Failure("لا يوجد عنوان IP لهذا الجهاز")
        }
        runCatching {
            val tag = "$QUEUE_PREFIX${device.deviceKey.lowercase()}"
            val queues = getJsonArray("queue/simple")
            var existingId: String? = null
            for (i in 0 until queues.length()) {
                val q = queues.optJSONObject(i) ?: continue
                if (q.optString("comment") == tag ||
                    q.optString("target").substringBefore("/") == device.ipAddress
                ) {
                    existingId = q.optString(".id")
                    break
                }
            }

            val upStr = if (uploadKbps <= 0L) "0" else "${uploadKbps}k"
            val downStr = if (downloadKbps <= 0L) "0" else "${downloadKbps}k"
            val body = JSONObject().apply {
                put("name", "rp_${device.ipAddress.replace('.', '_')}")
                put("target", "${device.ipAddress}/32")
                put("max-limit", "$upStr/$downStr")
                put("comment", tag)
                put("disabled", "false")
            }

            val req = if (existingId != null) {
                baseRequest(restUrl("queue/simple/$existingId"))
                    .patch(body.toString().toRequestBody(jsonType))
                    .build()
            } else {
                baseRequest(restUrl("queue/simple"))
                    .put(body.toString().toRequestBody(jsonType))
                    .build()
            }

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext DriverResult.Failure("فشل تطبيق السرعة (HTTP ${resp.code})")
                }
            }
            DriverResult.Success(Unit, "تم تطبيق حد السرعة على MikroTik")
        }.getOrElse { ex ->
            DriverResult.Failure("فشل تعديل Queue: ${ex.localizedMessage ?: "خطأ شبكة"}")
        }
    }

    override suspend fun setBlocked(
        device: DeviceEntity,
        blocked: Boolean,
    ): DriverResult<Unit> = withContext(Dispatchers.IO) {
        if (device.ipAddress.isBlank() && device.macAddress.isBlank()) {
            return@withContext DriverResult.Failure("لا يوجد IP أو MAC لحظر هذا الجهاز")
        }
        runCatching {
            val tag = "$BLOCK_PREFIX${device.deviceKey.lowercase()}"
            val rules = getJsonArray("ip/firewall/filter")
            var existingId: String? = null
            for (i in 0 until rules.length()) {
                val r = rules.optJSONObject(i) ?: continue
                if (r.optString("comment") == tag) {
                    existingId = r.optString(".id")
                    break
                }
            }

            if (blocked) {
                val body = JSONObject().apply {
                    put("chain", "forward")
                    put("action", "drop")
                    if (device.ipAddress.isNotBlank()) put("src-address", device.ipAddress)
                    if (device.macAddress.isNotBlank()) put("src-mac-address", device.macAddress)
                    put("comment", tag)
                    put("disabled", "false")
                }
                val req = if (existingId != null) {
                    baseRequest(restUrl("ip/firewall/filter/$existingId"))
                        .patch(JSONObject().put("disabled", "false").toString().toRequestBody(jsonType))
                        .build()
                } else {
                    baseRequest(restUrl("ip/firewall/filter"))
                        .put(body.toString().toRequestBody(jsonType))
                        .build()
                }
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext DriverResult.Failure("فشل قطع الإنترنت (HTTP ${resp.code})")
                    }
                }
            } else if (existingId != null) {
                val req = baseRequest(restUrl("ip/firewall/filter/$existingId"))
                    .delete()
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext DriverResult.Failure("فشل إعادة الإنترنت (HTTP ${resp.code})")
                    }
                }
            }

            DriverResult.Success(Unit, if (blocked) "تم قطع الإنترنت عن الجهاز" else "تمت إعادة الإنترنت للجهاز")
        }.getOrElse { ex ->
            DriverResult.Failure("تعذّر تحديث جدار الحماية: ${ex.localizedMessage ?: "خطأ شبكة"}")
        }
    }

    override suspend fun rebootRouter(): DriverResult<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val req = baseRequest(restUrl("system/reboot"))
                .post("{}".toRequestBody(jsonType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return@withContext DriverResult.Failure("فشل إرسال أمر إعادة التشغيل (HTTP ${resp.code})")
                }
            }
            DriverResult.Success(Unit, "تم إرسال أمر إعادة تشغيل MikroTik")
        }.getOrElse { ex ->
            DriverResult.Failure("تعذّر إعادة التشغيل: ${ex.localizedMessage ?: "خطأ شبكة"}")
        }
    }

    override suspend fun hardenServices(): DriverResult<String> = withContext(Dispatchers.IO) {
        runCatching {
            val services = getJsonArray("ip/service")
            val disabledNow = mutableListOf<String>()
            val riskyNames = setOf("telnet", "ftp")
            for (i in 0 until services.length()) {
                val svc = services.optJSONObject(i) ?: continue
                val name = svc.optString("name").lowercase()
                val alreadyDisabled = svc.optString("disabled") == "true"
                val id = svc.optString(".id")
                if (name in riskyNames && !alreadyDisabled && id.isNotBlank()) {
                    val req = baseRequest(restUrl("ip/service/$id"))
                        .patch(JSONObject().put("disabled", "true").toString().toRequestBody(jsonType))
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) disabledNow.add(name.uppercase())
                    }
                }
            }
            val msg = if (disabledNow.isEmpty()) {
                "ممتاز! خدمات Telnet وFTP معطّلة بالفعل على MikroTik."
            } else {
                "تم تعطيل الخدمات الخطرة: ${disabledNow.joinToString(" و ")}"
            }
            DriverResult.Success(msg, msg)
        }.getOrElse { ex ->
            DriverResult.Failure("تعذّر تحديث خدمات الأمان: ${ex.localizedMessage ?: "خطأ شبكة"}")
        }
    }

    override suspend fun fetchWifiCredentials(): DriverResult<RouterWifiCredentials> = withContext(Dispatchers.IO) {
        runCatching {
            var identity = ""
            val idReq = baseRequest(restUrl("system/identity")).get().build()
            client.newCall(idReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    identity = JSONObject(resp.body?.string().orEmpty().ifBlank { "{}" }).optString("name")
                }
            }

            // Try legacy wireless package first
            val wirelessArr = getJsonArray("interface/wireless")
            val secProfiles = getJsonArray("interface/wireless/security-profiles")
            var ssid = ""
            var wifiPw = ""
            if (wirelessArr.length() > 0) {
                val iface = wirelessArr.optJSONObject(0)
                ssid = iface?.optString("ssid").orEmpty()
                val profileName = iface?.optString("security-profile").orEmpty()
                for (i in 0 until secProfiles.length()) {
                    val p = secProfiles.optJSONObject(i) ?: continue
                    if (profileName.isBlank() || p.optString("name") == profileName) {
                        wifiPw = p.optString("wpa2-pre-shared-key")
                            .ifBlank { p.optString("wpa-pre-shared-key") }
                        if (wifiPw.isNotBlank()) break
                    }
                }
            }

            // Fallback to RouterOS v7 wifi package if empty
            if (ssid.isBlank()) {
                val wifiArr = getJsonArray("interface/wifi")
                if (wifiArr.length() > 0) {
                    val w = wifiArr.optJSONObject(0)
                    ssid = w?.optString("configuration.ssid").orEmpty()
                    wifiPw = w?.optString("security.passphrase").orEmpty()
                }
            }

            if (identity.isBlank() && ssid.isBlank()) {
                return@withContext DriverResult.Failure("لم يتم العثور على بيانات واي فاي أو هوية على الراوتر")
            }
            DriverResult.Success(
                RouterWifiCredentials(
                    routerName = identity.ifBlank { "MikroTik" },
                    wifiSsid = ssid,
                    wifiPassword = wifiPw,
                ),
                "تم جلب بيانات الراوتر والواي فاي من MikroTik",
            )
        }.getOrElse { ex ->
            DriverResult.Failure("تعذّر جلب بيانات الواي فاي: ${ex.localizedMessage ?: "خطأ شبكة"}")
        }
    }

    override suspend fun renameDeviceOnRouter(device: DeviceEntity, newName: String): DriverResult<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val leases = getJsonArray("ip/dhcp-server/lease")
                var leaseId: String? = null
                for (i in 0 until leases.length()) {
                    val l = leases.optJSONObject(i) ?: continue
                    val mac = l.optString("mac-address").lowercase()
                    val ip = l.optString("address").ifBlank { l.optString("active-address") }
                    if ((device.macAddress.isNotBlank() && mac == device.macAddress.lowercase()) ||
                        (device.ipAddress.isNotBlank() && ip == device.ipAddress)
                    ) {
                        leaseId = l.optString(".id")
                        break
                    }
                }
                if (leaseId == null) {
                    return@withContext DriverResult.Failure("لم يُعثر على DHCP lease لهذا الجهاز في MikroTik؛ حُفظ الاسم داخل التطبيق فقط.")
                }
                val req = baseRequest(restUrl("ip/dhcp-server/lease/$leaseId"))
                    .patch(JSONObject().put("comment", newName.trim()).toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext DriverResult.Failure("فشل تحديث اسم الجهاز على الراوتر (HTTP ${resp.code})")
                    }
                }
                DriverResult.Success(Unit, "تم تحديث اسم الجهاز داخل التطبيق وعلى MikroTik")
            }.getOrElse { ex ->
                DriverResult.Failure("تعذّر تحديث الاسم على الراوتر: ${ex.localizedMessage ?: "خطأ شبكة"}")
            }
        }

    override suspend fun applyFamilyDns(primaryDns: String, secondaryDns: String): DriverResult<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject()
                    .put("servers", "$primaryDns,$secondaryDns")
                    .put("allow-remote-requests", "false")
                val req = baseRequest(restUrl("ip/dns/set"))
                    .post(payload.toString().toRequestBody(jsonType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        return@withContext DriverResult.Failure("فشل تحديث DNS على MikroTik (HTTP ${resp.code})")
                    }
                }
                val msg = "تم تفعيل DNS العائلي ($primaryDns / $secondaryDns) على MikroTik"
                DriverResult.Success(msg, msg)
            }.getOrElse { ex ->
                DriverResult.Failure("تعذّر تطبيق DNS: ${ex.localizedMessage ?: "خطأ شبكة"}")
            }
        }

    private fun getJsonArray(path: String): JSONArray {
        val req = baseRequest(restUrl(path)).get().build()
        return client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("MikroTik HTTP ${resp.code} for $path")
            val text = resp.body?.string().orEmpty().trim()
            if (text.startsWith("[")) JSONArray(text) else JSONArray()
        }
    }

    private fun parseSlashPair(raw: String): Pair<Long, Long> {
        val parts = raw.split("/")
        if (parts.size != 2) return 0L to 0L
        return (parts[0].trim().toLongOrNull() ?: 0L) to (parts[1].trim().toLongOrNull() ?: 0L)
    }

    private fun parseRateLimitPair(raw: String): Pair<Long?, Long?> {
        if (raw.isBlank()) return null to null
        val parts = raw.split("/")
        if (parts.size != 2) return null to null
        return parseMikroTikSpeedBps(parts[0]) to parseMikroTikSpeedBps(parts[1])
    }

    private fun parseMikroTikSpeedBps(token: String): Long {
        val t = token.trim().lowercase()
        return when {
            t.endsWith("g") -> (t.dropLast(1).toDoubleOrNull() ?: 0.0).times(1_000_000_000).toLong()
            t.endsWith("m") -> (t.dropLast(1).toDoubleOrNull() ?: 0.0).times(1_000_000).toLong()
            t.endsWith("k") -> (t.dropLast(1).toDoubleOrNull() ?: 0.0).times(1_000).toLong()
            else -> t.toLongOrNull() ?: 0L
        }
    }

    companion object {
        private const val QUEUE_PREFIX = "routerpro:q:"
        private const val BLOCK_PREFIX = "routerpro:b:"
    }
}
