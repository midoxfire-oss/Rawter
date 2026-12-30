package com.example.util

import java.net.URLEncoder

/**
 * Central support/contact number helpers.
 *
 * The number is owner-controlled centrally (set once in the Marsaa owner
 * panel, served by [CENTRAL_ENDPOINT]); customers cannot edit it and it is
 * never hard-coded here. It must include the country code, e.g. +20… or
 * +966…, because WhatsApp (wa.me) only accepts full international numbers.
 */
object SupportContact {

    /** Public central endpoint: GET -> {"phone": string|null, "updatedAt": string|null} */
    const val CENTRAL_ENDPOINT = "https://nashargroup-200666.ai.studio/api/support-contact"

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

    /** A successfully parsed central response; [phoneDigits] null = owner cleared/unset. */
    class CentralResponse(val phoneDigits: String?)

    /**
     * Parses the central endpoint JSON. Returns null for malformed JSON or a
     * present-but-invalid phone (caller keeps the cached number); a JSON
     * `"phone": null` (or empty string) is a valid "unset" response.
     * Regex-based so unit tests need no Android org.json stub.
     */
    fun parseCentralResponse(json: String): CentralResponse? {
        val m = Regex("\"phone\"\\s*:\\s*(null|\"((?:[^\"\\\\]|\\\\.)*)\")").find(json)
            ?: return null
        if (m.groupValues[1] == "null") return CentralResponse(null)
        val raw = m.groupValues[2].replace("\\/", "/").replace("\\\\", "\\")
        if (raw.isBlank()) return CentralResponse(null)
        val digits = normalize(raw) ?: return null
        return CentralResponse(digits)
    }

    /**
     * Cache-fallback resolution: a valid fetched response wins (including an
     * explicit unset); a failed/invalid fetch (null) keeps the cached number.
     */
    fun resolveCentralPhone(fetched: CentralResponse?, cachedRaw: String): String? =
        if (fetched != null) fetched.phoneDigits else normalize(cachedRaw)

    fun whatsAppUrl(digits: String): String =
        "https://wa.me/$digits?text=" + URLEncoder.encode(WHATSAPP_MESSAGE, "UTF-8")

    fun dialUri(digits: String): String = "tel:+$digits"
}
