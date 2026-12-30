package com.example.data.repository

import com.example.data.local.CredentialVault
import com.example.data.local.DeviceCategory
import com.example.data.local.DeviceEntity
import com.example.data.local.DeviceSource
import com.example.data.local.EventType
import com.example.data.local.RouterConfig
import com.example.data.local.RouterDao
import com.example.data.local.RouterEventEntity
import com.example.data.local.RouterType
import com.example.data.local.TrafficSnapshotEntity
import com.example.data.network.DriverResult
import com.example.data.network.LanScanner
import com.example.data.network.LocalNetworkInfo
import com.example.data.network.MikroTikRestDriver
import com.example.data.network.NetworkInfoProvider
import com.example.data.network.OpenWrtUbusDriver
import com.example.data.network.RouterDriver
import com.example.data.network.RouterProbe
import com.example.data.network.RouterProbeResult
import com.example.data.network.ScheduleEvaluator
import com.example.data.network.SecurityAuditReport
import com.example.data.network.SecurityAuditor
import com.example.ui.theme.ThemeMode
import com.example.util.FormatUtils
import com.example.util.SupportContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

class RouterRepository(
    private val dao: RouterDao,
    private val vault: CredentialVault,
    private val networkInfoProvider: NetworkInfoProvider,
    private val lanScanner: LanScanner = LanScanner(),
    private val routerProbe: RouterProbe = RouterProbe(),
) {
    val devicesFlow: Flow<List<DeviceEntity>> = dao.observeDevices()
    val eventsFlow: Flow<List<RouterEventEntity>> = dao.observeEvents()
    val configFlow: Flow<RouterConfig> = vault.configFlow

    fun observeDeviceTraffic(deviceKey: String): Flow<List<TrafficSnapshotEntity>> =
        dao.observeDeviceTraffic(deviceKey)

    fun readNetworkInfo(): LocalNetworkInfo = networkInfoProvider.readCurrentNetwork()

    fun hasLocationPermission(): Boolean = networkInfoProvider.hasLocationPermission()

    private suspend fun buildActiveDriver(): RouterDriver? {
        val cfg = vault.configFlow.first()
        if (cfg.gatewayIp.isBlank()) return null
        val password = vault.readPassword()
        return when (cfg.routerType) {
            RouterType.MIKROTIK_REST -> MikroTikRestDriver(cfg, password)
            RouterType.OPENWRT_UBUS -> OpenWrtUbusDriver(cfg, password)
            RouterType.WEB_ONLY -> null
        }
    }

    suspend fun probeRouter(gatewayIp: String, port: Int, useHttps: Boolean): RouterProbeResult =
        routerProbe.probe(gatewayIp, port, useHttps)

    suspend fun saveAndTestConnection(
        gatewayIp: String,
        port: Int,
        useHttps: Boolean,
        routerType: RouterType,
        username: String,
        passwordOrNull: String?,
    ): DriverResult<String> {
        vault.saveConnection(
            gatewayIp = gatewayIp,
            port = port,
            useHttps = useHttps,
            routerType = routerType,
            username = username,
            passwordOrNullIfUnchanged = passwordOrNull,
        )
        if (routerType == RouterType.WEB_ONLY) {
            logEvent("الراوتر", "تم حفظ عنوان البوابة لوضع لوحة الويب", EventType.SYNC)
            return DriverResult.Success("تم حفظ إعدادات الراوتر. يمكنك الآن فتح لوحة الإدارة الداخلية.")
        }
        val driver = buildActiveDriver()
            ?: return DriverResult.Failure("عنوان الراوتر غير مكتمل")
        val res = driver.testConnection()
        when (res) {
            is DriverResult.Success -> logEvent("الراوتر", res.data, EventType.SYNC)
            is DriverResult.Failure -> logEvent("الراوتر", res.message, EventType.ERROR)
        }
        return res
    }

    suspend fun disconnectApi() {
        val cfg = vault.configFlow.first()
        vault.saveConnection(
            gatewayIp = cfg.gatewayIp,
            port = cfg.port,
            useHttps = cfg.useHttps,
            routerType = RouterType.WEB_ONLY,
            username = cfg.username,
            passwordOrNullIfUnchanged = null,
        )
        vault.clearPassword()
        logEvent("الراوتر", "تم فصل الاتصال المباشر بـ API والعودة لوضع الفحص المحلي", EventType.SYNC)
    }

    suspend fun runLanScan(onProgress: (Float) -> Unit): DriverResult<Int> {
        val netInfo = readNetworkInfo()
        if (netInfo.subnetPrefix == null) {
            return DriverResult.Failure("اتصل بشبكة واي فاي أولاً لفحص الأجهزة على الراوتر")
        }
        val scanned = lanScanner.scanSubnet(netInfo, onProgress)
        if (scanned.isEmpty()) {
            return DriverResult.Failure("لم يتم العثور على أجهزة مستجيبة في النطاق المحلي")
        }
        val existingList = dao.getAllDevices()
        val existingByKey = existingList.associateBy { it.deviceKey }
        val existingByIp = existingList.associateBy { it.ipAddress }

        dao.markAllOthersOffline()
        val now = System.currentTimeMillis()
        val merged = scanned.map { host ->
            val key = host.macAddress.ifBlank { host.ipAddress }
            val old = existingByKey[key] ?: existingByIp[host.ipAddress]
            DeviceEntity(
                deviceKey = old?.deviceKey ?: key,
                ipAddress = host.ipAddress,
                macAddress = host.macAddress.ifBlank { old?.macAddress.orEmpty() },
                hostname = host.hostname.ifBlank { old?.hostname.orEmpty() },
                customName = old?.customName.orEmpty(),
                vendorHint = old?.vendorHint.orEmpty(),
                isOnline = true,
                isGateway = host.isGateway,
                isCurrentDevice = host.isCurrentDevice,
                lastSeenMs = now,
                rxBytesTotal = old?.rxBytesTotal ?: 0L,
                txBytesTotal = old?.txBytesTotal ?: 0L,
                rxRateKbps = old?.rxRateKbps ?: 0L,
                txRateKbps = old?.txRateKbps ?: 0L,
                downloadLimitKbps = old?.downloadLimitKbps ?: 0L,
                uploadLimitKbps = old?.uploadLimitKbps ?: 0L,
                quotaLimitMb = old?.quotaLimitMb ?: 0L,
                quotaBaselineBytes = old?.quotaBaselineBytes ?: 0L,
                isBlocked = old?.isBlocked ?: false,
                autoCutOnQuota = old?.autoCutOnQuota ?: true,
                openPorts = host.openPorts.joinToString(","),
                source = old?.source ?: DeviceSource.LAN_SCAN.name,
                category = old?.category?.takeIf { it != DeviceCategory.UNKNOWN.name } ?: host.category.name,
                scheduleEnabled = old?.scheduleEnabled ?: false,
                scheduleLabel = old?.scheduleLabel.orEmpty(),
                scheduleStartHour = old?.scheduleStartHour ?: 22,
                scheduleStartMinute = old?.scheduleStartMinute ?: 0,
                scheduleEndHour = old?.scheduleEndHour ?: 6,
                scheduleEndMinute = old?.scheduleEndMinute ?: 0,
                scheduleDaysMask = old?.scheduleDaysMask ?: ScheduleEvaluator.ALL_DAYS_MASK,
                blockedBySchedule = old?.blockedBySchedule ?: false,
            )
        }
        dao.upsertDevices(merged)
        logEvent("الشبكة المحلية", "تم اكتشاف ${merged.size} جهاز متصل", EventType.SCAN)
        return DriverResult.Success(merged.size, "تم اكتشاف ${merged.size} جهاز على الشبكة")
    }

    suspend fun syncWithRouterApi(): DriverResult<List<String>> {
        val cfg = vault.configFlow.first()
        val driver = buildActiveDriver() ?: return DriverResult.Failure("لا يوجد API مفعّل حالياً")
        val remoteResult = driver.fetchDevices()
        if (remoteResult is DriverResult.Failure) {
            return DriverResult.Failure(remoteResult.message)
        }
        val remotes = (remoteResult as DriverResult.Success).data
        val netInfo = readNetworkInfo()
        val existingByKey = dao.getAllDevices().associateBy { it.deviceKey }
        val now = System.currentTimeMillis()
        val autoCutAlerts = mutableListOf<String>()

        dao.markAllOthersOffline()
        val merged = remotes.map { r ->
            val old = existingByKey[r.deviceKey]
            val rxBytes = if (r.source == DeviceSource.MIKROTIK) r.rxBytesTotal else old?.rxBytesTotal ?: 0L
            val txBytes = if (r.source == DeviceSource.MIKROTIK) r.txBytesTotal else old?.txBytesTotal ?: 0L

            // Handle counter reset on router reboot safely
            val oldBaseline = old?.quotaBaselineBytes ?: 0L
            val safeBaseline = if (rxBytes + txBytes < oldBaseline) 0L else oldBaseline

            var entity = DeviceEntity(
                deviceKey = r.deviceKey,
                ipAddress = r.ipAddress,
                macAddress = r.macAddress.ifBlank { old?.macAddress.orEmpty() },
                hostname = r.hostname.ifBlank { old?.hostname.orEmpty() },
                customName = old?.customName.orEmpty(),
                vendorHint = old?.vendorHint.orEmpty(),
                isOnline = r.isOnline,
                isGateway = r.ipAddress == netInfo.gatewayIp || r.ipAddress == cfg.gatewayIp,
                isCurrentDevice = r.ipAddress == netInfo.deviceIp,
                lastSeenMs = now,
                rxBytesTotal = rxBytes,
                txBytesTotal = txBytes,
                rxRateKbps = r.rxRateKbps,
                txRateKbps = r.txRateKbps,
                downloadLimitKbps = r.downloadLimitKbps ?: old?.downloadLimitKbps ?: 0L,
                uploadLimitKbps = r.uploadLimitKbps ?: old?.uploadLimitKbps ?: 0L,
                quotaLimitMb = old?.quotaLimitMb ?: 0L,
                quotaBaselineBytes = safeBaseline,
                isBlocked = r.isBlocked ?: old?.isBlocked ?: false,
                autoCutOnQuota = old?.autoCutOnQuota ?: true,
                openPorts = old?.openPorts.orEmpty(),
                source = r.source.name,
                category = old?.category ?: if (r.ipAddress == netInfo.gatewayIp) DeviceCategory.ROUTER.name else DeviceCategory.UNKNOWN.name,
                scheduleEnabled = old?.scheduleEnabled ?: false,
                scheduleLabel = old?.scheduleLabel.orEmpty(),
                scheduleStartHour = old?.scheduleStartHour ?: 22,
                scheduleStartMinute = old?.scheduleStartMinute ?: 0,
                scheduleEndHour = old?.scheduleEndHour ?: 6,
                scheduleEndMinute = old?.scheduleEndMinute ?: 0,
                scheduleDaysMask = old?.scheduleDaysMask ?: ScheduleEvaluator.ALL_DAYS_MASK,
                blockedBySchedule = old?.blockedBySchedule ?: false,
            )

            // Snapshot traffic history when router reports real counters
            if (rxBytes + txBytes > 0L || r.rxRateKbps + r.txRateKbps > 0L) {
                dao.insertTrafficSnapshot(
                    TrafficSnapshotEntity(
                        deviceKey = entity.deviceKey,
                        timestampMs = now,
                        rxBytes = rxBytes,
                        txBytes = txBytes,
                        rxRateKbps = r.rxRateKbps,
                        txRateKbps = r.txRateKbps,
                    )
                )
            }

            // Real Quota Auto-Cutoff enforcement
            if (cfg.autoCutEnabled &&
                entity.autoCutOnQuota &&
                entity.quotaLimitMb > 0L &&
                !entity.isBlocked &&
                !entity.isGateway &&
                entity.cycleUsedMb >= entity.quotaLimitMb.toDouble()
            ) {
                val blockRes = driver.setBlocked(entity, true)
                if (blockRes is DriverResult.Success) {
                    entity = entity.copy(isBlocked = true)
                    val msg = "تم قطع النت تلقائياً عن ${entity.displayName} لتجاوز الحد (${FormatUtils.formatQuotaMb(entity.quotaLimitMb)})"
                    logEvent(entity.displayName, msg, EventType.QUOTA_CUT)
                    autoCutAlerts.add(msg)
                } else if (blockRes is DriverResult.Failure) {
                    logEvent(entity.displayName, "فشل القطع التلقائي: ${blockRes.message}", EventType.ERROR)
                }
            }

            // Real Study / Bedtime Schedule enforcement
            if (entity.scheduleEnabled && !entity.isGateway) {
                val inWindow = ScheduleEvaluator.isDeviceInBlockedWindow(entity, now)
                if (inWindow && !entity.isBlocked) {
                    val blockRes = driver.setBlocked(entity, true)
                    if (blockRes is DriverResult.Success) {
                        entity = entity.copy(isBlocked = true, blockedBySchedule = true)
                        val label = entity.scheduleLabel.ifBlank { "الجدول الزمني" }
                        val msg = "تم إيقاف الإنترنت عن ${entity.displayName} تلقائياً ($label)"
                        logEvent(entity.displayName, msg, EventType.SCHEDULE_CUT)
                        autoCutAlerts.add(msg)
                    }
                } else if (!inWindow && entity.blockedBySchedule) {
                    val unblockRes = driver.setBlocked(entity, false)
                    if (unblockRes is DriverResult.Success) {
                        entity = entity.copy(isBlocked = false, blockedBySchedule = false)
                        val msg = "انتهى وقت الجدولة — تمت إعادة الإنترنت إلى ${entity.displayName}"
                        logEvent(entity.displayName, msg, EventType.UNBLOCK)
                        autoCutAlerts.add(msg)
                    }
                }
            }
            entity
        }
        dao.upsertDevices(merged)
        dao.pruneTrafficOlderThan(now - 7L * 24L * 3600L * 1000L)
        return DriverResult.Success(autoCutAlerts)
    }

    suspend fun saveDeviceRules(
        deviceKey: String,
        customName: String,
        category: DeviceCategory,
        downloadLimitKbps: Long,
        uploadLimitKbps: Long,
        quotaLimitMb: Long,
        autoCutOnQuota: Boolean,
        scheduleEnabled: Boolean = false,
        scheduleLabel: String = "",
        scheduleStartHour: Int = 22,
        scheduleStartMinute: Int = 0,
        scheduleEndHour: Int = 6,
        scheduleEndMinute: Int = 0,
        scheduleDaysMask: Int = ScheduleEvaluator.ALL_DAYS_MASK,
    ): DriverResult<String> {
        val current = dao.getDeviceByKey(deviceKey)
            ?: return DriverResult.Failure("الجهاز غير موجود")
        val updated = current.copy(
            customName = customName.trim(),
            category = category.name,
            downloadLimitKbps = downloadLimitKbps.coerceAtLeast(0L),
            uploadLimitKbps = uploadLimitKbps.coerceAtLeast(0L),
            quotaLimitMb = quotaLimitMb.coerceAtLeast(0L),
            autoCutOnQuota = autoCutOnQuota,
            scheduleEnabled = scheduleEnabled,
            scheduleLabel = scheduleLabel.trim(),
            scheduleStartHour = scheduleStartHour.coerceIn(0, 23),
            scheduleStartMinute = scheduleStartMinute.coerceIn(0, 59),
            scheduleEndHour = scheduleEndHour.coerceIn(0, 23),
            scheduleEndMinute = scheduleEndMinute.coerceIn(0, 59),
            scheduleDaysMask = scheduleDaysMask,
            blockedBySchedule = if (!scheduleEnabled) false else current.blockedBySchedule,
        )
        dao.upsertDevice(updated)

        val driver = buildActiveDriver()
        if (driver != null && (downloadLimitKbps != current.downloadLimitKbps || uploadLimitKbps != current.uploadLimitKbps)) {
            if (driver.capabilities.supportsSpeedLimit) {
                val res = driver.applySpeedLimit(updated, downloadLimitKbps, uploadLimitKbps)
                if (res is DriverResult.Failure) {
                    logEvent(updated.displayName, res.message, EventType.ERROR)
                    return DriverResult.Failure("تم الحفظ محلياً، لكن: ${res.message}")
                }
                logEvent(
                    updated.displayName,
                    "تحديد السرعة: ↓ ${FormatUtils.formatSpeedKbps(downloadLimitKbps)} / ↑ ${FormatUtils.formatSpeedKbps(uploadLimitKbps)}",
                    EventType.LIMIT,
                )
                return DriverResult.Success("تم حفظ القواعد وتطبيق السرعة على الراوتر")
            } else {
                logEvent(
                    updated.displayName,
                    "حُفظت قاعدة السرعة محلياً (غير مدعومة تلقائياً على هذا النظام)",
                    EventType.LIMIT,
                )
                return DriverResult.Success("تم حفظ القواعد محلياً. لتطبيقها مباشرة يلزم MikroTik أو لوحة الراوتر.")
            }
        }
        logEvent(
            updated.displayName,
            "تحديث القواعد • حد الباقة: ${FormatUtils.formatQuotaMb(quotaLimitMb)}",
            EventType.LIMIT,
        )
        return DriverResult.Success("تم حفظ إعدادات الجهاز بنجاح")
    }

    suspend fun toggleBlockDevice(deviceKey: String, blocked: Boolean): DriverResult<String> {
        val current = dao.getDeviceByKey(deviceKey)
            ?: return DriverResult.Failure("الجهاز غير موجود")
        val driver = buildActiveDriver()
        if (driver != null && driver.capabilities.supportsBlockDevice) {
            val res = driver.setBlocked(current, blocked)
            if (res is DriverResult.Failure) {
                logEvent(current.displayName, res.message, EventType.ERROR)
                return DriverResult.Failure(res.message)
            }
            dao.upsertDevice(current.copy(isBlocked = blocked))
            val msg = if (blocked) "تم قطع الإنترنت عن ${current.displayName}" else "تمت إعادة الإنترنت إلى ${current.displayName}"
            logEvent(current.displayName, msg, if (blocked) EventType.BLOCK else EventType.UNBLOCK)
            return DriverResult.Success(msg)
        }
        // LAN-only mode: save desired state clearly and inform user transparently
        dao.upsertDevice(current.copy(isBlocked = blocked))
        val msg = if (blocked) {
            "تم تعليم الجهاز كمقطوع محلياً. للتنفيذ الفعلي على الراوتر اربط MikroTik/OpenWrt أو افتح لوحة الراوتر."
        } else {
            "تمت إزالة علامة الحظر المحلية"
        }
        logEvent(current.displayName, msg, if (blocked) EventType.BLOCK else EventType.UNBLOCK)
        return DriverResult.Success(msg)
    }

    suspend fun resetDeviceCounter(deviceKey: String) {
        val current = dao.getDeviceByKey(deviceKey) ?: return
        val total = current.rxBytesTotal + current.txBytesTotal
        dao.upsertDevice(current.copy(quotaBaselineBytes = total))
        logEvent(current.displayName, "تم تصفير عداد دورة الاستهلاك", EventType.RESET)
    }

    suspend fun resetAllCounters() {
        val all = dao.getAllDevices()
        dao.upsertDevices(all.map { it.copy(quotaBaselineBytes = it.rxBytesTotal + it.txBytesTotal) })
        logEvent("كل الأجهزة", "تم تصفير جميع عدادات دورة الاستهلاك", EventType.RESET)
    }

    suspend fun clearAllLocalData() {
        dao.clearAllDevices()
        dao.clearTrafficLogs()
        dao.clearEvents()
    }

    suspend fun setPollingSeconds(seconds: Int) = vault.setPollingSeconds(seconds)
    suspend fun setAutoCutEnabled(enabled: Boolean) = vault.setAutoCutEnabled(enabled)
    suspend fun setThemeMode(mode: ThemeMode) = vault.setThemeMode(mode)
    /**
     * Fetches the owner-controlled central support number and caches it for
     * offline use. Any failure (offline, 404, bad JSON) keeps the cache.
     */
    suspend fun refreshCentralSupportPhone() {
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                val client = OkHttpClient.Builder()
                    .connectTimeout(6, TimeUnit.SECONDS)
                    .readTimeout(8, TimeUnit.SECONDS)
                    .build()
                val request = Request.Builder().url(SupportContact.CENTRAL_ENDPOINT).get().build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) null
                    else response.body?.string()?.let { SupportContact.parseCentralResponse(it) }
                }
            }.getOrNull()
        }
        // Only a valid central response (incl. explicit unset) replaces the cache.
        if (fetched != null) vault.cacheCentralSupportPhone(fetched.phoneDigits)
    }
    suspend fun toggleHardeningItem(id: String) = vault.toggleHardeningItem(id)

    suspend fun runGatewaySecurityAudit(): DriverResult<SecurityAuditReport> {
        val cfg = vault.configFlow.first()
        val net = readNetworkInfo()
        val target = cfg.gatewayIp.ifBlank { net.gatewayIp }
        if (target.isBlank()) {
            return DriverResult.Failure("اتصل بشبكة واي فاي أو أدخل عنوان الراوتر أولاً")
        }
        val res = SecurityAuditor.auditLocalGateway(target)
        return res.fold(
            onSuccess = { report ->
                val summary = if (report.openRiskyCount == 0) {
                    "فحص أمان البوابة ($target): لم تُكتشف منافذ خطرة مفتوحة"
                } else {
                    "فحص أمان البوابة ($target): ${report.openRiskyCount} منفذ يحتاج مراجعة"
                }
                logEvent("أمان الراوتر", summary, EventType.SCAN)
                DriverResult.Success(report, summary)
            },
            onFailure = { err ->
                DriverResult.Failure(err.localizedMessage ?: "تعذّر فحص منافذ الراوتر")
            },
        )
    }

    suspend fun rebootRouter(): DriverResult<String> {
        val driver = buildActiveDriver()
            ?: return DriverResult.Failure("إعادة التشغيل المباشرة متاحة لراوترات MikroTik وOpenWrt. لراوترات WE/ZTE/Huawei/TP-Link استخدم «فتح لوحة الراوتر».")
        val res = driver.rebootRouter()
        return when (res) {
            is DriverResult.Success -> {
                logEvent("الراوتر", "تم إرسال أمر إعادة تشغيل الراوتر", EventType.SYNC)
                DriverResult.Success(res.message.ifBlank { "تم إرسال أمر إعادة تشغيل الراوتر" })
            }
            is DriverResult.Failure -> {
                logEvent("الراوتر", res.message, EventType.ERROR)
                DriverResult.Failure(res.message)
            }
        }
    }

    suspend fun hardenServices(): DriverResult<String> {
        val driver = buildActiveDriver()
            ?: return DriverResult.Failure("تعطيل الخدمات التلقائي متاح عند ربط MikroTik REST API.")
        val res = driver.hardenServices()
        return when (res) {
            is DriverResult.Success -> {
                logEvent("أمان الراوتر", res.data, EventType.LIMIT)
                DriverResult.Success(res.data)
            }
            is DriverResult.Failure -> {
                logEvent("أمان الراوتر", res.message, EventType.ERROR)
                DriverResult.Failure(res.message)
            }
        }
    }

    suspend fun blockUntrustedDevices(): DriverResult<String> {
        val targets = dao.getAllDevices().filter {
            it.isOnline && !it.isGateway && !it.isCurrentDevice && !it.isBlocked && it.customName.isBlank()
        }
        if (targets.isEmpty()) {
            return DriverResult.Success("لا توجد أجهزة غير مسمّاة متصلة حالياً")
        }
        val driver = buildActiveDriver()
        var blockedCount = 0
        targets.forEach { device ->
            val ok = if (driver != null && driver.capabilities.supportsBlockDevice) {
                driver.setBlocked(device, true) is DriverResult.Success
            } else {
                true
            }
            if (ok) {
                dao.upsertDevice(device.copy(isBlocked = true))
                blockedCount++
            }
        }
        val msg = if (driver != null && driver.capabilities.supportsBlockDevice) {
            "تم قطع الإنترنت عن $blockedCount جهاز غير مسمّى على الراوتر"
        } else {
            "تم تعليم $blockedCount جهاز غير مسمّى كمقطوع محلياً. للتنفيذ الفعلي اربط MikroTik/OpenWrt أو افتح لوحة الراوتر."
        }
        logEvent("أمان الراوتر", msg, EventType.BLOCK)
        return DriverResult.Success(msg)
    }

    suspend fun saveMyNetworkCredentials(
        routerName: String,
        routerUsername: String,
        routerPasswordOrNull: String?,
        wifiSsid: String,
        wifiPasswordOrNull: String?,
    ) {
        vault.saveNetworkIdentity(
            routerName = routerName,
            routerUsername = routerUsername,
            routerPasswordOrNull = routerPasswordOrNull,
            wifiSsid = wifiSsid,
            wifiPasswordOrNull = wifiPasswordOrNull,
        )
        logEvent("بيانات الشبكة", "تم تحديث وحفظ بيانات الراوتر والواي فاي مشفّرة", EventType.SYNC)
    }

    suspend fun readSavedRouterPassword(): String = vault.readPassword()

    suspend fun readSavedWifiPassword(): String = vault.readWifiPassword()

    suspend fun fetchCredentialsFromRouter(): DriverResult<String> {
        val driver = buildActiveDriver()
            ?: return DriverResult.Failure("اربط راوتر MikroTik أو OpenWrt أولاً من تبويب «الراوتر» لجلب البيانات تلقائياً.")
        return when (val res = driver.fetchWifiCredentials()) {
            is DriverResult.Success -> {
                val cfg = vault.configFlow.first()
                vault.saveNetworkIdentity(
                    routerName = res.data.routerName,
                    routerUsername = cfg.username,
                    routerPasswordOrNull = null,
                    wifiSsid = res.data.wifiSsid,
                    wifiPasswordOrNull = res.data.wifiPassword.ifBlank { null },
                )
                logEvent("بيانات الشبكة", res.message, EventType.SYNC)
                DriverResult.Success(res.message)
            }
            is DriverResult.Failure -> DriverResult.Failure(res.message)
        }
    }

    suspend fun quickRenameDevice(deviceKey: String, newName: String): DriverResult<String> {
        val current = dao.getDeviceByKey(deviceKey)
            ?: return DriverResult.Failure("الجهاز غير موجود")
        val trimmed = newName.trim()
        val updated = current.copy(customName = trimmed)
        dao.upsertDevice(updated)

        val driver = buildActiveDriver()
        if (driver != null && trimmed.isNotBlank()) {
            val remoteRes = driver.renameDeviceOnRouter(updated, trimmed)
            if (remoteRes is DriverResult.Success) {
                logEvent(trimmed, "تمت تسمية الجهاز وحفظه على الراوتر", EventType.SYNC)
                return DriverResult.Success(remoteRes.message.ifBlank { "تم حفظ الاسم على التطبيق والراوتر" })
            }
        }
        val label = trimmed.ifBlank { current.ipAddress }
        logEvent(label, "تم تحديث اسم الجهاز داخل التطبيق", EventType.SYNC)
        return DriverResult.Success("تم حفظ اسم الجهاز: $label")
    }

    suspend fun applyFamilyDns(primaryDns: String, secondaryDns: String, name: String): DriverResult<String> {
        val driver = buildActiveDriver()
            ?: return DriverResult.Failure("انسخ عناوين $name ($primaryDns / $secondaryDns) وضعها في إعدادات DNS داخل لوحة الراوتر.")
        val res = driver.applyFamilyDns(primaryDns, secondaryDns)
        return when (res) {
            is DriverResult.Success -> {
                logEvent("الحماية الأبوية", res.data, EventType.LIMIT)
                DriverResult.Success(res.data)
            }
            is DriverResult.Failure -> {
                logEvent("الحماية الأبوية", res.message, EventType.ERROR)
                DriverResult.Failure(res.message)
            }
        }
    }

    suspend fun evaluateLocalSchedulesNow(): List<String> {
        val now = System.currentTimeMillis()
        val alerts = mutableListOf<String>()
        val driver = buildActiveDriver()
        dao.getAllDevices().forEach { device ->
            if (!device.scheduleEnabled || device.isGateway) return@forEach
            val inWindow = ScheduleEvaluator.isDeviceInBlockedWindow(device, now)
            if (inWindow && !device.isBlocked) {
                val appliedOnRouter = driver != null && driver.capabilities.supportsBlockDevice &&
                    driver.setBlocked(device, true) is DriverResult.Success
                if (appliedOnRouter || driver == null) {
                    dao.upsertDevice(device.copy(isBlocked = true, blockedBySchedule = true))
                    val label = device.scheduleLabel.ifBlank { "الجدول الزمني" }
                    val msg = if (appliedOnRouter) {
                        "تم إيقاف الإنترنت عن ${device.displayName} تلقائياً ($label)"
                    } else {
                        "بدأ «$label» للجهاز ${device.displayName} — للتنفيذ الفعلي اربط MikroTik/OpenWrt"
                    }
                    logEvent(device.displayName, msg, EventType.SCHEDULE_CUT)
                    alerts.add(msg)
                }
            } else if (!inWindow && device.blockedBySchedule) {
                val restoredOnRouter = driver != null && driver.capabilities.supportsBlockDevice &&
                    driver.setBlocked(device, false) is DriverResult.Success
                if (restoredOnRouter || driver == null) {
                    dao.upsertDevice(device.copy(isBlocked = false, blockedBySchedule = false))
                    val msg = "انتهى وقت الجدولة للجهاز ${device.displayName}"
                    logEvent(device.displayName, msg, EventType.UNBLOCK)
                    alerts.add(msg)
                }
            }
        }
        return alerts
    }

    private suspend fun logEvent(deviceName: String, message: String, type: EventType) {
        dao.insertEvent(
            RouterEventEntity(
                deviceName = deviceName,
                message = message,
                type = type.name,
            )
        )
    }
}
