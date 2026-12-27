package com.example.data.network

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import java.security.Security
import java.security.cert.X509Certificate
import java.util.UUID
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.bouncycastle.jsse.provider.BouncyCastleJsseProvider

/**
 * Local reverse proxy for router panels that force HTTPS with legacy TLS
 * (TLS 1.0 / RC4 / 3DES / small keys) which Android WebView refuses with
 * ERR_SSL_VERSION_OR_CIPHER_MISMATCH, and which offer no HTTP panel and no
 * setting to disable the http -> https redirect.
 *
 * The WebView talks plain HTTP to 127.0.0.1 (loopback only, random port,
 * random token cookie); this proxy talks to the router itself with a TLS
 * client that enables every protocol/cipher it supports:
 *   1. platform TLS (Conscrypt) with TLSv1/TLSv1.1 re-enabled,
 *   2. BouncyCastle JSSE (SSLv3/TLS1.0/TLS1.1 and 3DES-era suites, e.g.
 *      WE ZTE/Huawei panels),
 *   3. plain HTTP as a last resort (rejected if it only redirects to https).
 *
 * Only ever proxies to the one private-LAN router host it was created for.
 * The router certificate is self-signed, so it is accepted for that host
 * only, exactly like the WebView panel already did.
 */
class LegacyRouterProxy(
    private val routerHost: String,
    private val routerPort: Int = 443,
) {
    @Volatile
    var lastTransport: String? = null
        private set

    private val token: String = UUID.randomUUID().toString().replace("-", "")
    private val executor = Executors.newCachedThreadPool { runnable ->
        Thread(runnable, "legacy-router-proxy").apply { isDaemon = true }
    }

    @Volatile
    private var running = false
    private var serverSocket: ServerSocket? = null

    @Volatile
    private var preferredTransport: String? = null

    private val proxyOrigin: String
        get() = "http://127.0.0.1:${serverSocket?.localPort ?: 0}"

    /** Starts the loopback server and returns the URL to load in the WebView. */
    @Synchronized
    fun start(): String {
        if (!running) {
            val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
            serverSocket = server
            running = true
            executor.execute {
                while (running) {
                    val client = try {
                        server.accept()
                    } catch (_: Exception) {
                        break
                    }
                    executor.execute { handle(client) }
                }
            }
        }
        return "$proxyOrigin/?_rp=$token"
    }

    /** Proxy URL for a router path, for navigations that escape rewriting. */
    fun urlFor(pathAndQuery: String): String {
        val path = pathAndQuery.ifBlank { "/" }
        val separator = if (path.contains('?')) "&" else "?"
        return "$proxyOrigin$path${separator}_rp=$token"
    }

    @Synchronized
    fun stop() {
        running = false
        runCatching { serverSocket?.close() }
        serverSocket = null
        executor.shutdownNow()
    }

    // ------------------------------------------------------------------ HTTP

    private data class Request(
        val method: String,
        val path: String,
        val headers: List<Pair<String, String>>,
        val body: ByteArray,
        val tokenInQuery: Boolean,
    )

    private data class Response(
        val statusLine: String,
        val statusCode: Int,
        val headers: List<Pair<String, String>>,
        val body: ByteArray,
    )

    private fun handle(client: Socket) {
        try {
            client.soTimeout = 30_000
            val input = BufferedInputStream(client.getInputStream())
            val request = readRequest(input) ?: return
            val output = client.getOutputStream()
            if (!isAuthorized(request)) {
                writeSimple(output, 404, "Not Found", "text/plain", "not found".toByteArray())
                return
            }
            val errors = mutableListOf<String>()
            val transports = orderedTransports()
            for (transport in transports) {
                try {
                    val response = forward(transport, request)
                    preferredTransport = transport
                    lastTransport = transport
                    writeResponse(output, request, response)
                    return
                } catch (e: Exception) {
                    errors += "$transport: ${e.javaClass.simpleName}: ${e.message ?: ""}"
                    if (preferredTransport == transport) preferredTransport = null
                }
            }
            writeSimple(
                output,
                502,
                "Bad Gateway",
                "text/html; charset=utf-8",
                diagnosticPage(errors).toByteArray(StandardCharsets.UTF_8),
            )
        } catch (_: Exception) {
            // Client went away or sent garbage; nothing useful to send back.
        } finally {
            runCatching { client.close() }
        }
    }

    private fun isAuthorized(request: Request): Boolean {
        if (request.tokenInQuery) return true
        val cookie = request.headers.firstOrNull { it.first.equals("Cookie", true) }?.second ?: return false
        return cookie.split(';').any { it.trim() == "rp_token=$token" }
    }

    private fun readRequest(input: BufferedInputStream): Request? {
        val headerBlock = readHeaderBlock(input) ?: return null
        val lines = headerBlock.split("\r\n")
        val first = lines.firstOrNull()?.split(' ') ?: return null
        if (first.size < 2) return null
        val method = first[0].uppercase()
        var rawPath = first[1]
        // Absolute-form (http://127.0.0.1:port/path) -> origin-form.
        if (rawPath.startsWith("http://", true) || rawPath.startsWith("https://", true)) {
            val afterHost = rawPath.indexOf('/', rawPath.indexOf("://") + 3)
            rawPath = if (afterHost >= 0) rawPath.substring(afterHost) else "/"
        }
        val headers = lines.drop(1).mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
        }
        val tokenInQuery = rawPath.contains("_rp=$token")
        val path = stripTokenParam(rawPath)
        val contentLength = headers.firstOrNull { it.first.equals("Content-Length", true) }
            ?.second?.toIntOrNull() ?: 0
        val chunked = headers.any {
            it.first.equals("Transfer-Encoding", true) && it.second.contains("chunked", true)
        }
        val body = when {
            chunked -> readChunked(input)
            contentLength > 0 -> readExactly(input, contentLength.coerceAtMost(MAX_BODY_BYTES))
            else -> ByteArray(0)
        }
        return Request(method, path.ifBlank { "/" }, headers, body, tokenInQuery)
    }

    private fun stripTokenParam(path: String): String {
        if (!path.contains("_rp=")) return path
        val q = path.indexOf('?')
        if (q < 0) return path
        val base = path.substring(0, q)
        val params = path.substring(q + 1).split('&')
            .filter { it.isNotBlank() && !it.startsWith("_rp=") }
        return if (params.isEmpty()) base.ifBlank { "/" } else base + "?" + params.joinToString("&")
    }

    private fun forward(transport: String, request: Request): Response {
        val socket = connect(transport)
        try {
            socket.soTimeout = 25_000
            val out = socket.getOutputStream()
            val head = StringBuilder()
            head.append("${request.method} ${request.path} HTTP/1.1\r\n")
            head.append("Host: ${hostHeader(transport)}\r\n")
            head.append("Connection: close\r\n")
            head.append("Accept-Encoding: identity\r\n")
            for ((name, value) in request.headers) {
                when (name.lowercase()) {
                    "host", "connection", "accept-encoding", "content-length",
                    "transfer-encoding", "upgrade", "proxy-connection",
                    "proxy-authorization", "keep-alive" -> Unit
                    "referer", "origin" ->
                        head.append("$name: ${rewriteToRouter(value)}\r\n")
                    "cookie" -> {
                        val cleaned = value.split(';')
                            .map { it.trim() }
                            .filter { it.isNotBlank() && !it.startsWith("rp_token=") }
                            .joinToString("; ")
                        if (cleaned.isNotBlank()) head.append("Cookie: $cleaned\r\n")
                    }
                    else -> head.append("$name: $value\r\n")
                }
            }
            if (request.body.isNotEmpty() || request.method in setOf("POST", "PUT", "PATCH")) {
                head.append("Content-Length: ${request.body.size}\r\n")
            }
            head.append("\r\n")
            out.write(head.toString().toByteArray(StandardCharsets.ISO_8859_1))
            if (request.body.isNotEmpty()) out.write(request.body)
            out.flush()

            val input = BufferedInputStream(socket.getInputStream())
            val response = readResponse(input, request.method)
            if (transport == TRANSPORT_PLAIN) {
                val location = response.headers
                    .firstOrNull { it.first.equals("Location", true) }?.second.orEmpty()
                if (location.startsWith("https://", true)) {
                    throw IllegalStateException(
                        "HTTP panel only redirects to https ($location)",
                    )
                }
            }
            return response
        } finally {
            runCatching { socket.close() }
        }
    }

    private fun hostHeader(transport: String): String {
        val port = if (transport == TRANSPORT_PLAIN) 80 else routerPort
        val isDefault = (transport == TRANSPORT_PLAIN && port == 80) ||
            (transport != TRANSPORT_PLAIN && port == 443)
        return if (isDefault) routerHost else "$routerHost:$port"
    }

    private fun rewriteToRouter(value: String): String =
        value.replace(proxyOrigin, "https://$routerHost")

    private fun readResponse(input: BufferedInputStream, method: String): Response {
        val headerBlock = readHeaderBlock(input)
            ?: throw IllegalStateException("router closed connection without a response")
        val lines = headerBlock.split("\r\n")
        val statusLine = lines.firstOrNull().orEmpty()
        val statusCode = statusLine.split(' ').getOrNull(1)?.toIntOrNull()
            ?: throw IllegalStateException("bad status line: $statusLine")
        val headers = lines.drop(1).mapNotNull { line ->
            val idx = line.indexOf(':')
            if (idx <= 0) null else line.substring(0, idx).trim() to line.substring(idx + 1).trim()
        }
        var body = when {
            method == "HEAD" || statusCode in 100..199 || statusCode == 204 || statusCode == 304 ->
                ByteArray(0)
            headers.any {
                it.first.equals("Transfer-Encoding", true) && it.second.contains("chunked", true)
            } -> readChunked(input)
            else -> {
                val length = headers.firstOrNull { it.first.equals("Content-Length", true) }
                    ?.second?.toIntOrNull()
                if (length != null) {
                    readExactly(input, length.coerceAtMost(MAX_BODY_BYTES))
                } else {
                    readToEnd(input)
                }
            }
        }
        if (headers.any {
                it.first.equals("Content-Encoding", true) && it.second.contains("gzip", true)
            } && body.isNotEmpty()
        ) {
            body = runCatching {
                GZIPInputStream(body.inputStream()).readBytes()
            }.getOrDefault(body)
        }
        return Response(statusLine, statusCode, headers, body)
    }

    private fun writeResponse(output: OutputStream, request: Request, response: Response) {
        val contentType = response.headers
            .firstOrNull { it.first.equals("Content-Type", true) }?.second.orEmpty()
        var body = response.body
        if (isTextual(contentType) && body.isNotEmpty()) {
            // ISO-8859-1 round-trip preserves every byte (legacy Arabic
            // encodings included); only ASCII URLs are replaced.
            val text = String(body, StandardCharsets.ISO_8859_1)
            body = rewriteBodyUrls(text, routerHost, proxyOrigin)
                .toByteArray(StandardCharsets.ISO_8859_1)
        }
        val head = StringBuilder()
        head.append("HTTP/1.1 ${response.statusCode} ${reasonPhrase(response.statusLine)}\r\n")
        for ((name, value) in response.headers) {
            when (name.lowercase()) {
                "connection", "transfer-encoding", "content-length", "content-encoding",
                "strict-transport-security", "content-security-policy",
                "content-security-policy-report-only", "keep-alive" -> Unit
                "location" -> head.append("Location: ${rewriteLocation(value, routerHost, proxyOrigin)}\r\n")
                "set-cookie" -> head.append("Set-Cookie: ${stripCookieAttributes(value)}\r\n")
                else -> head.append("$name: $value\r\n")
            }
        }
        if (request.tokenInQuery) {
            head.append("Set-Cookie: rp_token=$token; Path=/; HttpOnly\r\n")
        }
        head.append("Content-Length: ${body.size}\r\n")
        head.append("Connection: close\r\n\r\n")
        output.write(head.toString().toByteArray(StandardCharsets.ISO_8859_1))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    private fun writeSimple(
        output: OutputStream,
        code: Int,
        reason: String,
        contentType: String,
        body: ByteArray,
    ) {
        val head = "HTTP/1.1 $code $reason\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray(StandardCharsets.ISO_8859_1))
        output.write(body)
        output.flush()
    }

    private fun diagnosticPage(errors: List<String>): String {
        val items = errors.joinToString("") { "<li dir=\"ltr\" style=\"text-align:left\">${escapeHtml(it)}</li>" }
        return "<html dir=\"rtl\" lang=\"ar\"><head><meta charset=\"utf-8\">" +
            "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\"></head>" +
            "<body style=\"font-family:sans-serif;padding:24px;line-height:1.7\">" +
            "<h3>تعذّر فتح لوحة الراوتر حتى بوضع التوافق القديم</h3>" +
            "<p>جرّب التطبيق الاتصال بالراوتر ($routerHost) بتشفير قديم وحديث ولم ينجح. " +
            "ابعت صورة الشاشة دي عشان نعرف نوع التشفير بالظبط:</p>" +
            "<ul>$items</ul>" +
            "<p>بدائل: افتح عنوان الراوتر من متصفح الهاتف، أو جرّب منفذًا آخر للوحة " +
            "(8080 أو 8443) من إعدادات الراوتر في التطبيق إن كان راوترك يستخدمه. " +
            "ولو الراوتر من WE (ZTE أو Huawei) ابعت موديله من الملصق اللي وراه مع الصورة.</p>" +
            "</body></html>"
    }

    // ------------------------------------------------------------- transports

    private fun orderedTransports(): List<String> {
        val all = listOf(TRANSPORT_PLATFORM, TRANSPORT_BOUNCY, TRANSPORT_PLAIN)
        val preferred = preferredTransport ?: return all
        return listOf(preferred) + all.filter { it != preferred }
    }

    private fun connect(transport: String): Socket {
        return when (transport) {
            TRANSPORT_PLAIN -> Socket().apply {
                connect(InetSocketAddress(routerHost, 80), CONNECT_TIMEOUT_MS)
            }
            TRANSPORT_BOUNCY -> tlsSocket(bouncyContext())
            else -> tlsSocket(platformContext())
        }
    }

    private fun tlsSocket(context: SSLContext): Socket {
        val socket = context.socketFactory.createSocket() as SSLSocket
        // Enable everything the provider still implements: TLSv1/TLSv1.1 and
        // legacy suites are disabled by default but often still present.
        runCatching {
            socket.enabledProtocols = socket.supportedProtocols
                .filter { it.startsWith("TLS", true) || it.startsWith("SSL", true) }
                .toTypedArray()
        }
        runCatching { socket.enabledCipherSuites = socket.supportedCipherSuites }
        runCatching {
            val params = socket.sslParameters
            params.serverNames = emptyList()
            params.endpointIdentificationAlgorithm = null
            socket.sslParameters = params
        }
        socket.connect(InetSocketAddress(routerHost, routerPort), CONNECT_TIMEOUT_MS)
        socket.soTimeout = 20_000
        socket.startHandshake()
        return socket
    }

    private fun platformContext(): SSLContext =
        SSLContext.getInstance("TLS").apply { init(null, arrayOf(trustAll), SecureRandom()) }

    private fun bouncyContext(): SSLContext {
        ensureBouncyProviders()
        return SSLContext.getInstance("TLS", "BCJSSE").apply {
            init(null, arrayOf(trustAll), SecureRandom())
        }
    }

    // --------------------------------------------------------------- IO utils

    private fun readHeaderBlock(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        var matched = 0
        val terminator = byteArrayOf(13, 10, 13, 10)
        while (buffer.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) break
            buffer.write(b)
            matched = if (b.toByte() == terminator[matched]) matched + 1 else {
                if (b.toByte() == terminator[0]) 1 else 0
            }
            if (matched == terminator.size) {
                return String(buffer.toByteArray(), StandardCharsets.ISO_8859_1)
                    .removeSuffix("\r\n\r\n")
            }
        }
        return if (buffer.size() == 0) null else String(buffer.toByteArray(), StandardCharsets.ISO_8859_1)
    }

    private fun readExactly(input: InputStream, count: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var remaining = count
        while (remaining > 0) {
            val read = input.read(chunk, 0, minOf(chunk.size, remaining))
            if (read == -1) break
            out.write(chunk, 0, read)
            remaining -= read
        }
        return out.toByteArray()
    }

    private fun readToEnd(input: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (out.size() < MAX_BODY_BYTES) {
            val read = input.read(chunk)
            if (read == -1) break
            out.write(chunk, 0, read)
        }
        return out.toByteArray()
    }

    private fun readChunked(input: BufferedInputStream): ByteArray {
        val out = ByteArrayOutputStream()
        while (out.size() < MAX_BODY_BYTES) {
            val sizeLine = readLine(input) ?: break
            val size = sizeLine.substringBefore(';').trim().toIntOrNull(16) ?: break
            if (size == 0) {
                // Trailer headers end with an empty line.
                while (true) {
                    val trailer = readLine(input) ?: break
                    if (trailer.isEmpty()) break
                }
                break
            }
            out.write(readExactly(input, size))
            readLine(input) // CRLF after chunk
        }
        return out.toByteArray()
    }

    private fun readLine(input: InputStream): String? {
        val buffer = ByteArrayOutputStream()
        while (buffer.size() < MAX_HEADER_BYTES) {
            val b = input.read()
            if (b == -1) break
            if (b == '\n'.code) break
            if (b != '\r'.code) buffer.write(b)
        }
        if (buffer.size() == 0) return null
        return String(buffer.toByteArray(), StandardCharsets.ISO_8859_1)
    }

    companion object {
        private const val TRANSPORT_PLATFORM = "platform-tls"
        private const val TRANSPORT_BOUNCY = "bouncycastle-tls"
        private const val TRANSPORT_PLAIN = "plain-http"
        private const val CONNECT_TIMEOUT_MS = 8_000
        private const val MAX_HEADER_BYTES = 64 * 1024
        private const val MAX_BODY_BYTES = 24 * 1024 * 1024

        private val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }

        @Volatile
        private var bouncyReady = false

        @Synchronized
        private fun ensureBouncyProviders() {
            if (bouncyReady) return
            // Android < 12 ships a trimmed "BC" provider; replace it with the
            // full bundled one so BCJSSE finds the legacy algorithms. Added
            // at the end so platform defaults elsewhere are unchanged.
            val existing = Security.getProvider("BC")
            if (existing != null && existing !is BouncyCastleProvider) {
                Security.removeProvider("BC")
            }
            if (Security.getProvider("BC") == null) {
                Security.addProvider(BouncyCastleProvider())
            }
            // BCJSSE honours jdk.tls.disabledAlgorithms, which on some
            // runtimes disables TLSv1/TLSv1.1/3DES even when explicitly
            // enabled on the socket. This proxy only ever talks to the
            // user's own LAN router panel, so clear it before BCJSSE loads.
            try {
                Security.setProperty("jdk.tls.disabledAlgorithms", "")
                Security.setProperty("jdk.certpath.disabledAlgorithms", "")
            } catch (_: Exception) {
                // Best effort; BCJSSE still tries with runtime defaults.
            }
            if (Security.getProvider("BCJSSE") == null) {
                Security.addProvider(BouncyCastleJsseProvider())
            }
            bouncyReady = true
        }

        internal fun isTextual(contentType: String): Boolean {
            val type = contentType.substringBefore(';').trim().lowercase()
            return type.startsWith("text/") ||
                type == "application/javascript" ||
                type == "application/x-javascript" ||
                type == "application/json" ||
                type == "application/xml" ||
                type == "image/svg+xml"
        }

        /** Rewrites an absolute router URL in a Location header to the proxy. */
        internal fun rewriteLocation(location: String, routerHost: String, proxyOrigin: String): String {
            val trimmed = location.trim()
            val hostPattern = Regex.escape(routerHost)
            val absolute = Regex(
                "^(?:https?://|//)$hostPattern(?::\\d+)?(?=/|\\?|#|$)",
                RegexOption.IGNORE_CASE,
            )
            return absolute.replace(trimmed) { proxyOrigin }
        }

        /** Removes attributes that would stop the cookie working over loopback HTTP. */
        internal fun stripCookieAttributes(cookie: String): String =
            cookie.split(';')
                .map { it.trim() }
                .filter { part ->
                    part.isNotBlank() &&
                        !part.startsWith("Domain=", true) &&
                        !part.equals("Secure", true) &&
                        !part.startsWith("SameSite=", true)
                }
                .joinToString("; ")

        /** Rewrites absolute router URLs inside HTML/JS/CSS to the proxy origin. */
        internal fun rewriteBodyUrls(text: String, routerHost: String, proxyOrigin: String): String {
            val hostPattern = Regex.escape(routerHost)
            var result = text
            result = Regex(
                "https?://$hostPattern(?::\\d+)?(?=/|\\?|#|\"|'|\\s|$)",
                RegexOption.IGNORE_CASE,
            ).replace(result) { proxyOrigin }
            result = Regex(
                "//$hostPattern(?::\\d+)?(?=/|\\?|#|\"|'|\\s|$)",
                RegexOption.IGNORE_CASE,
            ).replace(result) { proxyOrigin.removePrefix("http:") }
            // JS-escaped form: https:\/\/192.168.1.1\/...
            result = Regex(
                "https?:\\\\/\\\\/$hostPattern(?::\\d+)?",
                RegexOption.IGNORE_CASE,
            ).replace(result) { proxyOrigin.replace("/", "\\/") }
            return result
        }

        private fun reasonPhrase(statusLine: String): String =
            statusLine.split(' ', limit = 3).getOrNull(2)?.ifBlank { "OK" } ?: "OK"

        private fun escapeHtml(value: String): String = value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }
}
