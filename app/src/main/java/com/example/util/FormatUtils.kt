package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {

    /** Wraps technical LTR tokens (IP, MAC, Mbps) inside Unicode bidi isolate marks for crisp RTL display. */
    fun ltr(text: String): String = "\u2066$text\u2069"

    fun formatBytes(bytes: Long): String {
        val b = bytes.coerceAtLeast(0L).toDouble()
        return when {
            b >= 1024.0 * 1024.0 * 1024.0 -> ltr(String.format(Locale.US, "%.2f GB", b / (1024.0 * 1024.0 * 1024.0)))
            b >= 1024.0 * 1024.0 -> ltr(String.format(Locale.US, "%.1f MB", b / (1024.0 * 1024.0)))
            b >= 1024.0 -> ltr(String.format(Locale.US, "%.0f KB", b / 1024.0))
            else -> ltr("${bytes.coerceAtLeast(0L)} B")
        }
    }

    fun formatMb(mb: Double): String {
        val safe = mb.coerceAtLeast(0.0)
        return if (safe >= 1024.0) {
            ltr(String.format(Locale.US, "%.2f GB", safe / 1024.0))
        } else {
            ltr(String.format(Locale.US, "%.1f MB", safe))
        }
    }

    fun formatQuotaMb(quotaMb: Long): String {
        if (quotaMb <= 0L) return "غير محدود"
        return if (quotaMb % 1024L == 0L) {
            ltr("${quotaMb / 1024L} GB")
        } else if (quotaMb >= 1024L) {
            ltr(String.format(Locale.US, "%.1f GB", quotaMb.toDouble() / 1024.0))
        } else {
            ltr("$quotaMb MB")
        }
    }

    fun formatSpeedKbps(kbps: Long): String {
        if (kbps <= 0L) return "غير محدود"
        return if (kbps >= 1000L) {
            val mbps = kbps.toDouble() / 1000.0
            if (mbps % 1.0 == 0.0) ltr("${mbps.toInt()} Mbps")
            else ltr(String.format(Locale.US, "%.1f Mbps", mbps))
        } else {
            ltr("$kbps Kbps")
        }
    }

    fun formatLiveRate(kbps: Long): String {
        val safe = kbps.coerceAtLeast(0L)
        return if (safe >= 1000L) {
            ltr(String.format(Locale.US, "%.1f Mbps", safe.toDouble() / 1000.0))
        } else {
            ltr("$safe Kbps")
        }
    }

    fun formatTimestamp(ms: Long): String {
        val fmt = SimpleDateFormat("HH:mm • dd/MM", Locale.getDefault())
        return ltr(fmt.format(Date(ms)))
    }
}
