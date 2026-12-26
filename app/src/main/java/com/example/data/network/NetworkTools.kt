package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import kotlin.system.measureTimeMillis

object NetworkTools {

    suspend fun ping(host: String, count: Int = 4): String = withContext(Dispatchers.IO) {
        val target = host.trim()
        if (target.isEmpty()) return@withContext "أدخل عنواناً أولاً"
        runCatching {
            val addr = InetAddress.getByName(target)
            val times = mutableListOf<Long>()
            repeat(count) {
                val t = measureTimeMillis { if (addr.isReachable(2000)) times.add(0) }
                if (times.isNotEmpty() && times.last() == 0L) times[times.lastIndex] = t
            }
            if (times.isEmpty()) "لا رد من $target (${addr.hostAddress})"
            else "$target (${addr.hostAddress})\nرد ${times.size}/$count — المتوسط ${times.average().toInt()}ms — الأقل ${times.min()}ms — الأعلى ${times.max()}ms"
        }.getOrElse { "تعذّر الوصول: ${it.message}" }
    }

    suspend fun dnsLookup(host: String): String = withContext(Dispatchers.IO) {
        val target = host.trim()
        if (target.isEmpty()) return@withContext "أدخل اسم نطاق أولاً"
        runCatching {
            val start = System.currentTimeMillis()
            val addrs = InetAddress.getAllByName(target)
            val ms = System.currentTimeMillis() - start
            buildString {
                append("$target — ${ms}ms\n")
                addrs.forEach { append(it.hostAddress).append('\n') }
            }.trim()
        }.getOrElse { "فشل البحث: ${it.message}" }
    }

    /** Minimal DNS A-query over UDP to compare public resolvers honestly. */
    suspend fun dnsBenchmark(host: String = "example.com"): String = withContext(Dispatchers.IO) {
        val resolvers = listOf("Cloudflare 1.1.1.1" to "1.1.1.1", "Google 8.8.8.8" to "8.8.8.8", "Quad9 9.9.9.9" to "9.9.9.9")
        resolvers.joinToString("\n") { (name, ip) ->
            val ms = runCatching { dnsQueryMs(ip, host.trim().ifBlank { "example.com" }) }.getOrNull()
            if (ms == null) "$name — لا رد" else "$name — ${ms}ms"
        }
    }

    private fun dnsQueryMs(server: String, host: String): Long {
        val id = (System.nanoTime() and 0xFFFF).toInt()
        val out = mutableListOf<Byte>()
        fun u16(v: Int) { out.add((v shr 8).toByte()); out.add(v.toByte()) }
        u16(id); u16(0x0100); u16(1); u16(0); u16(0); u16(0)
        host.split('.').forEach { label ->
            out.add(label.length.toByte()); label.forEach { out.add(it.code.toByte()) }
        }
        out.add(0); u16(1); u16(1)
        val packet = out.toByteArray()
        DatagramSocket().use { socket ->
            socket.soTimeout = 2500
            val start = System.currentTimeMillis()
            socket.send(DatagramPacket(packet, packet.size, InetAddress.getByName(server), 53))
            val buf = ByteArray(512)
            socket.receive(DatagramPacket(buf, buf.size))
            return System.currentTimeMillis() - start
        }
    }

    fun parseMac(mac: String): ByteArray? {
        val hex = mac.trim().replace(":", "").replace("-", "").replace(".", "")
        if (hex.length != 12 || hex.any { it !in '0'..'9' && it !in 'a'..'f' && it !in 'A'..'F' }) return null
        return ByteArray(6) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    fun magicPacket(mac: ByteArray): ByteArray {
        val packet = ByteArray(102)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (i in 0 until 16) mac.copyInto(packet, 6 + i * 6)
        return packet
    }

    suspend fun wakeOnLan(mac: String, broadcast: String = "255.255.255.255"): String = withContext(Dispatchers.IO) {
        val bytes = parseMac(mac) ?: return@withContext "صيغة MAC غير صحيحة (مثال AA:BB:CC:DD:EE:FF)"
        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                val packet = magicPacket(bytes)
                listOf(9, 7).forEach { port ->
                    socket.send(DatagramPacket(packet, packet.size, InetAddress.getByName(broadcast.trim().ifBlank { "255.255.255.255" }), port))
                }
            }
            "أُرسلت حزمة الإيقاظ إلى $mac — يعمل فقط لو الجهاز مفعّل Wake-on-LAN ومتصل بالكابل غالباً"
        }.getOrElse { "فشل الإرسال: ${it.message}" }
    }

    suspend fun portCheck(host: String, ports: List<Int>): String = withContext(Dispatchers.IO) {
        val target = host.trim()
        if (target.isEmpty()) return@withContext "أدخل عنواناً أولاً"
        ports.joinToString("\n") { port ->
            val open = runCatching {
                Socket().use { it.connect(InetSocketAddress(target, port), 1500) }
                true
            }.getOrDefault(false)
            "منفذ $port — ${if (open) "مفتوح" else "مغلق/لا رد"}"
        }
    }

    suspend fun publicIp(): String = withContext(Dispatchers.IO) {
        runCatching {
            val ip = URL("https://api.ipify.org").openStream().bufferedReader().readText().trim()
            "عنوانك العام على الإنترنت: $ip"
        }.getOrElse { "تعذّر جلب العنوان العام: ${it.message}" }
    }

    data class SubnetInfo(val network: String, val broadcast: String, val firstHost: String, val lastHost: String, val usableHosts: Long, val netmask: String)

    fun subnet(ip: String, prefix: Int): SubnetInfo? {
        if (prefix !in 0..32) return null
        val parts = ip.trim().split('.')
        if (parts.size != 4) return null
        var addr = 0L
        for (p in parts) {
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            addr = (addr shl 8) or v.toLong()
        }
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        val network = addr and mask
        val broadcast = network or (mask.inv() and 0xFFFFFFFFL)
        fun fmt(v: Long) = listOf(24, 16, 8, 0).joinToString(".") { ((v shr it) and 0xFF).toString() }
        val usable = when {
            prefix >= 31 -> 0L
            else -> (1L shl (32 - prefix)) - 2
        }
        return SubnetInfo(fmt(network), fmt(broadcast), fmt(network + 1), fmt(broadcast - 1), usable, fmt(mask))
    }

    fun channelFromFrequency(freqMhz: Int): Int = when {
        freqMhz == 2484 -> 14
        freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
        freqMhz in 5000..5900 -> (freqMhz - 5000) / 5
        freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
        else -> 0
    }

    /** Least crowded of the non-overlapping 2.4GHz channels 1/6/11. */
    fun recommend24Channel(channelsInUse: List<Int>): Int =
        listOf(1, 6, 11).minByOrNull { candidate ->
            channelsInUse.count { kotlin.math.abs(it - candidate) < 5 }
        } ?: 1

    private val ouiVendors = mapOf(
        "00:1A:2B" to "Ayecom", "3C:5A:B4" to "Google", "F4:F5:D8" to "Google",
        "A4:83:E7" to "Apple", "AC:DE:48" to "Apple", "F0:18:98" to "Apple",
        "00:1B:63" to "Apple", "8C:85:90" to "Apple", "DC:A6:32" to "Raspberry Pi",
        "B8:27:EB" to "Raspberry Pi", "00:17:C8" to "Kyocera", "50:C7:BF" to "TP-Link",
        "14:CC:20" to "TP-Link", "EC:08:6B" to "TP-Link", "00:1D:0F" to "TP-Link",
        "C0:25:E9" to "TP-Link", "18:A6:F7" to "TP-Link", "00:14:BF" to "Linksys",
        "00:18:39" to "Cisco-Linksys", "00:1C:10" to "Cisco", "00:0C:41" to "Cisco",
        "00:50:F2" to "Microsoft", "7C:1E:52" to "Microsoft", "00:15:5D" to "Microsoft (افتراضي)",
        "08:00:27" to "VirtualBox", "00:0C:29" to "VMware", "00:50:56" to "VMware",
        "00:1C:42" to "Parallels", "52:54:00" to "QEMU/KVM", "00:16:3E" to "Xen",
        "E4:5F:01" to "Raspberry Pi", "28:CD:C1" to "Raspberry Pi",
        "D8:3A:DD" to "Raspberry Pi", "2C:CF:67" to "Raspberry Pi",
        "84:47:09" to "Samsung", "8C:77:12" to "Samsung", "5C:3C:27" to "Samsung",
        "34:23:BA" to "Samsung", "00:12:FB" to "Samsung", "E8:50:8B" to "Samsung",
        "64:B5:0C" to "Xiaomi", "28:6C:07" to "Xiaomi", "F8:A4:5F" to "Xiaomi",
        "50:8F:4C" to "Xiaomi", "78:11:DC" to "Xiaomi", "AC:C1:EE" to "Xiaomi",
        "00:E0:FC" to "Huawei", "48:DB:50" to "Huawei", "70:8B:CD" to "Huawei",
        "E8:CD:2D" to "Huawei", "00:18:82" to "Huawei", "28:31:52" to "Huawei",
        "00:1E:10" to "Huawei", "54:89:98" to "Huawei",
        "C8:3A:35" to "Tenda", "00:B0:0C" to "Tenda", "D8:32:14" to "Tenda",
        "00:0F:E2" to "H3C", "3C:8C:40" to "H3C",
        "00:1F:33" to "Netgear", "20:E5:2A" to "Netgear", "A0:40:A0" to "Netgear",
        "00:14:6C" to "Netgear", "9C:3D:CF" to "Netgear",
        "00:17:9A" to "D-Link", "1C:7E:E5" to "D-Link", "B0:C5:54" to "D-Link",
        "00:26:5A" to "D-Link", "14:D6:4D" to "D-Link",
        "00:1D:AA" to "ASUS", "04:D9:F5" to "ASUS", "2C:FD:A1" to "ASUS",
        "AC:9E:17" to "ASUS", "1C:87:2C" to "ASUS",
        "00:0E:8E" to "MikroTik", "4C:5E:0C" to "MikroTik", "6C:3B:6B" to "MikroTik",
        "D4:CA:6D" to "MikroTik", "E4:8D:8C" to "MikroTik", "B8:69:F4" to "MikroTik",
        "74:4D:28" to "MikroTik", "CC:2D:E0" to "MikroTik", "48:8F:5A" to "MikroTik",
        "00:15:6D" to "Ubiquiti", "24:A4:3C" to "Ubiquiti", "80:2A:A8" to "Ubiquiti",
        "F0:9F:C2" to "Ubiquiti", "DC:9F:DB" to "Ubiquiti", "78:8A:20" to "Ubiquiti",
        "00:27:22" to "Ubiquiti", "B4:FB:E4" to "Ubiquiti",
        "00:1A:79" to "ZTE", "F8:2C:18" to "ZTE", "34:4B:50" to "ZTE",
        "00:19:C6" to "ZTE", "4C:09:B4" to "ZTE",
        "00:1E:73" to "Sony", "AC:9B:0A" to "Sony", "54:42:49" to "Sony",
        "00:04:1F" to "Sony", "F8:1E:DF" to "Sony",
        "00:09:BF" to "Nintendo", "00:17:AB" to "Nintendo", "E8:4E:CE" to "Nintendo",
        "7C:BB:8A" to "Nintendo", "CC:FB:65" to "Nintendo",
        "00:1D:D8" to "Microsoft Xbox", "7C:ED:8D" to "Microsoft Xbox",
        "60:45:CB" to "Microsoft Xbox",
    )

    fun macVendor(mac: String): String {
        val bytes = parseMac(mac) ?: return "صيغة MAC غير صحيحة"
        val oui = bytes.take(3).joinToString(":") { "%02X".format(it) }
        val locallyAdministered = (bytes[0].toInt() and 0x02) != 0
        val vendor = ouiVendors[oui]
        return when {
            vendor != null -> "الشركة المصنّعة (OUI $oui): $vendor"
            locallyAdministered -> "عنوان عشوائي/خاص (خصوصية الهاتف غالباً) — لا شركة معروفة"
            else -> "شركة غير موجودة في القائمة المحلية (OUI $oui)"
        }
    }

    /**
     * Router web panels are opened over plain HTTP on the LAN on purpose:
     * many home routers redirect http -> https with a legacy TLS version /
     * cipher that modern WebView rejects (ERR_SSL_VERSION_OR_CIPHER_MISMATCH),
     * which left the panel unreachable. Cleartext is already allowed in the
     * manifest; the panel is a private-LAN address the user typed/confirmed.
     */
    fun routerPanelHttpUrl(host: String, port: Int): String {
        val cleanHost = host.trim().trim('[', ']')
        val hostPart = if (cleanHost.contains(':')) "[$cleanHost]" else cleanHost
        // 443 is the HTTPS port; the HTTP panel lives on 80.
        val portPart = if (port <= 0 || port == 80 || port == 443) "" else ":$port"
        return "http://$hostPart$portPart"
    }

    /** Rewrite an https:// router-panel URL back to http://, or null if not https. */
    fun downgradeHttpsToHttp(url: String): String? = rewriteScheme(url, from = "https", to = "http")

    /** Rewrite an http:// router-panel URL to https:// (fallback only), or null if not http. */
    fun upgradeHttpToHttps(url: String): String? = rewriteScheme(url, from = "http", to = "https")

    private fun rewriteScheme(url: String, from: String, to: String): String? {
        val uri = runCatching { java.net.URI(url.trim()) }.getOrNull() ?: return null
        if (!uri.scheme.equals(from, ignoreCase = true)) return null
        val host = uri.host ?: return null
        val hostPart = if (host.contains(':')) "[$host]" else host
        val port = when {
            uri.port == -1 -> -1
            to == "http" && uri.port == 443 -> -1
            to == "http" && uri.port == 8443 -> 8080
            to == "https" && uri.port == 80 -> -1
            to == "https" && uri.port == 8080 -> 8443
            else -> uri.port
        }
        val portPart = if (port == -1) "" else ":$port"
        val path = uri.rawPath.orEmpty().ifBlank { "/" }
        val query = uri.rawQuery?.let { "?$it" }.orEmpty()
        val fragment = uri.rawFragment?.let { "#$it" }.orEmpty()
        return "$to://$hostPart$portPart$path$query$fragment"
    }
}
