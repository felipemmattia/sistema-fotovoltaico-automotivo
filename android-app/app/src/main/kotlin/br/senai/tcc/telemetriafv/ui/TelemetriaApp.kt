package br.senai.tcc.telemetriafv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import br.senai.tcc.telemetriafv.data.ControllerAlert
import br.senai.tcc.telemetriafv.data.HistoryPeriod
import br.senai.tcc.telemetriafv.data.HistoryPoint
import br.senai.tcc.telemetriafv.data.LocalWeather
import br.senai.tcc.telemetriafv.data.RepositorySnapshot
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.data.VehicleSettings
import br.senai.tcc.telemetriafv.data.WeatherCondition
import br.senai.tcc.telemetriafv.ui.components.SolaxBottomNavigationBar
import br.senai.tcc.telemetriafv.ui.screens.AccountSettingsScreen
import br.senai.tcc.telemetriafv.ui.screens.BatteryDetailScreen
import br.senai.tcc.telemetriafv.ui.screens.DevicesScreen
import br.senai.tcc.telemetriafv.ui.screens.IntelligenceScreen
import br.senai.tcc.telemetriafv.ui.screens.OverviewScreen
import br.senai.tcc.telemetriafv.ui.screens.SolarDetailScreen
import br.senai.tcc.telemetriafv.ui.theme.LocalSolaxPalette
import br.senai.tcc.telemetriafv.ui.theme.TelemetriaFVTheme
import br.senai.tcc.telemetriafv.ui.theme.ThemeMode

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
        onRefreshWeather = vm::refreshWeatherNow,
        onSaveCustomWeatherCity = vm::setCustomWeatherCity,
        onSetThemeMode = vm::setThemeMode,
        onSelectPeriod = vm::selectPeriod,
        onSaveSettings = vm::saveVehicleSettings,
        onSetCustomBackend = vm::setCustomBackendUrl,
        onSetLocalBridge = vm::setLocalBridgeEnabled,
        onUpdateSimulator = vm::applySimulatorUpdate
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
    onRefreshWeather: () -> Unit = {},
    onSaveCustomWeatherCity: (String) -> Unit = {},
    onSetThemeMode: (ThemeMode) -> Unit = {},
    onSelectPeriod: (HistoryPeriod) -> Unit,
    onSaveSettings: (VehicleSettings) -> Unit,
    onSetCustomBackend: (String) -> Unit,
    onSetLocalBridge: (Boolean) -> Unit,
    onUpdateSimulator: (SimulatorUpdate) -> Unit
) {
    val palette = LocalSolaxPalette.current
    val showBottomBar = state.subRoute == SubRoute.NONE

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = palette.pageBackground,
        bottomBar = {
            if (showBottomBar) {
                SolaxBottomNavigationBar(
                    selectedTab = state.currentTab,
                    onSelectTab = onSelectTab
                )
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = state.subRoute to state.currentTab,
            transitionSpec = {
                val (fromSub, fromTab) = initialState
                val (toSub, toTab) = targetState

                when {
                    // Abrindo sub-tela de detalhe (Solar / Bateria): desliza da direita com leve ganho de escala
                    fromSub == SubRoute.NONE && toSub != SubRoute.NONE -> {
                        (slideInHorizontally(tween(320, easing = FastOutSlowInEasing)) { it / 3 } +
                            fadeIn(tween(260)) +
                            scaleIn(tween(320, easing = FastOutSlowInEasing), initialScale = 0.96f))
                            .togetherWith(
                                slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 6 } +
                                    fadeOut(tween(220))
                            )
                    }
                    // Voltando de sub-tela para a aba principal: desliza de volta para a direita
                    fromSub != SubRoute.NONE && toSub == SubRoute.NONE -> {
                        (slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { -it / 6 } +
                            fadeIn(tween(240)))
                            .togetherWith(
                                slideOutHorizontally(tween(300, easing = FastOutSlowInEasing)) { it / 3 } +
                                    fadeOut(tween(220)) +
                                    scaleOut(tween(300, easing = FastOutSlowInEasing), targetScale = 0.96f)
                            )
                    }
                    // Navegação direcional entre as 4 abas inferiores
                    fromTab != toTab -> {
                        val movingRight = toTab.ordinal > fromTab.ordinal
                        (slideInHorizontally(tween(270, easing = FastOutSlowInEasing)) { if (movingRight) it / 4 else -it / 4 } +
                            fadeIn(tween(230)))
                            .togetherWith(
                                slideOutHorizontally(tween(250, easing = FastOutSlowInEasing)) { if (movingRight) -it / 4 else it / 4 } +
                                    fadeOut(tween(190))
                            )
                    }
                    else -> fadeIn(tween(220)) togetherWith fadeOut(tween(180))
                }
            },
            label = "mainScreenTransitions"
        ) { (route, tab) ->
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
                        onRefreshWeather = onRefreshWeather,
                        onSaveCustomWeatherCity = onSaveCustomWeatherCity,
                        onSetThemeMode = onSetThemeMode,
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
                        onSetThemeMode = onSetThemeMode,
                        onSaveCustomWeatherCity = onSaveCustomWeatherCity,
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
    pvPower: Double = 172.0,
    batteryPower: Double = pvPower * 0.95,
    soc: Double = 84.0,
    alerts: List<ControllerAlert> = emptyList(),
    weather: LocalWeather = LocalWeather(
        condition = WeatherCondition.CLEAR,
        wmoCode = 0,
        temperatureC = 28.0,
        cloudCoverPercent = 5,
        cityName = "Araraquara",
        regionCode = "SP",
        latitude = -21.7946,
        longitude = -48.1756,
        isDay = true,
        isLiveFetched = true
    ),
    themeMode: ThemeMode = ThemeMode.LIGHT
): AppUiState {
    val now = 1796065900L
    val sampleReading = TelemetryReading(
        id = "preview_1",
        timestamp = "2026-11-30T18:46:13Z",
        timestampEpoch = now,
        deviceId = "ESP32S3_EPEVER_01",
        online = true,
        pvVoltage = if (pvPower > 0.25) 29.8 else 12.2,
        pvCurrent = if (pvPower > 0.25) pvPower / 29.8 else 0.0,
        pvPower = pvPower,
        batteryVoltage = 13.85,
        batteryCurrent = if (batteryPower > 0.25) batteryPower / 13.85 else 0.0,
        batteryPower = batteryPower,
        batterySoc = soc,
        externalTemp = 26.4,
        controllerTemp = 26.4,
        peakPvPower = 182.5,
        energyToday = 0.74,
        energyTotal = 24.60,
        wifiRssi = -52,
        controllerErrors = alerts,
        chargingStage = if (batteryPower > 2.0) "Boost (Absorção)" else null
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
            tempMinToday = 19.0,
            tempMaxToday = 25.0,
            weather = weather,
            themeMode = themeMode
        )
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun OverviewSunnyPreview() {
    val st = samplePreviewState(pvPower = 185.0, soc = 92.0)
    TelemetriaFVTheme(themeMode = st.repo.themeMode) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 1520)
@Composable
fun OverviewFullScrollLabelsPreview() {
    val st = samplePreviewState(pvPower = 185.0, soc = 92.0)
    TelemetriaFVTheme(themeMode = st.repo.themeMode) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun OverviewSunnyCoveredPreview() {
    val st = samplePreviewState(
        pvPower = 0.0,
        batteryPower = 0.0,
        soc = 76.0,
        weather = LocalWeather(
            condition = WeatherCondition.CLEAR,
            wmoCode = 0,
            temperatureC = 29.0,
            cloudCoverPercent = 5,
            cityName = "Araraquara",
            regionCode = "SP",
            isDay = true,
            isLiveFetched = true
        )
    )
    TelemetriaFVTheme(themeMode = st.repo.themeMode) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun OverviewThunderstormPreview() {
    val st = samplePreviewState(
        pvPower = 12.0,
        batteryPower = 10.5,
        soc = 74.0,
        weather = LocalWeather(
            condition = WeatherCondition.THUNDERSTORM,
            wmoCode = 95,
            temperatureC = 19.0,
            cloudCoverPercent = 100,
            precipitationMm = 12.4,
            windSpeedKmh = 36.0,
            cityName = "Araraquara",
            regionCode = "SP",
            isDay = true,
            isLiveFetched = true
        )
    )
    TelemetriaFVTheme(themeMode = st.repo.themeMode) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun OverviewDarkThemeRainPreview() {
    val st = samplePreviewState(
        pvPower = 38.0,
        batteryPower = 35.0,
        soc = 81.0,
        weather = LocalWeather(
            condition = WeatherCondition.RAIN,
            wmoCode = 61,
            temperatureC = 18.0,
            cloudCoverPercent = 98,
            precipitationMm = 4.2,
            windSpeedKmh = 22.0,
            cityName = "Araraquara",
            regionCode = "SP",
            isDay = false,
            isLiveFetched = true
        ),
        themeMode = ThemeMode.DARK
    )
    TelemetriaFVTheme(themeMode = ThemeMode.DARK) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun OverviewOvercastCoveredPreview() {
    val st = samplePreviewState(
        pvPower = 0.0,
        batteryPower = 0.0,
        soc = 62.0,
        weather = LocalWeather(
            condition = WeatherCondition.OVERCAST,
            wmoCode = 3,
            temperatureC = 21.0,
            cloudCoverPercent = 100,
            cityName = "Araraquara",
            regionCode = "SP",
            isDay = true,
            isLiveFetched = true
        )
    )
    TelemetriaFVTheme(themeMode = st.repo.themeMode) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun AccountDarkThemePreview() {
    val st = samplePreviewState(tab = BottomTab.ACCOUNT, themeMode = ThemeMode.DARK)
    TelemetriaFVTheme(themeMode = ThemeMode.DARK) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun SolarScreenDarkPreview() {
    val st = samplePreviewState(subRoute = SubRoute.SOLAR_DETAIL, themeMode = ThemeMode.DARK)
    TelemetriaFVTheme(themeMode = ThemeMode.DARK) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun BatteryScreenDarkPreview() {
    val st = samplePreviewState(subRoute = SubRoute.BATTERY_DETAIL, themeMode = ThemeMode.DARK)
    TelemetriaFVTheme(themeMode = ThemeMode.DARK) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun DevicesDarkThemePreview() {
    val st = samplePreviewState(tab = BottomTab.DEVICE, themeMode = ThemeMode.DARK)
    TelemetriaFVTheme(themeMode = ThemeMode.DARK) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
fun IntelligenceDarkThemePreview() {
    val st = samplePreviewState(tab = BottomTab.INTELLIGENCE, themeMode = ThemeMode.DARK)
    TelemetriaFVTheme(themeMode = ThemeMode.DARK) {
        TelemetriaAppContent(
            state = st,
            onSelectTab = {}, onOpenSolar = {}, onOpenBattery = {}, onBack = {},
            onRefresh = {}, onSelectPeriod = {}, onSaveSettings = {},
            onSetCustomBackend = {}, onSetLocalBridge = {}, onUpdateSimulator = {}
        )
    }
}
