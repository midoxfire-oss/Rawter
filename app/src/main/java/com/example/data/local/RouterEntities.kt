package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class RouterType {
    WEB_ONLY,
    MIKROTIK_REST,
    OPENWRT_UBUS,
}

enum class DeviceCategory {
    PHONE,
    PC,
    TV,
    ROUTER,
    IOT,
    UNKNOWN,
}

enum class DeviceSource {
    LAN_SCAN,
    MIKROTIK,
    OPENWRT,
}

enum class EventType {
    SCAN,
    SYNC,
    LIMIT,
    BLOCK,
    UNBLOCK,
    QUOTA_CUT,
    SCHEDULE_CUT,
    RESET,
    ERROR,
}

@Entity(tableName = "devices")
data class DeviceEntity(
    @PrimaryKey val deviceKey: String,
    val ipAddress: String,
    val macAddress: String = "",
    val hostname: String = "",
    val customName: String = "",
    val vendorHint: String = "",
    val isOnline: Boolean = true,
    val isGateway: Boolean = false,
    val isCurrentDevice: Boolean = false,
    val lastSeenMs: Long = System.currentTimeMillis(),
    val rxBytesTotal: Long = 0L,
    val txBytesTotal: Long = 0L,
    val rxRateKbps: Long = 0L,
    val txRateKbps: Long = 0L,
    val downloadLimitKbps: Long = 0L,
    val uploadLimitKbps: Long = 0L,
    val quotaLimitMb: Long = 0L,
    val quotaBaselineBytes: Long = 0L,
    val isBlocked: Boolean = false,
    val autoCutOnQuota: Boolean = true,
    val openPorts: String = "",
    val source: String = DeviceSource.LAN_SCAN.name,
    val category: String = DeviceCategory.UNKNOWN.name,
    val scheduleEnabled: Boolean = false,
    val scheduleLabel: String = "",
    val scheduleStartHour: Int = 22,
    val scheduleStartMinute: Int = 0,
    val scheduleEndHour: Int = 6,
    val scheduleEndMinute: Int = 0,
    val scheduleDaysMask: Int = 127,
    val blockedBySchedule: Boolean = false,
) {
    val displayName: String
        get() = customName.ifBlank {
            hostname.ifBlank {
                when {
                    isGateway -> "بوابة الراوتر"
                    isCurrentDevice -> "جهازك الحالي"
                    vendorHint.isNotBlank() -> vendorHint
                    else -> "جهاز $ipAddress"
                }
            }
        }

    val cycleTotalBytes: Long
        get() = ((rxBytesTotal + txBytesTotal) - quotaBaselineBytes).coerceAtLeast(0L)

    val cycleUsedMb: Double
        get() = cycleTotalBytes.toDouble() / (1024.0 * 1024.0)

    val quotaProgress: Float
        get() = if (quotaLimitMb <= 0L) 0f
        else (cycleUsedMb / quotaLimitMb.toDouble()).toFloat().coerceIn(0f, 1.5f)

    val hasSpeedLimit: Boolean
        get() = downloadLimitKbps > 0L || uploadLimitKbps > 0L

    val hasQuota: Boolean
        get() = quotaLimitMb > 0L

    val categoryEnum: DeviceCategory
        get() = runCatching { DeviceCategory.valueOf(category) }.getOrDefault(DeviceCategory.UNKNOWN)

    val sourceEnum: DeviceSource
        get() = runCatching { DeviceSource.valueOf(source) }.getOrDefault(DeviceSource.LAN_SCAN)
}

@Entity(tableName = "traffic_logs")
data class TrafficSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val deviceKey: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val rxBytes: Long,
    val txBytes: Long,
    val rxRateKbps: Long,
    val txRateKbps: Long,
)

@Entity(tableName = "event_logs")
data class RouterEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val deviceName: String,
    val message: String,
    val type: String = EventType.SCAN.name,
) {
    val typeEnum: EventType
        get() = runCatching { EventType.valueOf(type) }.getOrDefault(EventType.SCAN)
}
