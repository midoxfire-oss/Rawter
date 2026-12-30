package com.example.util

import java.net.URLEncoder

/**
 * Editable support/contact number helpers.
 *
 * The number is entered by the owner in Settings (never hard-coded) and must
 * include the country code, e.g. +20… or +966…, because WhatsApp (wa.me)
 * only accepts full international numbers.
 */
object SupportContact {

    const val WHATSAPP_MESSAGE =
        "السلام عليكم، أحتاج مساعدة في برنامج راوتر برو (Router Pro)."

    /**
     * Normalizes a typed number to international digits only, or null when
     * empty/invalid. Strips spaces, dashes, parentheses and dots; accepts a
     * leading "+" or "00" international prefix.
     */
    fun normalize(raw: String): String? {
        var s = raw.trim().replace(Regex("[\\s\\-().]"), "")
        if (s.isEmpty()) return null
        s = when {
            s.startsWith("+") -> s.drop(1)
            s.startsWith("00") -> s.drop(2)
            else -> s
        }
        if (s.isEmpty() || !s.all { it.isDigit() }) return null
        // Must be a full international number: 7–15 digits, no leading 0
        // (a leading 0 means the country code is missing).
        if (s.length !in 7..15 || s.startsWith("0")) return null
        return s
    }

    fun whatsAppUrl(digits: String): String =
        "https://wa.me/$digits?text=" + URLEncoder.encode(WHATSAPP_MESSAGE, "UTF-8")

    fun dialUri(digits: String): String = "tel:+$digits"
}
