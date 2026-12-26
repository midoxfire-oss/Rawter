package com.example.data.network

import com.example.data.local.DeviceCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.atomic.AtomicInteger

data class ScannedHost(
    val ipAddress: String,
    val macAddress: String = "",
    val hostname: String = "",
    val openPorts: List<Int> = emptyList(),
    val isGateway: Boolean = false,
    val isCurrentDevice: Boolean = false,
    val category: DeviceCategory = DeviceCategory.UNKNOWN,
)

class LanScanner {

    private val probePorts = intArrayOf(80, 443, 22, 53, 8080, 554, 62078, 9100)

    suspend fun scanSubnet(
        networkInfo: LocalNetworkInfo,
        onProgress: (Float) -> Unit,
    ): List<ScannedHost> = withContext(Dispatchers.IO) {
        val prefix = networkInfo.subnetPrefix ?: return@withContext emptyList()
        val arpMap = readArpTable()
        val total = 254
        val done = AtomicInteger(0)
        val semaphore = Semaphore(28)

        val discovered = coroutineScope {
            (1..total).map { octet ->
                async {
                    semaphore.withPermit {
                        val ip = "$prefix.$octet"
                        val isSelf = ip == networkInfo.deviceIp
                        val isGw = ip == networkInfo.gatewayIp
                        val arpMac = arpMap[ip].orEmpty()

                        val reachable = isSelf || isGw || arpMac.isNotEmpty() || isHostAlive(ip)
                        val openPorts = if (reachable && !isSelf) findOpenPorts(ip) else emptyList()
                        val confirmed = isSelf || isGw || arpMac.isNotEmpty() || reachable || openPorts.isNotEmpty()

                        val count = done.incrementAndGet()
                        if (count % 4 == 0 || count == total) {
                            onProgress(count.toFloat() / total.toFloat())
                        }

                        if (!confirmed) return@withPermit null

                        val hostname = if (isSelf) {
                            android.os.Build.MODEL.orEmpty()
                        } else {
                            resolveHostname(ip)
                        }
                        val macFinal = arpMac.ifBlank { readArpTable()[ip].orEmpty() }
                        ScannedHost(
                            ipAddress = ip,
                            macAddress = macFinal,
                            hostname = hostname,
                            openPorts = openPorts,
                            isGateway = isGw,
                            isCurrentDevice = isSelf,
                            category = guessCategory(hostname, openPorts, isGw, isSelf),
                        )
                    }
                }
            }.awaitAll().filterNotNull()
        }

        discovered.sortedWith(
            compareByDescending<ScannedHost> { it.isGateway }
                .thenByDescending { it.isCurrentDevice }
                .thenBy { ipSortKey(it.ipAddress) }
        )
    }

    private fun isHostAlive(ip: String): Boolean {
        return runCatching {
            InetAddress.getByName(ip).isReachable(320)
        }.getOrDefault(false)
    }

    private fun findOpenPorts(ip: String): List<Int> {
        val open = mutableListOf<Int>()
        for (port in probePorts) {
            val ok = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), 160)
                    true
                }
            }.getOrDefault(false)
            if (ok) open.add(port)
        }
        return open
    }

    private fun resolveHostname(ip: String): String {
        return runCatching {
            val addr = InetAddress.getByName(ip)
            val host = addr.canonicalHostName
            if (host.isNullOrBlank() || host == ip) "" else host.substringBefore(".local").take(40)
        }.getOrDefault("")
    }

    private fun readArpTable(): Map<String, String> {
        return runCatching {
            val file = File("/proc/net/arp")
            if (!file.exists() || !file.canRead()) return emptyMap()
            val map = mutableMapOf<String, String>()
            file.readLines().drop(1).forEach { line ->
                val parts = line.trim().split(Regex("\\s+"))
                if (parts.size >= 4) {
                    val ip = parts[0]
                    val mac = parts[3].lowercase()
                    if (mac.matches(Regex("([0-9a-f]{2}:){5}[0-9a-f]{2}")) && mac != "00:00:00:00:00:00") {
                        map[ip] = mac
                    }
                }
            }
            map
        }.getOrDefault(emptyMap())
    }

    private fun guessCategory(
        hostname: String,
        openPorts: List<Int>,
        isGateway: Boolean,
        isSelf: Boolean,
    ): DeviceCategory {
        if (isGateway) return DeviceCategory.ROUTER
        if (isSelf) return DeviceCategory.PHONE
        val lower = hostname.lowercase()
        return when {
            lower.contains("iphone") || lower.contains("android") || lower.contains("galaxy") ||
                lower.contains("redmi") || lower.contains("xiaomi") || lower.contains("pixel") ||
                62078 in openPorts -> DeviceCategory.PHONE
            lower.contains("tv") || lower.contains("roku") || lower.contains("chromecast") ||
                lower.contains("bravia") || lower.contains("webos") || lower.contains("tizen") -> DeviceCategory.TV
            lower.contains("laptop") || lower.contains("desktop") || lower.contains("macbook") ||
                lower.contains("pc") || lower.contains("windows") || 22 in openPorts -> DeviceCategory.PC
            lower.contains("cam") || lower.contains("esp") || lower.contains("tuya") ||
                554 in openPorts || 9100 in openPorts -> DeviceCategory.IOT
            else -> DeviceCategory.UNKNOWN
        }
    }

    private fun ipSortKey(ip: String): Long {
        val parts = ip.split(".")
        if (parts.size != 4) return Long.MAX_VALUE
        return parts.fold(0L) { acc, s -> (acc shl 8) + (s.toLongOrNull() ?: 0L) }
    }
}
