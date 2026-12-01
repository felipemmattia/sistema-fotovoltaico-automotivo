package br.senai.tcc.telemetriafv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.senai.tcc.telemetriafv.data.ControllerAlert
import br.senai.tcc.telemetriafv.data.HistoryPeriod
import br.senai.tcc.telemetriafv.data.HistoryPoint
import br.senai.tcc.telemetriafv.data.LocalWeather
import br.senai.tcc.telemetriafv.data.RepositorySnapshot
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.data.TelemetryRepository
import br.senai.tcc.telemetriafv.data.VehicleSettings
import br.senai.tcc.telemetriafv.data.WeatherCondition
import br.senai.tcc.telemetriafv.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class BottomTab(val title: String) {
    OVERVIEW("Visão Geral"),
    DEVICE("Dispositivo"),
    INTELLIGENCE("Inteligência"),
    ACCOUNT("Conta")
}

enum class SubRoute {
    NONE,
    SOLAR_DETAIL,
    BATTERY_DETAIL
}

enum class SimulatedAlertPreset(val shortLabel: String) {
    NONE("Normal"),
    BAT_OVERCHARGE("Sobrecarga Bat."),
    BAT_UNDERVOLT("Subtensão (Aviso)"),
    PV_OVERVOLT("Sobretensão FV"),
    MPPT_FAULT("Falha MPPT")
}

enum class SimulatedWeatherPreset(val shortLabel: String) {
    AUTO_LIVE("Clima Real"),
    SUNNY("Ensolarado"),
    PARTLY_CLOUDY("Parc. Nublado"),
    OVERCAST("100% Nublado"),
    FOG("Neblina"),
    RAIN("Chovendo"),
    HEAVY_RAIN("Chuva Forte"),
    THUNDERSTORM("Trovejando"),
    CLEAR_NIGHT("Noite Limpa")
}

data class BenchSimulatorState(
    val enabled: Boolean = false,
    val simulatedPvWatts: Float = 145f,
    val simulatedSocPercent: Float = 78f,
    val simulatedTempC: Float = 26.5f,
    val simulatedAlert: SimulatedAlertPreset = SimulatedAlertPreset.NONE,
    val simulatedWeather: SimulatedWeatherPreset = SimulatedWeatherPreset.AUTO_LIVE
)

data class AppUiState(
    val currentTab: BottomTab = BottomTab.OVERVIEW,
    val subRoute: SubRoute = SubRoute.NONE,
    val repo: RepositorySnapshot = RepositorySnapshot(),
    val simulator: BenchSimulatorState = BenchSimulatorState()
) {
    val activeReading: TelemetryReading?
        get() {
            if (!simulator.enabled) return if (repo.online) repo.latest else null
            val pvW = simulator.simulatedPvWatts.toDouble().coerceAtLeast(0.0)
            val isMpptFault = simulator.simulatedAlert == SimulatedAlertPreset.MPPT_FAULT
            val batW = if (isMpptFault) 0.0 else pvW * 0.95
            val batV = when (simulator.simulatedAlert) {
                SimulatedAlertPreset.BAT_OVERCHARGE -> 15.85
                SimulatedAlertPreset.BAT_UNDERVOLT -> 11.05
                else -> 12.10 + (simulator.simulatedSocPercent / 100.0) * 1.9 + (if (batW > 20) 0.35 else 0.0)
            }
            val pvV = when {
                simulator.simulatedAlert == SimulatedAlertPreset.PV_OVERVOLT -> 98.4
                pvW > 0.25 -> 27.5 + (pvW / 200.0) * 4.2
                else -> 12.4
            }
            val simAlerts = when (simulator.simulatedAlert) {
                SimulatedAlertPreset.NONE -> emptyList()
                SimulatedAlertPreset.BAT_OVERCHARGE -> listOf(
                    ControllerAlert("BAT_OVERVOLT", "Sobretensão / sobrecarga na bateria", "error", "0x3200")
                )
                SimulatedAlertPreset.BAT_UNDERVOLT -> listOf(
                    ControllerAlert("BAT_UNDERVOLT", "Subtensão na bateria", "warn", "0x3200")
                )
                SimulatedAlertPreset.PV_OVERVOLT -> listOf(
                    ControllerAlert("PV_OVERVOLT", "Sobretensão na entrada FV", "error", "0x3201")
                )
                SimulatedAlertPreset.MPPT_FAULT -> listOf(
                    ControllerAlert("CTRL_FAULT", "Falha interna na controladora MPPT", "error", "0x3201")
                )
            }
            val batReg = when (simulator.simulatedAlert) {
                SimulatedAlertPreset.BAT_OVERCHARGE -> 0x0001
                SimulatedAlertPreset.BAT_UNDERVOLT -> 0x0002
                else -> 0x0000
            }
            val chgReg = when (simulator.simulatedAlert) {
                SimulatedAlertPreset.PV_OVERVOLT -> 0x8000
                SimulatedAlertPreset.MPPT_FAULT -> 0x0002
                else -> if (batW >= 2.0) 0x0008 else 0x0000
            }
            return TelemetryReading(
                id = "sim_bench",
                timestamp = java.time.Instant.now().toString(),
                timestampEpoch = System.currentTimeMillis() / 1000L,
                deviceId = "SIMULADOR_BANCADA",
                online = true,
                pvVoltage = pvV,
                pvCurrent = if (pvW > 0.25 && pvV > 0.1) pvW / pvV else 0.0,
                pvPower = pvW,
                batteryVoltage = batV,
                batteryCurrent = if (batW > 0.25 && batV > 0.1) batW / batV else 0.0,
                batteryPower = batW,
                batterySoc = simulator.simulatedSocPercent.toDouble(),
                externalTemp = simulator.simulatedTempC.toDouble(),
                controllerTemp = simulator.simulatedTempC.toDouble(),
                peakPvPower = maxOf(pvW, repo.latest?.peakPvPower ?: 168.0),
                energyToday = repo.latest?.energyToday ?: 0.64,
                energyTotal = repo.latest?.energyTotal ?: 14.80,
                wifiRssi = -48,
                batteryStatus = batReg,
                chargingStatus = chgReg,
                controllerErrors = simAlerts,
                chargingStage = when {
                    batW < 2.0 -> null
                    simulator.simulatedSocPercent >= 96f -> "Flutuação"
                    else -> "Boost (Absorção)"
                },
                uplinkVia = "bench_simulator"
            )
        }

    /**
     * Clima ativo exibido e aplicado ao ambiente da Amarok:
     * Usa sempre o clima meteorológico real do local, a menos que o usuário selecione
     * manualmente um preset climático no Simulador de Bancada.
     */
    val activeWeather: LocalWeather
        get() {
            val base = repo.weather
            if (!simulator.enabled || simulator.simulatedWeather == SimulatedWeatherPreset.AUTO_LIVE) {
                return base
            }
            val locCity = base.cityName.ifBlank { "Simulação Local" }
            return when (simulator.simulatedWeather) {
                SimulatedWeatherPreset.AUTO_LIVE -> base
                SimulatedWeatherPreset.SUNNY -> base.copy(
                    condition = WeatherCondition.CLEAR,
                    wmoCode = 0,
                    temperatureC = 28.0,
                    cloudCoverPercent = 5,
                    precipitationMm = 0.0,
                    windSpeedKmh = 9.0,
                    humidityPercent = 48,
                    isDay = true,
                    cityName = locCity,
                    isLiveFetched = true
                )
                SimulatedWeatherPreset.PARTLY_CLOUDY -> base.copy(
                    condition = WeatherCondition.PARTLY_CLOUDY,
                    wmoCode = 2,
                    temperatureC = 24.5,
                    cloudCoverPercent = 58,
                    precipitationMm = 0.0,
                    windSpeedKmh = 14.0,
                    humidityPercent = 64,
                    isDay = true,
                    cityName = locCity,
                    isLiveFetched = true
                )
                SimulatedWeatherPreset.OVERCAST -> base.copy(
                    condition = WeatherCondition.OVERCAST,
                    wmoCode = 3,
                    temperatureC = 21.0,
                    cloudCoverPercent = 100,
                    precipitationMm = 0.0,
                    windSpeedKmh = 16.0,
                    humidityPercent = 78,
                    isDay = true,
                    cityName = locCity,
                    isLiveFetched = true
                )
                SimulatedWeatherPreset.FOG -> base.copy(
                    condition = WeatherCondition.FOG,
                    wmoCode = 45,
                    temperatureC = 17.5,
                    cloudCoverPercent = 92,
                    precipitationMm = 0.0,
                    windSpeedKmh = 6.0,
                    humidityPercent = 96,
                    isDay = true,
                    cityName = locCity,
                    isLiveFetched = true
                )
                SimulatedWeatherPreset.RAIN -> base.copy(
                    condition = WeatherCondition.RAIN,
                    wmoCode = 61,
                    temperatureC = 19.5,
                    cloudCoverPercent = 98,
                    precipitationMm = 3.8,
                    windSpeedKmh = 21.0,
                    humidityPercent = 88,
                    isDay = true,
                    cityName = locCity,
                    isLiveFetched = true
                )
                SimulatedWeatherPreset.HEAVY_RAIN -> base.copy(
                    condition = WeatherCondition.HEAVY_RAIN,
                    wmoCode = 65,
                    temperatureC = 18.0,
                    cloudCoverPercent = 100,
                    precipitationMm = 11.4,
                    windSpeedKmh = 34.0,
                    humidityPercent = 94,
                    isDay = true,
                    cityName = locCity,
                    isLiveFetched = true
                )
                SimulatedWeatherPreset.THUNDERSTORM -> base.copy(
                    condition = WeatherCondition.THUNDERSTORM,
                    wmoCode = 95,
                    temperatureC = 18.5,
                    cloudCoverPercent = 100,
                    precipitationMm = 14.2,
                    windSpeedKmh = 38.0,
                    humidityPercent = 93,
                    isDay = true,
                    cityName = locCity,
                    isLiveFetched = true
                )
                SimulatedWeatherPreset.CLEAR_NIGHT -> base.copy(
                    condition = WeatherCondition.CLEAR,
                    wmoCode = 0,
                    temperatureC = 16.5,
                    cloudCoverPercent = 8,
                    precipitationMm = 0.0,
                    windSpeedKmh = 7.0,
                    humidityPercent = 70,
                    isDay = false,
                    cityName = locCity,
                    isLiveFetched = true
                )
            }
        }

    val effectiveOnline: Boolean
        get() = if (simulator.enabled) true else repo.online

    val effectiveHistory: List<HistoryPoint>
        get() = repo.history
}

data class SimulatorUpdate(
    val enabled: Boolean,
    val pvWatts: Float,
    val socPercent: Float,
    val tempC: Float,
    val alertPreset: SimulatedAlertPreset,
    val weatherPreset: SimulatedWeatherPreset = SimulatedWeatherPreset.AUTO_LIVE
)

class TelemetryViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = TelemetryRepository(app.applicationContext)

    private val currentTab = MutableStateFlow(BottomTab.OVERVIEW)
    private val subRoute = MutableStateFlow(SubRoute.NONE)
    private val simulator = MutableStateFlow(BenchSimulatorState())

    val uiState: StateFlow<AppUiState> = combine(
        currentTab,
        subRoute,
        repository.state,
        simulator
    ) { tab, route, snap, sim ->
        AppUiState(
            currentTab = tab,
            subRoute = route,
            repo = snap,
            simulator = sim
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppUiState()
    )

    init {
        repository.start()
    }

    fun selectTab(tab: BottomTab) {
        subRoute.value = SubRoute.NONE
        currentTab.value = tab
    }

    fun openSolarDetail() {
        subRoute.value = SubRoute.SOLAR_DETAIL
    }

    fun openBatteryDetail() {
        subRoute.value = SubRoute.BATTERY_DETAIL
    }

    fun navigateBack(): Boolean {
        return if (subRoute.value != SubRoute.NONE) {
            subRoute.value = SubRoute.NONE
            true
        } else if (currentTab.value != BottomTab.OVERVIEW) {
            currentTab.value = BottomTab.OVERVIEW
            true
        } else {
            false
        }
    }

    fun refreshNow() = repository.refreshNow()

    fun refreshWeatherNow() = repository.refreshWeatherNow()

    fun setThemeMode(mode: ThemeMode) = repository.setThemeMode(mode)

    fun setCustomWeatherCity(city: String) = repository.setCustomWeatherCity(city)

    fun selectPeriod(period: HistoryPeriod) = repository.selectPeriod(period)

    fun saveVehicleSettings(settings: VehicleSettings) = repository.saveVehicleSettings(settings)

    fun setCustomBackendUrl(url: String) = repository.setCustomBackendUrl(url)

    fun setLocalBridgeEnabled(enabled: Boolean) = repository.setLocalBridgeEnabled(enabled)

    fun applySimulatorUpdate(update: SimulatorUpdate) {
        simulator.value = BenchSimulatorState(
            enabled = update.enabled,
            simulatedPvWatts = update.pvWatts.coerceIn(0f, 10_000f),
            simulatedSocPercent = update.socPercent.coerceIn(0f, 100f),
            simulatedTempC = update.tempC.coerceIn(-5f, 65f),
            simulatedAlert = update.alertPreset,
            simulatedWeather = update.weatherPreset
        )
    }
}
