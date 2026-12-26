package com.example.data.network

import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceSource
import com.example.data.local.RouterConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Real OpenWrt ubus JSON-RPC driver.
 * Authenticates via session.login, lists DHCP leases via luci-rpc,
 * and manages UCI firewall block rules by MAC address.
 */
class OpenWrtUbusDriver(
    private val config: RouterConfig,
    private val password: String,
) : RouterDriver {

    override val capabilities = DriverCapabilities(
        supportsDeviceList = true,
        supportsUsageCounters = false,
        supportsSpeedLimit = false,
        supportsBlockDevice = true,
        supportsReboot = true,
        supportsHardenServices = false,
        modeLabel = "OpenWrt ubus",
    )

    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val ubusUrl = "${config.baseUrl.trimEnd('/')}/ubus"
    private var cachedSessionToken: String? = null

    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    override suspend fun testConnection(): DriverResult<String> = withContext(Dispatchers.IO) {
        if (!RouterProbe.isValidHost(config.gatewayIp)) {
            return@withContext DriverResult.Failure("عنوان الراوتر غير صالح")
        }
        val token = login()
            ?: return@withContext DriverResult.Failure("فشل تسجيل الدخول إلى OpenWrt ubus. تحقق من اسم المستخدم وكلمة المرور وتفعيل rpcd-mod-luci.")
        cachedSessionToken = token
        DriverResult.Success("تم الاتصال بنجاح بـ OpenWrt")
    }

    override suspend fun fetchDevices(): DriverResult<List<RemoteDevice>> = withContext(Dispatchers.IO) {
        val token = cachedSessionToken ?: login()
            ?: return@withContext DriverResult.Failure("تعذّر مصادقة OpenWrt ubus")
        cachedSessionToken = token

        val resp = callUbus(token, "luci-rpc", "getDHCPLeases", JSONObject())
            ?: return@withContext DriverResult.Failure("تعذّر قراءة قائمة الأجهزة من OpenWrt")

        val resultArr = resp.optJSONArray("result") ?: JSONArray()
        val dataObj = resultArr.optJSONObject(1) ?: JSONObject()
        val leases = dataObj.optJSONArray("dhcp_leases") ?: JSONArray()

        // Read existing firewall block rules created by RouterPro
        val fwResp = callUbus(token, "uci", "get", JSONObject().put("config", "firewall"))
        val blockedMacs = mutableSetOf<String>()
        val valuesObj = fwResp?.optJSONArray("result")?.optJSONObject(1)?.optJSONObject("values")
        valuesObj?.keys()?.forEach { sectionKey ->
            val section = valuesObj.optJSONObject(sectionKey) ?: return@forEach
            val name = section.optString("name")
            if (name.startsWith("routerpro_block_") && section.optString("enabled", "1") != "0") {
                val srcMac = section.optString("src_mac").lowercase()
                if (srcMac.isNotBlank()) blockedMacs.add(srcMac)
            }
        }

        val devices = mutableListOf<RemoteDevice>()
        for (i in 0 until leases.length()) {
            val l = leases.optJSONObject(i) ?: continue
            val ip = l.optString("ipaddr")
            val mac = l.optString("macaddr").lowercase()
            if (ip.isBlank() && mac.isBlank()) continue
            val key = mac.ifBlank { ip }
            devices.add(
                RemoteDevice(
                    deviceKey = key,
                    ipAddress = ip,
                    macAddress = mac,
                    hostname = l.optString("hostname"),
                    isOnline = true,
                    rxBytesTotal = 0L,
                    txBytesTotal = 0L,
                    rxRateKbps = 0L,
                    txRateKbps = 0L,
                    isBlocked = mac in blockedMacs,
                    source = DeviceSource.OPENWRT,
                )
            )
        }
        DriverResult.Success(devices)
    }

    override suspend fun applySpeedLimit(
        device: DeviceEntity,
        downloadKbps: Long,
        uploadKbps: Long,
    ): DriverResult<Unit> = DriverResult.Failure(
        "تحديد السرعة لكل جهاز غير مدمج في ubus القياسي؛ يتطلب حزمة SQM أو nftables-qos على الراوتر."
    )

    override suspend fun setBlocked(
        device: DeviceEntity,
        blocked: Boolean,
    ): DriverResult<Unit> = withContext(Dispatchers.IO) {
        if (device.macAddress.isBlank()) {
            return@withContext DriverResult.Failure("يلزم عنوان MAC لحظر الجهاز على OpenWrt")
        }
        val token = cachedSessionToken ?: login()
            ?: return@withContext DriverResult.Failure("فشلت المصادقة مع OpenWrt")
        cachedSessionToken = token

        val sectionName = "routerpro_block_${device.macAddress.replace(":", "")}"
        if (blocked) {
            val addParams = JSONObject()
                .put("config", "firewall")
                .put("type", "rule")
                .put("name", sectionName)
                .put(
                    "values",
                    JSONObject()
                        .put("name", sectionName)
                        .put("src", "lan")
                        .put("dest", "wan")
                        .put("src_mac", device.macAddress)
                        .put("target", "REJECT")
                        .put("enabled", "1"),
                )
            if (!ubusOk(callUbus(token, "uci", "add", addParams))) {
                return@withContext DriverResult.Failure("رفض OpenWrt إضافة قاعدة الحظر")
            }
        } else {
            val delParams = JSONObject()
                .put("config", "firewall")
                .put("section", sectionName)
            // Deleting a missing section is fine; commit result decides.
            callUbus(token, "uci", "delete", delParams)
        }
        if (!ubusOk(callUbus(token, "uci", "commit", JSONObject().put("config", "firewall")))) {
            return@withContext DriverResult.Failure("فشل حفظ إعدادات جدار حماية OpenWrt")
        }
        if (!ubusOk(callUbus(token, "luci", "setInitAction", JSONObject().put("name", "firewall").put("action", "restart")))) {
            return@withContext DriverResult.Failure("حُفظت القاعدة لكن فشلت إعادة تشغيل جدار حماية OpenWrt")
        }
        DriverResult.Success(Unit, if (blocked) "تم قطع الإنترنت عن الجهاز عبر جدار الحماية" else "تم رفع الحظر عن الجهاز")
    }

    override suspend fun rebootRouter(): DriverResult<Unit> = withContext(Dispatchers.IO) {
        val token = cachedSessionToken ?: login()
            ?: return@withContext DriverResult.Failure("فشلت المصادقة مع OpenWrt")
        cachedSessionToken = token
        val res = callUbus(token, "system", "reboot", JSONObject())
        if (!ubusOk(res)) {
            DriverResult.Failure("تعذّر إرسال أمر إعادة التشغيل إلى OpenWrt")
        } else {
            DriverResult.Success(Unit, "تم إرسال أمر إعادة تشغيل OpenWrt")
        }
    }

    override suspend fun fetchWifiCredentials(): DriverResult<RouterWifiCredentials> = withContext(Dispatchers.IO) {
        val token = cachedSessionToken ?: login()
            ?: return@withContext DriverResult.Failure("فشلت المصادقة مع OpenWrt")
        cachedSessionToken = token

        var routerName = ""
        val sysResp = callUbus(token, "system", "board", JSONObject())
        val sysData = sysResp?.optJSONArray("result")?.optJSONObject(1)
        if (sysData != null) {
            routerName = sysData.optString("hostname")
                .ifBlank { sysData.optString("model") }
        }

        var ssid = ""
        var key = ""
        val wifiResp = callUbus(token, "uci", "get", JSONObject().put("config", "wireless"))
        val values = wifiResp?.optJSONArray("result")?.optJSONObject(1)?.optJSONObject("values")
        values?.keys()?.forEach { k ->
            val sec = values.optJSONObject(k) ?: return@forEach
            if (sec.optString(".type") == "wifi-iface" && sec.optString("disabled") != "1") {
                if (ssid.isBlank()) ssid = sec.optString("ssid")
                if (key.isBlank()) key = sec.optString("key")
            }
        }

        if (routerName.isBlank() && ssid.isBlank()) {
            DriverResult.Failure("تعذّر قراءة بيانات الواي فاي من OpenWrt")
        } else {
            DriverResult.Success(
                RouterWifiCredentials(
                    routerName = routerName.ifBlank { "OpenWrt" },
                    wifiSsid = ssid,
                    wifiPassword = key,
                ),
                "تم جلب بيانات الراوتر والواي فاي من OpenWrt",
            )
        }
    }

    override suspend fun applyFamilyDns(primaryDns: String, secondaryDns: String): DriverResult<String> =
        withContext(Dispatchers.IO) {
            val token = cachedSessionToken ?: login()
                ?: return@withContext DriverResult.Failure("فشلت المصادقة مع OpenWrt")
            cachedSessionToken = token

            val setParams = JSONObject()
                .put("config", "network")
                .put("section", "wan")
                .put(
                    "values",
                    JSONObject()
                        .put("peerdns", "0")
                        .put("dns", "$primaryDns $secondaryDns"),
                )
            val setResp = callUbus(token, "uci", "set", setParams)
                ?: return@withContext DriverResult.Failure("تعذّر تحديث إعدادات DNS في OpenWrt")
            callUbus(token, "uci", "commit", JSONObject().put("config", "network"))
            callUbus(token, "luci", "setInitAction", JSONObject().put("name", "network").put("action", "reload"))

            val code = setResp.optJSONArray("result")?.optInt(0, 1) ?: 1
            if (code != 0) {
                DriverResult.Failure("لم يتم قبول تعديل DNS على OpenWrt (رمز $code)")
            } else {
                val msg = "تم تفعيل DNS العائلي ($primaryDns / $secondaryDns) على OpenWrt"
                DriverResult.Success(msg, msg)
            }
        }

    private fun login(): String? {
        val params = JSONObject()
            .put("username", config.username)
            .put("password", password)
        val resp = callUbus("00000000000000000000000000000000", "session", "login", params) ?: return null
        return resp.optJSONArray("result")
            ?.optJSONObject(1)
            ?.optString("ubus_rpc_session")
            ?.takeIf { it.isNotBlank() }
    }

    private fun ubusOk(res: JSONObject?): Boolean {
        if (res == null || res.has("error")) return false
        val result = res.optJSONArray("result") ?: return false
        return result.length() > 0 && result.optInt(0, -1) == 0
    }

    private fun callUbus(
        token: String,
        obj: String,
        method: String,
        params: JSONObject,
    ): JSONObject? = runCatching {
        val payload = JSONObject()
            .put("jsonrpc", "2.0")
            .put("id", 1)
            .put("method", "call")
            .put("params", JSONArray().put(token).put(obj).put(method).put(params))

        val req = Request.Builder()
            .url(ubusUrl)
            .post(payload.toString().toRequestBody(jsonType))
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            JSONObject(resp.body?.string().orEmpty())
        }
    }.getOrNull()
}
