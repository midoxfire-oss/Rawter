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

    @Test
    fun parseCentralResponse_readsPhoneAndUnset() {
        assertEquals(
            "201012345678",
            SupportContact.parseCentralResponse(
                "{\"phone\":\"+20 101-234-5678\",\"updatedAt\":\"2026-12-30T00:00:00Z\"}"
            )?.phoneDigits
        )
        // Explicit unset is a valid response with null phone.
        val unset = SupportContact.parseCentralResponse("{\"phone\":null,\"updatedAt\":null}")
        assertTrue(unset != null && unset.phoneDigits == null)
        assertTrue(
            SupportContact.parseCentralResponse("{ \"phone\" : \"\" }")?.phoneDigits == null
        )
    }

    @Test
    fun parseCentralResponse_rejectsBadJsonAndInvalidPhone() {
        assertNull(SupportContact.parseCentralResponse("not json"))
        assertNull(SupportContact.parseCentralResponse("{}"))
        assertNull(SupportContact.parseCentralResponse("{\"phone\":123}"))
        // Present but invalid (no country code): keep cache, do not accept.
        assertNull(SupportContact.parseCentralResponse("{\"phone\":\"01012345678\"}"))
    }

    @Test
    fun resolveCentralPhone_fetchWinsFailureKeepsCache() {
        val fetched = SupportContact.parseCentralResponse("{\"phone\":\"+966501234567\"}")
        assertEquals("966501234567", SupportContact.resolveCentralPhone(fetched, "201012345678"))
        // Failed fetch keeps the cached number (offline).
        assertEquals("201012345678", SupportContact.resolveCentralPhone(null, "201012345678"))
        assertNull(SupportContact.resolveCentralPhone(null, ""))
        // Explicit central unset clears even a cached number.
        val unset = SupportContact.parseCentralResponse("{\"phone\":null}")
        assertNull(SupportContact.resolveCentralPhone(unset, "201012345678"))
    }
}
