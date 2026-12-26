package com.example.data.network

import com.example.data.local.DeviceEntity
import java.util.Calendar
import java.util.Locale

data class SchedulePreset(
    val id: String,
    val label: String,
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int,
    val endMinute: Int,
    val daysMask: Int,
)

object ScheduleEvaluator {

    const val ALL_DAYS_MASK = 0b1111111 // Sun(0)..Sat(6)

    // Bit indices match Calendar.DAY_OF_WEEK - 1 (Sunday=0, Monday=1, ..., Saturday=6)
    val weekdayShortLabels = listOf("ح", "ن", "ث", "ر", "خ", "ج", "س")

    val presets = listOf(
        SchedulePreset(
            id = "bedtime",
            label = "وقت النوم",
            startHour = 22,
            startMinute = 0,
            endHour = 6,
            endMinute = 0,
            daysMask = ALL_DAYS_MASK,
        ),
        SchedulePreset(
            id = "study",
            label = "وقت المذاكرة",
            startHour = 16,
            startMinute = 0,
            endHour = 19,
            endMinute = 0,
            // Sun..Thu school nights (bits 0,1,2,3,4)
            daysMask = 0b0011111,
        ),
        SchedulePreset(
            id = "late_night",
            label = "بعد منتصف الليل",
            startHour = 0,
            startMinute = 0,
            endHour = 7,
            endMinute = 0,
            daysMask = ALL_DAYS_MASK,
        ),
    )

    fun isDeviceInBlockedWindow(
        device: DeviceEntity,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (!device.scheduleEnabled) return false
        return isInBlockedWindow(
            startHour = device.scheduleStartHour,
            startMinute = device.scheduleStartMinute,
            endHour = device.scheduleEndHour,
            endMinute = device.scheduleEndMinute,
            daysMask = device.scheduleDaysMask,
            nowMillis = nowMillis,
        )
    }

    fun isInBlockedWindow(
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysMask: Int,
        nowMillis: Long = System.currentTimeMillis(),
    ): Boolean {
        if (daysMask == 0) return false
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayBit = (cal.get(Calendar.DAY_OF_WEEK) - 1).coerceIn(0, 6)
        val yesterdayBit = (todayBit + 6) % 7
        val nowMin = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
        val startMin = startHour.coerceIn(0, 23) * 60 + startMinute.coerceIn(0, 59)
        val endMin = endHour.coerceIn(0, 23) * 60 + endMinute.coerceIn(0, 59)

        if (startMin == endMin) return false

        return if (startMin < endMin) {
            // Same-day range (e.g. 16:00 -> 19:00)
            isDayEnabled(daysMask, todayBit) && nowMin >= startMin && nowMin < endMin
        } else {
            // Overnight range (e.g. 22:00 -> 06:00)
            (isDayEnabled(daysMask, todayBit) && nowMin >= startMin) ||
                (isDayEnabled(daysMask, yesterdayBit) && nowMin < endMin)
        }
    }

    fun isDayEnabled(mask: Int, dayBit: Int): Boolean = (mask and (1 shl dayBit)) != 0

    fun toggleDay(mask: Int, dayBit: Int): Int = mask xor (1 shl dayBit)

    fun formatTime(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))
}
