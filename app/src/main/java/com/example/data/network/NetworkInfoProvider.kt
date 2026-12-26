package com.example.data.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.net.Inet4Address

data class LocalNetworkInfo(
    val isWifiConnected: Boolean = false,
    val isNetworkConnected: Boolean = false,
    val ssid: String? = null,
    val hasLocationPermission: Boolean = false,
    val deviceIp: String = "",
    val gatewayIp: String = "",
    val dnsServers: List<String> = emptyList(),
    val linkSpeedMbps: Int = 0,
    val frequencyMhz: Int = 0,
    val rssiDbm: Int = -127,
) {
    val signalPercent: Int
        get() = if (rssiDbm <= -100) 0 else ((rssiDbm + 100) * 2).coerceIn(0, 100)

    val bandLabel: String
        get() = when {
            frequencyMhz in 2400..2500 -> "2.4 GHz"
            frequencyMhz in 4900..5900 -> "5 GHz"
            frequencyMhz >= 5925 -> "6 GHz"
            else -> ""
        }

    val subnetPrefix: String?
        get() {
            val source = gatewayIp.ifBlank { deviceIp }
            val parts = source.split(".")
            return if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
                "${parts[0]}.${parts[1]}.${parts[2]}"
            } else null
        }
}

class NetworkInfoProvider(private val context: Context) {

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED
    }

    @Suppress("DEPRECATION")
    fun readCurrentNetwork(): LocalNetworkInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return LocalNetworkInfo(hasLocationPermission = hasLocationPermission())
        val activeNetwork = cm.activeNetwork
            ?: return LocalNetworkInfo(hasLocationPermission = hasLocationPermission())
        val caps = cm.getNetworkCapabilities(activeNetwork)
            ?: return LocalNetworkInfo(hasLocationPermission = hasLocationPermission())
        val isWifi = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
        val isConnected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        val linkProps = cm.getLinkProperties(activeNetwork)
        val deviceIp = linkProps?.linkAddresses
            ?.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }
            ?.address?.hostAddress.orEmpty()

        val gatewayIpFromRoute = linkProps?.routes
            ?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }
            ?.gateway?.hostAddress.orEmpty()

        val dnsServers = linkProps?.dnsServers
            ?.mapNotNull { (it as? Inet4Address)?.hostAddress }
            .orEmpty()

        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiInfo: WifiInfo? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            (caps.transportInfo as? WifiInfo) ?: if (isWifi) wifiManager?.connectionInfo else null
        } else {
            if (isWifi) wifiManager?.connectionInfo else null
        }

        val dhcpGateway = if (gatewayIpFromRoute.isBlank() && isWifi && wifiManager != null) {
            val gw = wifiManager.dhcpInfo?.gateway ?: 0
            if (gw != 0) intToIp(gw) else ""
        } else {
            gatewayIpFromRoute
        }

        val locGranted = hasLocationPermission()
        val rawSsid = if (locGranted && wifiInfo != null) {
            wifiInfo.ssid?.removePrefix("\"")?.removeSuffix("\"")
                ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
        } else null

        val fallbackGateway = dhcpGateway.ifBlank {
            val parts = deviceIp.split(".")
            if (parts.size == 4 && !deviceIp.startsWith("127.")) "${parts[0]}.${parts[1]}.${parts[2]}.1" else ""
        }

        return LocalNetworkInfo(
            isWifiConnected = isWifi,
            isNetworkConnected = isConnected,
            ssid = rawSsid,
            hasLocationPermission = locGranted,
            deviceIp = deviceIp,
            gatewayIp = fallbackGateway,
            dnsServers = dnsServers,
            linkSpeedMbps = wifiInfo?.linkSpeed?.takeIf { it > 0 } ?: 0,
            frequencyMhz = wifiInfo?.frequency?.takeIf { it > 0 } ?: 0,
            rssiDbm = wifiInfo?.rssi?.takeIf { it in -120..0 } ?: -127,
        )
    }

    private fun intToIp(addr: Int): String =
        "${addr and 0xFF}.${(addr shr 8) and 0xFF}.${(addr shr 16) and 0xFF}.${(addr shr 24) and 0xFF}"
}
