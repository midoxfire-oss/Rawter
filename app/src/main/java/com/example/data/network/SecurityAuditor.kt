package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.security.SecureRandom
import kotlin.math.log2

enum class FindingSeverity {
    HIGH,
    MEDIUM,
    LOW,
    GOOD,
}

data class PortCheckResult(
    val port: Int,
    val serviceName: String,
    val isOpen: Boolean,
    val severity: FindingSeverity,
    val recommendation: String,
)

data class SecurityAuditReport(
    val targetGateway: String,
    val timestampMs: Long,
    val portResults: List<PortCheckResult>,
) {
    val openRiskyCount: Int
        get() = portResults.count { it.isOpen && (it.severity == FindingSeverity.HIGH || it.severity == FindingSeverity.MEDIUM) }
}

data class HardeningItem(
    val id: String,
    val title: String,
    val description: String,
    val impactPoints: Int,
)

data class PasswordStrength(
    val entropyBits: Int,
    val level: StrengthLevel,
)

enum class StrengthLevel {
    WEAK,
    MEDIUM,
    STRONG,
    VERY_STRONG,
}

object SecurityAuditor {

    private val secureRandom = SecureRandom()

    val hardeningChecklist: List<HardeningItem> = listOf(
        HardeningItem(
            id = "disable_wps",
            title = "تعطيل ميزة WPS تماماً",
            description = "أكثر ثغرة تتيح الدخول السريع على الراوتر المنزلي؛ أوقفها من إعدادات Wireless.",
            impactPoints = 18,
        ),
        HardeningItem(
            id = "wpa2_wpa3",
            title = "تفعيل التشفير WPA2-AES أو WPA3",
            description = "تأكد من إيقاف WEP وTKIP وتفعيل AES أو WPA3-SAE فقط.",
            impactPoints = 16,
        ),
        HardeningItem(
            id = "admin_password",
            title = "تغيير كلمة مرور صفحة الراوتر (admin)",
            description = "استخدم كلمة مرور قوية مختلفة عن كلمة مرور الواي فاي لمنع تغيير الإعدادات.",
            impactPoints = 16,
        ),
        HardeningItem(
            id = "strong_wifi_pw",
            title = "كلمة مرور واي فاي طويلة (16+ حرف)",
            description = "استخدم أحرف كبيرة وصغيرة وأرقام ورموز وتجنب أرقام الهواتف أو الأسماء.",
            impactPoints = 14,
        ),
        HardeningItem(
            id = "disable_remote_wan",
            title = "إغلاق الإدارة عن بُعد (Remote WAN)",
            description = "امنع فتح صفحة إدارة الراوتر من خارج الشبكة المنزلية.",
            impactPoints = 12,
        ),
        HardeningItem(
            id = "disable_upnp",
            title = "تعطيل UPnP عند عدم الحاجة",
            description = "يمنع التطبيقات أو الأجهزة المصابة من فتح منافذ تلقائياً في الراوتر.",
            impactPoints = 8,
        ),
        HardeningItem(
            id = "firmware_update",
            title = "تحديث نظام الراوتر (Firmware)",
            description = "التحديثات تغلق الثغرات الأمنية المعروفة في الراوتر.",
            impactPoints = 8,
        ),
        HardeningItem(
            id = "guest_isolation",
            title = "عزل شبكة الضيوف (Guest / AP Isolation)",
            description = "أعطِ الضيوف شبكة منفصلة حتى لا يصلوا لأجهزتك الخاصة.",
            impactPoints = 8,
        ),
    )

    private data class PortSpec(
        val port: Int,
        val name: String,
        val openSeverity: FindingSeverity,
        val openAdvice: String,
        val closedAdvice: String,
    )

    private val gatewaySpecs = listOf(
        PortSpec(
            port = 23,
            name = "Telnet",
            openSeverity = FindingSeverity.HIGH,
            openAdvice = "منفذ Telnet غير مشفّر ومفتوح! عطّله فوراً من إعدادات خدمات الراوتر.",
            closedAdvice = "مغلق — ممتاز.",
        ),
        PortSpec(
            port = 21,
            name = "FTP",
            openSeverity = FindingSeverity.MEDIUM,
            openAdvice = "منفذ FTP غير مشفّر مفتوح؛ أوقفه إذا لم تكن تستخدم مشاركة ملفات على الراوتر.",
            closedAdvice = "مغلق — جيد.",
        ),
        PortSpec(
            port = 7547,
            name = "TR-069 (CWMP)",
            openSeverity = FindingSeverity.MEDIUM,
            openAdvice = "منفذ إدارة المزود مفتوح على الشبكة المحلية؛ يُفضل التحقق من صلاحيات الوصول أو التحديث.",
            closedAdvice = "مغلق محلياً — جيد.",
        ),
        PortSpec(
            port = 8728,
            name = "MikroTik API",
            openSeverity = FindingSeverity.MEDIUM,
            openAdvice = "منفذ API غير مشفّر؛ فعّل API-SSL (8729) أو قيّد العناوين المسموحة في IP Services.",
            closedAdvice = "مغلق — جيد.",
        ),
        PortSpec(
            port = 22,
            name = "SSH",
            openSeverity = FindingSeverity.LOW,
            openAdvice = "مفتوح: تأكد من كلمة مرور قوية أو مفاتيح SSH وتعطيله إن لم تستخدمه.",
            closedAdvice = "مغلق — جيد.",
        ),
        PortSpec(
            port = 80,
            name = "HTTP Admin",
            openSeverity = FindingSeverity.LOW,
            openAdvice = "لوحة الإدارة تعمل بدون تشفير (HTTP)؛ فعّل HTTPS إن كان الراوتر يدعمه.",
            closedAdvice = "مغلق — ممتاز.",
        ),
        PortSpec(
            port = 443,
            name = "HTTPS Admin",
            openSeverity = FindingSeverity.GOOD,
            openAdvice = "الاتصال المشفّر (HTTPS) متاح لإدارة الراوتر بأمان.",
            closedAdvice = "غير متاح؛ يُنصح بتفعيله إن كان راوترك يدعمه.",
        ),
    )

    /**
     * Checks common service/management ports strictly against the user's own local private LAN gateway.
     */
    suspend fun auditLocalGateway(gatewayIp: String): Result<SecurityAuditReport> = withContext(Dispatchers.IO) {
        val cleanIp = gatewayIp.trim()
        if (!RouterProbe.isPrivateLanHost(cleanIp)) {
            return@withContext Result.failure(
                IllegalArgumentException("الفحص مقتصر على عنوان الراوتر المحلي الخاص بك فقط (مثل 192.168.1.1)")
            )
        }
        val results = coroutineScope {
            gatewaySpecs.map { spec ->
                async {
                    val isOpen = isTcpPortOpen(cleanIp, spec.port, 350)
                    PortCheckResult(
                        port = spec.port,
                        serviceName = spec.name,
                        isOpen = isOpen,
                        severity = if (isOpen) spec.openSeverity else FindingSeverity.GOOD,
                        recommendation = if (isOpen) spec.openAdvice else spec.closedAdvice,
                    )
                }
            }.awaitAll()
        }
        Result.success(
            SecurityAuditReport(
                targetGateway = cleanIp,
                timestampMs = System.currentTimeMillis(),
                portResults = results,
            )
        )
    }

    private fun isTcpPortOpen(host: String, port: Int, timeoutMs: Int): Boolean {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)
    }

    fun generateStrongPassword(
        length: Int = 18,
        includeUpper: Boolean = true,
        includeLower: Boolean = true,
        includeDigits: Boolean = true,
        includeSymbols: Boolean = true,
    ): String {
        val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val lower = "abcdefghijkmnopqrstuvwxyz"
        val digits = "23456789"
        val symbols = "!@#$%^&*-_+="

        val selectedPools = buildList {
            if (includeUpper) add(upper)
            if (includeLower) add(lower)
            if (includeDigits) add(digits)
            if (includeSymbols) add(symbols)
        }.ifEmpty { listOf(upper, lower, digits) }

        val fullPool = selectedPools.joinToString("")
        val targetLen = length.coerceIn(10, 32)
        val chars = mutableListOf<Char>()

        // Guarantee at least one char from each selected character class
        selectedPools.forEach { pool ->
            if (chars.size < targetLen) {
                chars.add(pool[secureRandom.nextInt(pool.length)])
            }
        }
        while (chars.size < targetLen) {
            chars.add(fullPool[secureRandom.nextInt(fullPool.length)])
        }
        // Fisher-Yates shuffle with SecureRandom
        for (i in chars.lastIndex downTo 1) {
            val j = secureRandom.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return chars.joinToString("")
    }

    fun evaluatePasswordStrength(password: String): PasswordStrength {
        if (password.isEmpty()) return PasswordStrength(0, StrengthLevel.WEAK)
        var pool = 0
        if (password.any { it.isLowerCase() }) pool += 26
        if (password.any { it.isUpperCase() }) pool += 26
        if (password.any { it.isDigit() }) pool += 10
        if (password.any { !it.isLetterOrDigit() }) pool += 32
        val entropy = if (pool > 0) (password.length * log2(pool.toDouble())).toInt() else 0
        val level = when {
            entropy >= 80 && password.length >= 14 -> StrengthLevel.VERY_STRONG
            entropy >= 60 && password.length >= 12 -> StrengthLevel.STRONG
            entropy >= 40 -> StrengthLevel.MEDIUM
            else -> StrengthLevel.WEAK
        }
        return PasswordStrength(entropyBits = entropy, level = level)
    }

    fun computeScore(
        completedChecklistIds: Set<String>,
        report: SecurityAuditReport?,
        useHttpsInConfig: Boolean,
        untrustedOnlineCount: Int,
    ): Int {
        val checklistTotal = hardeningChecklist.sumOf { it.impactPoints }
        val checklistDone = hardeningChecklist
            .filter { it.id in completedChecklistIds }
            .sumOf { it.impactPoints }
        var score = ((checklistDone.toDouble() / checklistTotal.coerceAtLeast(1).toDouble()) * 60.0).toInt()

        // Up to 20 pts from real port audit
        if (report != null) {
            var portPts = 20
            report.portResults.forEach { res ->
                if (res.isOpen) {
                    when (res.severity) {
                        FindingSeverity.HIGH -> portPts -= 12
                        FindingSeverity.MEDIUM -> portPts -= 5
                        FindingSeverity.LOW -> portPts -= 2
                        FindingSeverity.GOOD -> Unit
                    }
                }
            }
            score += portPts.coerceIn(0, 20)
        } else {
            score += 8 // neutral baseline before running audit
        }

        // Up to 10 pts for HTTPS config
        if (useHttpsInConfig) score += 10

        // Up to 10 pts for all connected devices being named/trusted
        score += when {
            untrustedOnlineCount == 0 -> 10
            untrustedOnlineCount <= 2 -> 5
            else -> 0
        }

        return score.coerceIn(0, 100)
    }
}
