package com.example

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DataUsage
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.AppTab
import com.example.ui.MainViewModel
import com.example.ui.screens.DeviceControlSheet
import com.example.ui.screens.DevicesScreen
import com.example.ui.screens.RouterScreen
import com.example.ui.screens.RouterWebViewScreen
import com.example.ui.screens.SecurityScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.UsageScreen
import com.example.ui.screens.copyPlainOrSensitive
import com.example.ui.theme.RouterProTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val config by vm.config.collectAsStateWithLifecycle()
            RouterProTheme(themeMode = config.themeMode) {
                RouterProApp(vm = vm)
            }
        }
    }
}

private data class NavItem(
    val tab: AppTab,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
)

private val navItems = listOf(
    NavItem(AppTab.DEVICES, R.string.nav_devices, Icons.Filled.Devices, Icons.Outlined.Devices),
    NavItem(AppTab.SECURITY, R.string.nav_security, Icons.Filled.Shield, Icons.Outlined.Shield),
    NavItem(AppTab.USAGE, R.string.nav_usage, Icons.Filled.DataUsage, Icons.Outlined.DataUsage),
    NavItem(AppTab.ROUTER, R.string.nav_router, Icons.Filled.Router, Icons.Outlined.Router),
    NavItem(AppTab.TOOLS, R.string.nav_tools, Icons.Filled.Build, Icons.Outlined.Build),
    NavItem(AppTab.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
)

@Composable
private fun RouterProApp(vm: MainViewModel) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()
    val config by vm.config.collectAsStateWithLifecycle()
    val devices by vm.devices.collectAsStateWithLifecycle()
    val events by vm.events.collectAsStateWithLifecycle()
    val selectedTraffic by vm.selectedDeviceTraffic.collectAsStateWithLifecycle()
    val liveTraffic by vm.liveTraffic.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    val copiedMsg = stringResource(R.string.creds_copied_field)

    var currentTab by rememberSaveable { mutableStateOf(AppTab.DEVICES) }
    val snackbarHostState = remember { SnackbarHostState() }

    val locationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.refreshNetworkInfo()
    }

    LaunchedEffect(Unit) {
        vm.snackbar.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Back from secondary tabs to main Devices tab
    if (currentTab != AppTab.DEVICES && !uiState.isWebPanelOpen) {
        BackHandler { currentTab = AppTab.DEVICES }
    }

    if (uiState.isWebPanelOpen) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
        ) { innerPadding ->
            RouterWebViewScreen(
                url = uiState.webPanelUrl,
                onClose = vm::closeWebPanel,
                modifier = Modifier.padding(innerPadding),
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        windowInsets = WindowInsets.navigationBars,
                    ) {
                        navItems.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = item.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag("nav_${item.tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        navItems.forEach { item ->
                            val selected = currentTab == item.tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = item.tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes),
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag("rail_${item.tab.name.lowercase()}"),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Crossfade(
                        targetState = currentTab,
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        label = "tab_crossfade",
                    ) { tab ->
                        when (tab) {
                            AppTab.DEVICES -> DevicesScreen(
                                uiState = uiState,
                                config = config,
                                devices = devices,
                                liveTraffic = liveTraffic,
                                onFilterChange = vm::setFilter,
                                onScanClick = vm::startLanScan,
                                onCancelScan = vm::cancelLanScan,
                                onSyncApiClick = { vm.syncWithRouter(silent = false) },
                                onDeviceClick = { vm.openDeviceControl(it.deviceKey) },
                                onQuickRename = { device, name -> vm.quickRenameDevice(device.deviceKey, name) },
                                onToggleBlock = { vm.toggleBlockDevice(it.deviceKey, !it.isBlocked) },
                                onOpenRouterTab = { currentTab = AppTab.ROUTER },
                                onOpenSpeedTest = {
                                    currentTab = AppTab.USAGE
                                    vm.startSpeedTest()
                                },
                            )
                            AppTab.SECURITY -> SecurityScreen(
                                uiState = uiState,
                                config = config,
                                devices = devices,
                                onRunAudit = vm::runSecurityAudit,
                                onHardenServices = vm::hardenServices,
                                onBlockUntrusted = vm::blockUntrustedDevices,
                                onToggleHardening = vm::toggleHardeningItem,
                                onOpenDevicesTab = { currentTab = AppTab.DEVICES },
                                onOpenWebPanel = { vm.openWebPanel() },
                                onNotify = vm::notifyMessage,
                                onToggleRevealRouterPassword = vm::toggleRevealRouterPassword,
                                onToggleRevealWifiPassword = vm::toggleRevealWifiPassword,
                                onCopyRouterPassword = {
                                    vm.copySavedRouterPassword { pw ->
                                        copyPlainOrSensitive(context, pw, sensitive = true)
                                        vm.notifyMessage(copiedMsg)
                                    }
                                },
                                onCopyWifiPassword = {
                                    vm.copySavedWifiPassword { pw ->
                                        copyPlainOrSensitive(context, pw, sensitive = true)
                                        vm.notifyMessage(copiedMsg)
                                    }
                                },
                                onFetchCredentials = vm::fetchCredentialsFromRouter,
                                onSaveCredentials = vm::saveMyNetworkCredentials,
                                onApplyFamilyDns = vm::applyFamilyDns,
                            )
                            AppTab.USAGE -> UsageScreen(
                                devices = devices,
                                events = events,
                                speedTest = uiState.speedTest,
                                liveTraffic = liveTraffic,
                                wifiLinkSpeedMbps = uiState.networkInfo.linkSpeedMbps,
                                onStartSpeedTest = vm::startSpeedTest,
                                onStopSpeedTest = vm::stopSpeedTest,
                                onDeviceClick = { vm.openDeviceControl(it.deviceKey) },
                                onResetAllCounters = vm::resetAllCounters,
                            )
                            AppTab.ROUTER -> RouterScreen(
                                uiState = uiState,
                                config = config,
                                onProbe = vm::probeRouter,
                                onConnect = vm::connectRouter,
                                onDisconnect = vm::disconnectApi,
                                onOpenWebPanel = vm::openWebPanel,
                                onRebootRouter = vm::rebootRouter,
                                onHardenServices = vm::hardenServices,
                            )
                            AppTab.TOOLS -> ToolsScreen()
                            AppTab.SETTINGS -> SettingsScreen(
                                config = config,
                                hasLocationPermission = uiState.networkInfo.hasLocationPermission,
                                onPollingChange = vm::setPollingSeconds,
                                onAutoCutChange = vm::setAutoCutEnabled,
                                onThemeModeChange = vm::setThemeMode,
                                onSupportRefresh = vm::refreshCentralSupportPhone,
                                onRequestLocationPermission = {
                                    locationLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                        )
                                    )
                                },
                                onClearLocalData = vm::clearAllLocalData,
                            )
                        }
                    }
                }
            }
        }
    }

    // Active device control bottom sheet
    val activeDevice = uiState.selectedDeviceKey?.let { key ->
        devices.firstOrNull { it.deviceKey == key }
    }
    if (activeDevice != null) {
        DeviceControlSheet(
            device = activeDevice,
            routerType = config.routerType,
            trafficHistory = selectedTraffic,
            onDismiss = vm::closeDeviceControl,
            onSave = { name, cat, down, up, quota, autoCut, schedEn, schedLbl, sH, sM, eH, eM, mask ->
                vm.saveDeviceRules(
                    deviceKey = activeDevice.deviceKey,
                    customName = name,
                    category = cat,
                    downloadLimitKbps = down,
                    uploadLimitKbps = up,
                    quotaLimitMb = quota,
                    autoCutOnQuota = autoCut,
                    scheduleEnabled = schedEn,
                    scheduleLabel = schedLbl,
                    scheduleStartHour = sH,
                    scheduleStartMinute = sM,
                    scheduleEndHour = eH,
                    scheduleEndMinute = eM,
                    scheduleDaysMask = mask,
                )
            },
            onToggleBlock = { blocked ->
                vm.toggleBlockDevice(activeDevice.deviceKey, blocked)
            },
            onResetCounter = { vm.resetDeviceCounter(activeDevice.deviceKey) },
        )
    }
}
