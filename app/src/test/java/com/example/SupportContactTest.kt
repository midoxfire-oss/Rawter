package com.example

import com.example.util.SupportContact
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportContactTest {

    @Test
    fun normalize_stripsFormattingAndPrefixes() {
        assertEquals("201012345678", SupportContact.normalize("+20 101-234-5678"))
        assertEquals("966501234567", SupportContact.normalize("00966 (50) 123.4567"))
        assertEquals("201012345678", SupportContact.normalize("201012345678"))
    }

    @Test
    fun normalize_rejectsEmptyAndInvalid() {
        assertNull(SupportContact.normalize(""))
        assertNull(SupportContact.normalize("   "))
        assertNull(SupportContact.normalize("abc"))
        assertNull(SupportContact.normalize("+20-abc"))
        // Local number without country code: WhatsApp cannot use it.
        assertNull(SupportContact.normalize("01012345678"))
        assertNull(SupportContact.normalize("123"))
    }

    @Test
    fun whatsAppUrl_hasDigitsAndPrefilledMessage() {
        val url = SupportContact.whatsAppUrl("201012345678")
        assertTrue(url.startsWith("https://wa.me/201012345678?text="))
        assertTrue(url.contains("Router+Pro"))
    }

    @Test
    fun dialUri_isInternational() {
        assertEquals("tel:+966501234567", SupportContact.dialUri("966501234567"))
    }
}
