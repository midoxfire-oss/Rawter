package com.example.data.network

import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceSource

data class DriverCapabilities(
    val supportsDeviceList: Boolean,
    val supportsUsageCounters: Boolean,
    val supportsSpeedLimit: Boolean,
    val supportsBlockDevice: Boolean,
    val supportsReboot: Boolean = false,
    val supportsHardenServices: Boolean = false,
    val modeLabel: String,
)

data class RemoteDevice(
    val deviceKey: String,
    val ipAddress: String,
    val macAddress: String,
    val hostname: String,
    val isOnline: Boolean,
    val rxBytesTotal: Long,
    val txBytesTotal: Long,
    val rxRateKbps: Long,
    val txRateKbps: Long,
    val downloadLimitKbps: Long? = null,
    val uploadLimitKbps: Long? = null,
    val isBlocked: Boolean? = null,
    val source: DeviceSource,
)

sealed class DriverResult<out T> {
    data class Success<T>(val data: T, val message: String = "") : DriverResult<T>()
    data class Failure(val message: String) : DriverResult<Nothing>()
}

data class RouterWifiCredentials(
    val routerName: String,
    val wifiSsid: String,
    val wifiPassword: String,
)

interface RouterDriver {
    val capabilities: DriverCapabilities

    suspend fun testConnection(): DriverResult<String>

    suspend fun fetchDevices(): DriverResult<List<RemoteDevice>>

    suspend fun applySpeedLimit(
        device: DeviceEntity,
        downloadKbps: Long,
        uploadKbps: Long,
    ): DriverResult<Unit>

    suspend fun setBlocked(
        device: DeviceEntity,
        blocked: Boolean,
    ): DriverResult<Unit>

    suspend fun rebootRouter(): DriverResult<Unit> =
        DriverResult.Failure("إعادة التشغيل عبر API غير مدعومة لهذا النوع؛ استخدم لوحة الراوتر الداخلية.")

    suspend fun hardenServices(): DriverResult<String> =
        DriverResult.Failure("تأمين الخدمات التلقائي مدعوم حالياً عبر MikroTik REST API.")

    suspend fun fetchWifiCredentials(): DriverResult<RouterWifiCredentials> =
        DriverResult.Failure("قراءة اسم وباسورد الواي فاي تلقائياً مدعومة عند ربط MikroTik أو OpenWrt عبر API.")

    suspend fun renameDeviceOnRouter(device: DeviceEntity, newName: String): DriverResult<Unit> =
        DriverResult.Failure("تم حفظ الاسم محلياً داخل التطبيق فقط.")

    suspend fun applyFamilyDns(primaryDns: String, secondaryDns: String): DriverResult<String> =
        DriverResult.Failure("تطبيق DNS العائلي مباشرة عبر API مدعوم لراوترات MikroTik وOpenWrt. لراوترك انسخ العناوين وأضفها في لوحة الراوتر.")
}
