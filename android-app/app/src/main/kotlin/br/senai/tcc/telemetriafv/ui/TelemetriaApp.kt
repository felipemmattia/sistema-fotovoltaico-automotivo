package br.senai.tcc.telemetriafv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.senai.tcc.telemetriafv.data.HistoryPeriod
import br.senai.tcc.telemetriafv.data.HistoryPoint
import br.senai.tcc.telemetriafv.data.RepositorySnapshot
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.data.VehicleSettings
import br.senai.tcc.telemetriafv.ui.components.SolaxBottomNavigationBar
import br.senai.tcc.telemetriafv.ui.screens.AccountSettingsScreen
import br.senai.tcc.telemetriafv.ui.screens.BatteryDetailScreen
import br.senai.tcc.telemetriafv.ui.screens.DevicesScreen
import br.senai.tcc.telemetriafv.ui.screens.IntelligenceScreen
import br.senai.tcc.telemetriafv.ui.screens.OverviewScreen
import br.senai.tcc.telemetriafv.ui.screens.SolarDetailScreen
import br.senai.tcc.telemetriafv.ui.theme.PageBackground
import br.senai.tcc.telemetriafv.ui.theme.TelemetriaFVTheme

@Composable
fun TelemetriaApp(vm: TelemetryViewModel = viewModel()) {
    val state by vm.uiState.collectAsStateWithLifecycle()

    BackHandler(enabled = state.subRoute != SubRoute.NONE || state.currentTab != BottomTab.OVERVIEW) {
        vm.navigateBack()
    }

    TelemetriaAppContent(
        state = state,
        onSelectTab = vm::selectTab,
        onOpenSolar = vm::openSolarDetail,
        onOpenBattery = vm::openBatteryDetail,
        onBack = { vm.navigateBack() },
        onRefresh = vm::refreshNow,
        onSelectPeriod = vm::selectPeriod,
        onSaveSettings = vm::saveVehicleSettings,
        onSetCustomBackend = vm::setCustomBackendUrl,
        onSetLocalBridge = vm::setLocalBridgeEnabled,
        onUpdateSimulator = vm::updateSimulator
    )
}

@Composable
fun TelemetriaAppContent(
    state: AppUiState,
    onSelectTab: (BottomTab) -> Unit,
    onOpenSolar: () -> Unit,
    onOpenBattery: () -> Unit,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onSelectPeriod: (HistoryPeriod) -> Unit,
    onSaveSettings: (VehicleSettings) -> Unit,
    onSetCustomBackend: (String) -> Unit,
    onSetLocalBridge: (Boolean) -> Unit,
    onUpdateSimulator: (Boolean, Float, Float, Float) -> Unit
) {
    val showBottomBar = state.subRoute == SubRoute.NONE

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = PageBackground,
        bottomBar = {
            if (showBottomBar) {
                SolaxBottomNavigationBar(
                    selectedTab = state.currentTab,
                    onSelectTab = onSelectTab
                )
            }
        }
    ) { innerPadding ->
        // Nota: NÃO há botão flutuante de IA no canto inferior direito, conforme solicitado!
        Crossfade(targetState = state.subRoute to state.currentTab, label = "mainNav") { (route, tab) ->
            when (route) {
                SubRoute.SOLAR_DETAIL -> SolarDetailScreen(
                    state = state,
                    onBack = onBack,
                    onSaveSettings = onSaveSettings,
                    contentPadding = innerPadding
                )
                SubRoute.BATTERY_DETAIL -> BatteryDetailScreen(
                    state = state,
                    onBack = onBack,
                    onSelectPeriod = onSelectPeriod,
                    onOpenSettingsTab = { onSelectTab(BottomTab.ACCOUNT) },
                    contentPadding = innerPadding
                )
                SubRoute.NONE -> when (tab) {
                    BottomTab.OVERVIEW -> OverviewScreen(
                        state = state,
                        onOpenSolar = onOpenSolar,
                        onOpenBattery = onOpenBattery,
                        onOpenSettingsTab = { onSelectTab(BottomTab.ACCOUNT) },
                        onOpenDevicesTab = { onSelectTab(BottomTab.DEVICE) },
                        onRefresh = onRefresh,
                        onSelectPeriod = onSelectPeriod,
                        onUpdateSimulator = onUpdateSimulator,
                        contentPadding = innerPadding
                    )
                    BottomTab.DEVICE -> DevicesScreen(
                        state = state,
                        onOpenSolar = onOpenSolar,
                        onOpenBattery = onOpenBattery,
                        onRefresh = onRefresh,
                        contentPadding = innerPadding
                    )
                    BottomTab.INTELLIGENCE -> IntelligenceScreen(
                        state = state,
                        contentPadding = innerPadding
                    )
                    BottomTab.ACCOUNT -> AccountSettingsScreen(
                        state = state,
                        onSaveSettings = onSaveSettings,
                        onSetCustomBackend = onSetCustomBackend,
                        onSetLocalBridge = onSetLocalBridge,
                        onRefresh = onRefresh,
                        onUpdateSimulator = onUpdateSimulator,
                        contentPadding = innerPadding
                    )
                }
            }
        }
    }
}

private fun samplePreviewState(
    tab: BottomTab = BottomTab.OVERVIEW,
    subRoute: SubRoute = SubRoute.NONE,
    pvPower: Double = 148.0
): AppUiState {
    val now = 1796065900L
    val sampleReading = TelemetryReading(
        id = "preview_1",
        timestamp = "2026-11-30T18:46:13Z",
        timestampEpoch = now,
        deviceId = "ESP32S3_EPEVER_01",
        online = true,
        pvVoltage = 29.8,
        pvCurrent = pvPower / 29.8,
        pvPower = pvPower,
        batteryVoltage = 13.85,
        batteryCurrent = (pvPower * 0.95) / 13.85,
        batteryPower = pvPower * 0.95,
        batterySoc = 84.0,
        externalTemp = 26.4,
        controllerTemp = 26.4,
        peakPvPower = 182.5,
        energyToday = 0.74,
        energyTotal = 24.60,
        wifiRssi = -52,
        chargingStage = if (pvPower > 5.0) "Boost (Absorção)" else null
    )
    val sampleHistory = (0..24).map { i ->
        val wave = kotlin.math.sin((i / 24.0) * Math.PI).coerceAtLeast(0.0)
        val p = wave * 175.0
        HistoryPoint(
            timestampEpoch = now - (24 - i) * 1800L,
            pvPower = p,
            batteryPower = p * 0.94,
            batteryVoltage = 12.4 + wave * 1.8,
            batterySoc = 58.0 + i * 1.1,
            externalTemp = 23.0 + wave * 5.2,
            energyToday = i * 0.03
        )
    }
    return AppUiState(
        currentTab = tab,
        subRoute = subRoute,
        repo = RepositorySnapshot(
            online = true,
            wsConnected = true,
            activeBackendUrl = "https://telemetriafv.duckdns.org",
            meshNodes = 2,
            secondsSinceLastPacket = 2,
            latest = sampleReading,
            history = sampleHistory,
            tempMinToday = 22.8,
            tempMaxToday = 28.4
        )
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1520)
@Composable
fun OverviewFullScrollPreview() {
    TelemetriaFVTheme {
        TelemetriaAppContent(
            state = samplePreviewState(pvPower = 172.0),
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = { _, _, _, _ -> }
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun OverviewSunnyPreview() {
    TelemetriaFVTheme {
        TelemetriaAppContent(
            state = samplePreviewState(pvPower = 165.0),
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = { _, _, _, _ -> }
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun OverviewCloudyPreview() {
    TelemetriaFVTheme {
        TelemetriaAppContent(
            state = samplePreviewState(pvPower = 12.0),
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = { _, _, _, _ -> }
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun SolarScreenPreview() {
    TelemetriaFVTheme {
        TelemetriaAppContent(
            state = samplePreviewState(subRoute = SubRoute.SOLAR_DETAIL),
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = { _, _, _, _ -> }
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun BatteryScreenPreview() {
    TelemetriaFVTheme {
        TelemetriaAppContent(
            state = samplePreviewState(subRoute = SubRoute.BATTERY_DETAIL),
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = { _, _, _, _ -> }
        )
    }
}
