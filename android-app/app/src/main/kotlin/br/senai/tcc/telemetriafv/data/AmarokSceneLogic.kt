package br.senai.tcc.telemetriafv.data

import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Tom de atenção visual sincronizado com os avisos de hardware Epever (0x3200–0x3202).
 */
enum class AlertTone {
    NONE,
    WARN,
    ERROR
}

/**
 * Métricas de fluxo de partículas nos cabos seguindo a mesma lógica matemática
 * do SocBarAnimator (barra de carga da bateria com partículas do site web).
 */
data class CableFlowMetrics(
    val hasCurrent: Boolean,
    val isTranslucent: Boolean,
    val effectivePowerWatts: Float,
    val powerNorm: Float,
    val targetParticleCount: Int,
    val baseSpeedPxPerSec: Float,
    val sheenSpeedPerSec: Float,
    val conduitAlpha: Float
)

/**
 * Mapeamento de alertas Modbus/hardware para cada componente físico da Amarok.
 */
data class ComponentAttentionMap(
    val batteryTone: AlertTone = AlertTone.NONE,
    val solarTone: AlertTone = AlertTone.NONE,
    val controllerTone: AlertTone = AlertTone.NONE,
    val pvCableTone: AlertTone = AlertTone.NONE,
    val batteryCableTone: AlertTone = AlertTone.NONE
)

/**
 * Estado reativo consolidado da cena isométrica da Amarok (nuvens, reflexo solar,
 * nível 3D da bateria, fluxo de partículas nos cabos e cores de atenção por falha).
 */
data class AmarokSceneReactiveMetrics(
    val genRatio: Float,
    val cloudFactor: Float,
    val solarReflectionIntensity: Float,
    val batteryFillFraction: Float,
    val pvCableFlow: CableFlowMetrics,
    val batteryCableFlow: CableFlowMetrics,
    val attention: ComponentAttentionMap
)

object AmarokSceneLogic {

    /**
     * Replica exatamente a curva de velocidade e densidade de partículas da barra de carga
     * da bateria no dashboard web (`SocBarAnimator` em `dashboard/frontend/js/app.js`):
     * - Sem corrente (`<= 0.04 A` e `<= 0.25 W`, ou offline): cabo fica translúcido (porém visível) e sem partículas.
     * - Com corrente: `powerNorm = clamp((P / refWatts)^0.55, 0.16, 1.0)`, escalando linearmente
     *   a contagem (`8 + 20 * powerNorm`) e a velocidade (`24 + 120 * powerNorm` px/s).
     */
    fun computeCableFlow(
        online: Boolean,
        powerWatts: Double,
        currentAmps: Double,
        voltageVolts: Double,
        installedSolarWatts: Double
    ): CableFlowMetrics {
        val safePower = if (powerWatts.isFinite()) max(0.0, powerWatts) else 0.0
        val safeCurrent = if (currentAmps.isFinite()) max(0.0, currentAmps) else 0.0
        val safeVoltage = if (voltageVolts.isFinite() && voltageVolts > 0.5) voltageVolts else 12.0
        val safeNominalWp = if (installedSolarWatts.isFinite()) max(50.0, installedSolarWatts) else 200.0

        val hasCurrent = online && (safeCurrent > 0.04 || safePower > 0.25)
        if (!hasCurrent) {
            return CableFlowMetrics(
                hasCurrent = false,
                isTranslucent = true,
                effectivePowerWatts = 0f,
                powerNorm = 0f,
                targetParticleCount = 0,
                baseSpeedPxPerSec = 0f,
                sheenSpeedPerSec = 0f,
                conduitAlpha = 0.38f
            )
        }

        val effectiveWatts = max(safePower, safeCurrent * safeVoltage)
        val refWatts = max(120.0, safeNominalWp * 0.65)
        val powerNorm = (effectiveWatts / refWatts)
            .pow(0.55)
            .coerceIn(0.16, 1.0)
            .toFloat()

        val targetParticles = (8f + powerNorm * 20f).roundToInt()
        val baseSpeed = 24f + powerNorm * 120f
        val sheenSpeed = 0.45f + powerNorm * 1.25f

        return CableFlowMetrics(
            hasCurrent = true,
            isTranslucent = false,
            effectivePowerWatts = effectiveWatts.toFloat(),
            powerNorm = powerNorm,
            targetParticleCount = targetParticles,
            baseSpeedPxPerSec = baseSpeed,
            sheenSpeedPerSec = sheenSpeed,
            conduitAlpha = (0.84f + 0.12f * powerNorm).coerceIn(0.84f, 0.96f)
        )
    }

    /**
     * Classifica todos os alertas ativos nos componentes visuais correspondentes
     * (Bateria, Placa Solar, Controladora MPPT e Cabos), preservando a severidade ("error" vs "warn")
     * para usar a mesma cor do banner de aviso na tela.
     */
    fun mapComponentAttention(
        online: Boolean,
        alerts: List<ControllerAlert>
    ): ComponentAttentionMap {
        if (!online || alerts.isEmpty()) return ComponentAttentionMap()

        fun highestTone(list: List<ControllerAlert>): AlertTone {
            if (list.isEmpty()) return AlertTone.NONE
            return if (list.any { it.severity.equals("error", ignoreCase = true) }) {
                AlertTone.ERROR
            } else {
                AlertTone.WARN
            }
        }

        fun isBatteryAlert(a: ControllerAlert): Boolean {
            val code = a.code.uppercase()
            val lbl = a.label.lowercase()
            return code.startsWith("BAT_") ||
                code == "SYS_VOLT_ERR" ||
                a.register.equals("0x3200", ignoreCase = true) ||
                lbl.contains("bateria") ||
                lbl.contains("sobrecarga") ||
                lbl.contains("lvd")
        }

        fun isSolarAlert(a: ControllerAlert): Boolean {
            val code = a.code.uppercase()
            val lbl = a.label.lowercase()
            return code.startsWith("PV_") ||
                lbl.contains("pain") ||
                lbl.contains("entrada fv") ||
                lbl.contains("solar")
        }

        val batteryAlerts = alerts.filter(::isBatteryAlert)
        val solarAlerts = alerts.filter(::isSolarAlert)
        val controllerAlerts = alerts.filter { !isBatteryAlert(it) && !isSolarAlert(it) }

        val pvCableAlerts = alerts.filter { a ->
            val c = a.code.uppercase()
            isSolarAlert(a) || c == "ANTIREV_MOSFET_SHORT"
        }

        val batCableAlerts = alerts.filter { a ->
            val c = a.code.uppercase()
            c in setOf(
                "BAT_OVERVOLT",
                "BAT_LVD",
                "SYS_VOLT_ERR",
                "CHG_OVERCURRENT",
                "CHG_MOSFET_SHORT",
                "CHG_MOSFET_OPEN",
                "BOOST_OVERVOLT",
                "DIS_OUT_SHORT",
                "DIS_OVERCURRENT"
            ) || a.label.lowercase().contains("sobrecarga")
        }

        return ComponentAttentionMap(
            batteryTone = highestTone(batteryAlerts),
            solarTone = highestTone(solarAlerts),
            controllerTone = highestTone(controllerAlerts),
            pvCableTone = highestTone(pvCableAlerts),
            batteryCableTone = highestTone(batCableAlerts)
        )
    }

    /**
     * Calcula todas as métricas reativas da cena da Amarok a partir da leitura atual.
     */
    fun computeSceneMetrics(
        online: Boolean,
        reading: TelemetryReading?,
        installedSolarWatts: Double
    ): AmarokSceneReactiveMetrics {
        val safeNominalWp = if (installedSolarWatts.isFinite()) max(50.0, installedSolarWatts) else 200.0
        val pvPower = if (online && reading != null && reading.pvPower.isFinite()) max(0.0, reading.pvPower) else 0.0
        val pvCurrent = if (online && reading != null && reading.pvCurrent.isFinite()) max(0.0, reading.pvCurrent) else 0.0
        val pvVoltage = if (online && reading != null && reading.pvVoltage.isFinite()) max(0.0, reading.pvVoltage) else 0.0

        val batPower = if (online && reading != null && reading.batteryPower.isFinite()) max(0.0, reading.batteryPower) else 0.0
        val batCurrent = if (online && reading != null && reading.batteryCurrent.isFinite()) max(0.0, reading.batteryCurrent) else 0.0
        val batVoltage = if (online && reading != null && reading.batteryVoltage.isFinite()) max(0.0, reading.batteryVoltage) else 0.0
        val soc = if (online && reading != null && reading.batterySoc.isFinite()) reading.batterySoc.coerceIn(0.0, 100.0) else 0.0

        val genRatio = if (!online) 0f else (pvPower / safeNominalWp).coerceIn(0.0, 1.0).toFloat()

        // Acima de 75% de geração: céu limpo (cloudFactor = 0). Abaixo de 75%: nuvens crescem até 100% em 0 W.
        val cloudFactor = if (!online) {
            0.88f
        } else {
            ((0.75f - genRatio) / 0.75f).coerceIn(0f, 1f)
        }

        // Reflexo solar na placa cresce suavemente com a potência instantânea (0 em 0 W -> 1.0 em potência nominal)
        val solarReflection = if (!online || genRatio <= 0.01f) {
            0f
        } else {
            (0.12f + 0.88f * genRatio.toDouble().pow(0.75).toFloat()).coerceIn(0f, 1f)
        }

        val pvFlow = computeCableFlow(
            online = online,
            powerWatts = pvPower,
            currentAmps = pvCurrent,
            voltageVolts = pvVoltage,
            installedSolarWatts = safeNominalWp
        )

        val batFlow = computeCableFlow(
            online = online,
            powerWatts = batPower,
            currentAmps = batCurrent,
            voltageVolts = batVoltage,
            installedSolarWatts = safeNominalWp
        )

        val attention = mapComponentAttention(
            online = online,
            alerts = reading?.controllerErrors.orEmpty()
        )

        return AmarokSceneReactiveMetrics(
            genRatio = genRatio,
            cloudFactor = cloudFactor,
            solarReflectionIntensity = solarReflection,
            batteryFillFraction = (soc / 100.0).toFloat().coerceIn(0f, 1f),
            pvCableFlow = pvFlow,
            batteryCableFlow = batFlow,
            attention = attention
        )
    }
}
