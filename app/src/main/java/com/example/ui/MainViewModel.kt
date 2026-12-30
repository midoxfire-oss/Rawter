package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.CredentialVault
import com.example.data.local.DeviceCategory
import com.example.data.local.DeviceEntity
import com.example.data.local.RouterConfig
import com.example.data.local.RouterDatabase
import com.example.data.local.RouterEventEntity
import com.example.data.local.RouterType
import com.example.data.local.TrafficSnapshotEntity
import com.example.data.network.DriverResult
import com.example.data.network.LiveTrafficSample
import com.example.data.network.LocalNetworkInfo
import com.example.data.network.NetworkInfoProvider
import com.example.data.network.NetworkTools
import com.example.data.network.RouterProbeResult
import com.example.data.network.SecurityAuditReport
import com.example.data.network.SpeedTestEngine
import com.example.data.network.SpeedTestState
import com.example.data.repository.RouterRepository
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class DeviceFilter {
    ALL,
    ONLINE,
    LIMITED,
    BLOCKED,
    QUOTA,
}

enum class AppTab {
    DEVICES,
    SECURITY,
    USAGE,
    ROUTER,
    TOOLS,
    SETTINGS,
}

data class RouterUiState(
    val networkInfo: LocalNetworkInfo = LocalNetworkInfo(),
    val selectedFilter: DeviceFilter = DeviceFilter.ALL,
    val isScanning: Boolean = false,
    val scanProgress: Float = 0f,
    val isSyncingApi: Boolean = false,
    val isTestingConnection: Boolean = false,
    val isProbingRouter: Boolean = false,
    val isAuditingSecurity: Boolean = false,
    val securityReport: SecurityAuditReport? = null,
    val probeResult: RouterProbeResult? = null,
    val connectionMessage: String? = null,
    val connectionIsError: Boolean = false,
    val selectedDeviceKey: String? = null,
    val isWebPanelOpen: Boolean = false,
    val webPanelUrl: String = "",
    val revealedRouterPassword: String? = null,
    val revealedWifiPassword: String? = null,
    val isFetchingCredentials: Boolean = false,
    val speedTest: SpeedTestState = SpeedTestState(),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = RouterRepository(
        dao = RouterDatabase.getInstance(application).routerDao(),
        vault = CredentialVault(application),
        networkInfoProvider = NetworkInfoProvider(application),
    )
    private val speedTestEngine = SpeedTestEngine()

    val liveTraffic: StateFlow<LiveTrafficSample> = speedTestEngine.observeLiveTraffic(1000L)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LiveTrafficSample())

    val devices: StateFlow<List<DeviceEntity>> = repository.devicesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val events: StateFlow<List<RouterEventEntity>> = repository.eventsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val config: StateFlow<RouterConfig> = repository.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RouterConfig())

    private val _uiState = MutableStateFlow(RouterUiState(networkInfo = repository.readNetworkInfo()))
    val uiState: StateFlow<RouterUiState> = _uiState.asStateFlow()

    private val _snackbar = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbar: SharedFlow<String> = _snackbar.asSharedFlow()

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val selectedDeviceTraffic: StateFlow<List<TrafficSnapshotEntity>> = _uiState
        .flatMapLatest { state ->
            val key = state.selectedDeviceKey
            if (key == null) flowOf(emptyList()) else repository.observeDeviceTraffic(key)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var scanJob: Job? = null
    private var pollingJob: Job? = null
    private var speedTestJob: Job? = null

    init {
        refreshCentralSupportPhone()
        refreshNetworkInfo()
        observePollingLoop()
        startScheduleMonitor()
    }

    private fun startScheduleMonitor() {
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                val alerts = repository.evaluateLocalSchedulesNow()
                alerts.forEach { emitSnackbar(it) }
            }
        }
    }

    private fun observePollingLoop() {
        viewModelScope.launch {
            config.collect { cfg ->
                pollingJob?.cancel()
                if (cfg.routerType != RouterType.WEB_ONLY &&
                    cfg.gatewayIp.isNotBlank() &&
                    cfg.pollingSeconds > 0
                ) {
                    pollingJob = viewModelScope.launch {
                        while (isActive) {
                            syncWithRouter(silent = true)
                            delay(cfg.pollingSeconds * 1000L)
                        }
                    }
                }
            }
        }
    }

    fun refreshNetworkInfo() {
        _uiState.update { it.copy(networkInfo = repository.readNetworkInfo()) }
    }

    fun setFilter(filter: DeviceFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun openDeviceControl(deviceKey: String) {
        _uiState.update { it.copy(selectedDeviceKey = deviceKey) }
    }

    fun closeDeviceControl() {
        _uiState.update { it.copy(selectedDeviceKey = null) }
    }

    fun openWebPanel(gatewayOverride: String? = null) {
        val cfg = config.value
        val net = _uiState.value.networkInfo
        val targetHost = gatewayOverride?.trim()?.ifBlank { null }
            ?: cfg.gatewayIp.ifBlank { net.gatewayIp }
        if (targetHost.isBlank()) {
            emitSnackbar("اتصل بشبكة واي فاي أو أدخل عنوان الراوتر أولاً")
            return
        }
        // The web panel always starts over plain HTTP (cleartext on the LAN):
        // routers that force https often use legacy TLS that WebView rejects
        // with ERR_SSL_VERSION_OR_CIPHER_MISMATCH. The API connection config
        // (cfg.useHttps) is unchanged; the panel falls back to https only if
        // the HTTP panel does not answer at all (see RouterWebViewScreen).
        _uiState.update {
            it.copy(
                isWebPanelOpen = true,
                webPanelUrl = NetworkTools.routerPanelHttpUrl(targetHost, cfg.port),
            )
        }
    }

    fun closeWebPanel() {
        _uiState.update { it.copy(isWebPanelOpen = false) }
    }

    fun startLanScan() {
        if (_uiState.value.isScanning) return
        refreshNetworkInfo()
        scanJob = viewModelScope.launch {
            _uiState.update { it.copy(isScanning = true, scanProgress = 0f) }
            when (val res = repository.runLanScan { progress ->
                _uiState.update { it.copy(scanProgress = progress) }
            }) {
                is DriverResult.Success -> emitSnackbar(res.message)
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
            _uiState.update { it.copy(isScanning = false, scanProgress = 0f) }
        }
    }

    fun cancelLanScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update { it.copy(isScanning = false, scanProgress = 0f) }
    }

    fun syncWithRouter(silent: Boolean = false) {
        viewModelScope.launch {
            if (!silent) _uiState.update { it.copy(isSyncingApi = true) }
            when (val res = repository.syncWithRouterApi()) {
                is DriverResult.Success -> {
                    res.data.forEach { emitSnackbar(it) }
                    if (!silent && res.data.isEmpty()) emitSnackbar("تم تحديث البيانات من الراوتر")
                }
                is DriverResult.Failure -> {
                    if (!silent) emitSnackbar(res.message)
                }
            }
            if (!silent) _uiState.update { it.copy(isSyncingApi = false) }
        }
    }

    fun probeRouter(gatewayIp: String, port: Int, useHttps: Boolean) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingRouter = true, probeResult = null) }
            val result = repository.probeRouter(gatewayIp, port, useHttps)
            _uiState.update { it.copy(isProbingRouter = false, probeResult = result) }
        }
    }

    fun connectRouter(
        gatewayIp: String,
        port: Int,
        useHttps: Boolean,
        routerType: RouterType,
        username: String,
        passwordOrNull: String?,
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingConnection = true, connectionMessage = null) }
            when (val res = repository.saveAndTestConnection(
                gatewayIp = gatewayIp,
                port = port,
                useHttps = useHttps,
                routerType = routerType,
                username = username,
                passwordOrNull = passwordOrNull,
            )) {
                is DriverResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            connectionMessage = res.data,
                            connectionIsError = false,
                        )
                    }
                    emitSnackbar(res.data)
                    if (routerType != RouterType.WEB_ONLY) {
                        syncWithRouter(silent = true)
                    }
                }
                is DriverResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isTestingConnection = false,
                            connectionMessage = res.message,
                            connectionIsError = true,
                        )
                    }
                    emitSnackbar(res.message)
                }
            }
        }
    }

    fun disconnectApi() {
        viewModelScope.launch {
            repository.disconnectApi()
            _uiState.update { it.copy(connectionMessage = "تم فصل API", connectionIsError = false) }
            emitSnackbar("تم فصل الاتصال بالراوتر")
        }
    }

    fun saveDeviceRules(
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
        scheduleDaysMask: Int = 127,
    ) {
        viewModelScope.launch {
            when (val res = repository.saveDeviceRules(
                deviceKey = deviceKey,
                customName = customName,
                category = category,
                downloadLimitKbps = downloadLimitKbps,
                uploadLimitKbps = uploadLimitKbps,
                quotaLimitMb = quotaLimitMb,
                autoCutOnQuota = autoCutOnQuota,
                scheduleEnabled = scheduleEnabled,
                scheduleLabel = scheduleLabel,
                scheduleStartHour = scheduleStartHour,
                scheduleStartMinute = scheduleStartMinute,
                scheduleEndHour = scheduleEndHour,
                scheduleEndMinute = scheduleEndMinute,
                scheduleDaysMask = scheduleDaysMask,
            )) {
                is DriverResult.Success -> emitSnackbar(res.data)
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
            val alerts = repository.evaluateLocalSchedulesNow()
            alerts.forEach { emitSnackbar(it) }
            closeDeviceControl()
        }
    }

    fun toggleBlockDevice(deviceKey: String, blocked: Boolean) {
        viewModelScope.launch {
            when (val res = repository.toggleBlockDevice(deviceKey, blocked)) {
                is DriverResult.Success -> emitSnackbar(res.data)
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
        }
    }

    fun resetDeviceCounter(deviceKey: String) {
        viewModelScope.launch {
            repository.resetDeviceCounter(deviceKey)
            emitSnackbar("تم تصفير عداد استهلاك الجهاز")
        }
    }

    fun resetAllCounters() {
        viewModelScope.launch {
            repository.resetAllCounters()
            emitSnackbar("تم تصفير جميع العدادات")
        }
    }

    fun clearAllLocalData() {
        viewModelScope.launch {
            repository.clearAllLocalData()
            emitSnackbar("تم مسح البيانات المحلية بنجاح")
        }
    }

    fun setPollingSeconds(seconds: Int) {
        viewModelScope.launch { repository.setPollingSeconds(seconds) }
    }

    fun setAutoCutEnabled(enabled: Boolean) {
        viewModelScope.launch { repository.setAutoCutEnabled(enabled) }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    /** Re-fetch the central support number (app start + opening Settings). */
    fun refreshCentralSupportPhone() {
        viewModelScope.launch { repository.refreshCentralSupportPhone() }
    }

    fun toggleHardeningItem(id: String) {
        viewModelScope.launch { repository.toggleHardeningItem(id) }
    }

    fun runSecurityAudit() {
        if (_uiState.value.isAuditingSecurity) return
        refreshNetworkInfo()
        viewModelScope.launch {
            _uiState.update { it.copy(isAuditingSecurity = true) }
            when (val res = repository.runGatewaySecurityAudit()) {
                is DriverResult.Success -> {
                    _uiState.update { it.copy(securityReport = res.data) }
                    emitSnackbar(res.message)
                }
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
            _uiState.update { it.copy(isAuditingSecurity = false) }
        }
    }

    fun rebootRouter() {
        viewModelScope.launch {
            when (val res = repository.rebootRouter()) {
                is DriverResult.Success -> emitSnackbar(res.data)
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
        }
    }

    fun hardenServices() {
        viewModelScope.launch {
            when (val res = repository.hardenServices()) {
                is DriverResult.Success -> emitSnackbar(res.data)
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
        }
    }

    fun blockUntrustedDevices() {
        viewModelScope.launch {
            when (val res = repository.blockUntrustedDevices()) {
                is DriverResult.Success -> emitSnackbar(res.data)
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
        }
    }

    fun notifyMessage(message: String) {
        emitSnackbar(message)
    }

    fun toggleRevealRouterPassword() {
        if (_uiState.value.revealedRouterPassword != null) {
            _uiState.update { it.copy(revealedRouterPassword = null) }
        } else {
            viewModelScope.launch {
                val pw = repository.readSavedRouterPassword()
                _uiState.update { it.copy(revealedRouterPassword = pw) }
            }
        }
    }

    fun toggleRevealWifiPassword() {
        if (_uiState.value.revealedWifiPassword != null) {
            _uiState.update { it.copy(revealedWifiPassword = null) }
        } else {
            viewModelScope.launch {
                val pw = repository.readSavedWifiPassword()
                _uiState.update { it.copy(revealedWifiPassword = pw) }
            }
        }
    }

    fun copySavedRouterPassword(onCopied: (String) -> Unit) {
        viewModelScope.launch {
            val pw = repository.readSavedRouterPassword()
            if (pw.isBlank()) emitSnackbar("لا توجد كلمة مرور راوتر محفوظة بعد")
            else onCopied(pw)
        }
    }

    fun copySavedWifiPassword(onCopied: (String) -> Unit) {
        viewModelScope.launch {
            val pw = repository.readSavedWifiPassword()
            if (pw.isBlank()) emitSnackbar("لا توجد كلمة مرور واي فاي محفوظة بعد")
            else onCopied(pw)
        }
    }

    fun saveMyNetworkCredentials(
        routerName: String,
        routerUsername: String,
        routerPasswordOrNull: String?,
        wifiSsid: String,
        wifiPasswordOrNull: String?,
    ) {
        viewModelScope.launch {
            repository.saveMyNetworkCredentials(
                routerName = routerName,
                routerUsername = routerUsername,
                routerPasswordOrNull = routerPasswordOrNull,
                wifiSsid = wifiSsid,
                wifiPasswordOrNull = wifiPasswordOrNull,
            )
            // Hide previously revealed strings after editing so fresh reveal decrypts updated values
            _uiState.update { it.copy(revealedRouterPassword = null, revealedWifiPassword = null) }
            emitSnackbar("تم حفظ بيانات شبكتك وراوترك مشفّرة")
        }
    }

    fun fetchCredentialsFromRouter() {
        if (_uiState.value.isFetchingCredentials) return
        viewModelScope.launch {
            _uiState.update { it.copy(isFetchingCredentials = true) }
            when (val res = repository.fetchCredentialsFromRouter()) {
                is DriverResult.Success -> {
                    _uiState.update { it.copy(revealedWifiPassword = null, revealedRouterPassword = null) }
                    emitSnackbar(res.data)
                }
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
            _uiState.update { it.copy(isFetchingCredentials = false) }
        }
    }

    fun quickRenameDevice(deviceKey: String, newName: String) {
        viewModelScope.launch {
            when (val res = repository.quickRenameDevice(deviceKey, newName)) {
                is DriverResult.Success -> emitSnackbar(res.data)
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
        }
    }

    fun startSpeedTest() {
        if (_uiState.value.speedTest.isRunning) return
        refreshNetworkInfo()
        speedTestJob = viewModelScope.launch {
            speedTestEngine.runSpeedTest { update ->
                _uiState.update { it.copy(speedTest = update) }
            }
        }
    }

    fun stopSpeedTest() {
        speedTestJob?.cancel()
        speedTestJob = null
        _uiState.update { it.copy(speedTest = SpeedTestState()) }
    }

    fun applyFamilyDns(primaryDns: String, secondaryDns: String, name: String) {
        viewModelScope.launch {
            when (val res = repository.applyFamilyDns(primaryDns, secondaryDns, name)) {
                is DriverResult.Success -> emitSnackbar(res.data)
                is DriverResult.Failure -> emitSnackbar(res.message)
            }
        }
    }

    private fun emitSnackbar(message: String) {
        _snackbar.tryEmit(message)
    }

    override fun onCleared() {
        scanJob?.cancel()
        pollingJob?.cancel()
        speedTestJob?.cancel()
        super.onCleared()
    }
}
