package com.example

import com.example.data.network.LegacyRouterProxy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyRouterProxyTest {
    private val host = "192.168.1.1"
    private val origin = "http://127.0.0.1:54321"

    @Test
    fun rewriteLocation_absoluteHttps() {
        assertEquals(
            "$origin/login.html",
            LegacyRouterProxy.rewriteLocation("https://192.168.1.1/login.html", host, origin),
        )
        assertEquals(
            "$origin/a?b=1",
            LegacyRouterProxy.rewriteLocation("http://192.168.1.1:80/a?b=1", host, origin),
        )
        assertEquals(
            "$origin/x",
            LegacyRouterProxy.rewriteLocation("//192.168.1.1/x", host, origin),
        )
    }

    @Test
    fun rewriteLocation_leavesRelativeAndForeign() {
        assertEquals("/login.html", LegacyRouterProxy.rewriteLocation("/login.html", host, origin))
        assertEquals(
            "https://example.com/x",
            LegacyRouterProxy.rewriteLocation("https://example.com/x", host, origin),
        )
        // A different LAN host must not be rewritten to this router's proxy.
        assertEquals(
            "https://192.168.1.2/x",
            LegacyRouterProxy.rewriteLocation("https://192.168.1.2/x", host, origin),
        )
    }

    @Test
    fun stripCookieAttributes() {
        assertEquals(
            "session=abc; Path=/",
            LegacyRouterProxy.stripCookieAttributes(
                "session=abc; Domain=192.168.1.1; Path=/; Secure; SameSite=Lax",
            ),
        )
    }

    @Test
    fun rewriteBodyUrls() {
        val html = """<a href="https://192.168.1.1/status">s</a><img src="//192.168.1.1/logo.png">"""
        val out = LegacyRouterProxy.rewriteBodyUrls(html, host, origin)
        assertTrue(out.contains("""href="$origin/status""""))
        assertTrue(out.contains("""src="//127.0.0.1:54321/logo.png""""))
        assertFalse(out.contains("192.168.1.1"))
    }

    @Test
    fun rewriteBodyUrls_escapedJs() {
        val js = """var u="https:\/\/192.168.1.1\/api";"""
        val out = LegacyRouterProxy.rewriteBodyUrls(js, host, origin)
        assertFalse(out.contains("192.168.1.1"))
        assertTrue(out.contains("""http:\/\/127.0.0.1:54321\/api"""))
    }

    @Test
    fun isTextual() {
        assertTrue(LegacyRouterProxy.isTextual("text/html; charset=utf-8"))
        assertTrue(LegacyRouterProxy.isTextual("application/javascript"))
        assertFalse(LegacyRouterProxy.isTextual("image/png"))
        assertFalse(LegacyRouterProxy.isTextual(""))
    }
}
