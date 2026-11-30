package br.senai.tcc.telemetriafv.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import br.senai.tcc.telemetriafv.data.HistoryPeriod
import br.senai.tcc.telemetriafv.data.HistoryPoint
import br.senai.tcc.telemetriafv.data.RepositorySnapshot
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.data.TelemetryRepository
import br.senai.tcc.telemetriafv.data.VehicleSettings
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

data class BenchSimulatorState(
    val enabled: Boolean = false,
    val simulatedPvWatts: Float = 145f,
    val simulatedSocPercent: Float = 78f,
    val simulatedTempC: Float = 26.5f
)

data class AppUiState(
    val currentTab: BottomTab = BottomTab.OVERVIEW,
    val subRoute: SubRoute = SubRoute.NONE,
    val repo: RepositorySnapshot = RepositorySnapshot(),
    val simulator: BenchSimulatorState = BenchSimulatorState()
) {
    /**
     * Por padrão (simulator.enabled == false), retorna EXCLUSIVAMENTE a telemetria real ao vivo
     * (ou null quando offline, sem dados falsos). O simulador só atua se ativado manualmente
     * pelo usuário para demonstração de bancada da reatividade 3D (nuvens e fluxo nos cabos).
     */
    val activeReading: TelemetryReading?
        get() {
            if (!simulator.enabled) return if (repo.online) repo.latest else null
            val pvW = simulator.simulatedPvWatts.toDouble()
            val batW = pvW * 0.95
            val batV = 12.10 + (simulator.simulatedSocPercent / 100.0) * 1.9 + (if (pvW > 20) 0.35 else 0.0)
            val pvV = if (pvW > 1.0) 27.5 + (pvW / 200.0) * 4.2 else 12.4
            return TelemetryReading(
                id = "sim_bench",
                timestamp = java.time.Instant.now().toString(),
                timestampEpoch = System.currentTimeMillis() / 1000L,
                deviceId = "SIMULADOR_BANCADA_3D",
                online = true,
                pvVoltage = pvV,
                pvCurrent = if (pvV > 0.1) pvW / pvV else 0.0,
                pvPower = pvW,
                batteryVoltage = batV,
                batteryCurrent = if (batV > 0.1) batW / batV else 0.0,
                batteryPower = batW,
                batterySoc = simulator.simulatedSocPercent.toDouble(),
                externalTemp = simulator.simulatedTempC.toDouble(),
                controllerTemp = simulator.simulatedTempC.toDouble(),
                peakPvPower = maxOf(pvW, repo.latest?.peakPvPower ?: 168.0),
                energyToday = repo.latest?.energyToday ?: 0.64,
                energyTotal = repo.latest?.energyTotal ?: 14.80,
                wifiRssi = -48,
                chargingStage = when {
                    pvW < 2.0 -> null
                    simulator.simulatedSocPercent >= 96f -> "Flutuação"
                    else -> "Boost (Absorção)"
                },
                uplinkVia = "bench_simulator_3d"
            )
        }

    val effectiveOnline: Boolean
        get() = if (simulator.enabled) true else repo.online

    val effectiveHistory: List<HistoryPoint>
        get() = repo.history
}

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

    fun selectPeriod(period: HistoryPeriod) = repository.selectPeriod(period)

    fun saveVehicleSettings(settings: VehicleSettings) = repository.saveVehicleSettings(settings)

    fun setCustomBackendUrl(url: String) = repository.setCustomBackendUrl(url)

    fun setLocalBridgeEnabled(enabled: Boolean) = repository.setLocalBridgeEnabled(enabled)

    fun updateSimulator(
        enabled: Boolean = simulator.value.enabled,
        pvWatts: Float = simulator.value.simulatedPvWatts,
        socPercent: Float = simulator.value.simulatedSocPercent,
        tempC: Float = simulator.value.simulatedTempC
    ) {
        simulator.value = BenchSimulatorState(
            enabled = enabled,
            simulatedPvWatts = pvWatts.coerceIn(0f, 220f),
            simulatedSocPercent = socPercent.coerceIn(0f, 100f),
            simulatedTempC = tempC.coerceIn(-5f, 65f)
        )
    }
}
