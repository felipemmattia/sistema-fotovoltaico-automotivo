package br.senai.tcc.telemetriafv.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class HistoryPeriod(val queryKey: String, val labelPt: String) {
    HOURS("hours", "24 horas (1 min)"),
    DAYS("days", "7 dias (10 min)"),
    WEEKS("weeks", "30 dias (30 min)")
}

enum class WeatherCondition(
    private val dayLabelPt: String,
    private val nightLabelPt: String = dayLabelPt
) {
    CLEAR("Ensolarado", "Céu limpo"),
    MOSTLY_CLEAR("Poucas nuvens", "Poucas nuvens"),
    PARTLY_CLOUDY("Parc. nublado", "Parc. nublado"),
    OVERCAST("100% Nublado", "Encoberto"),
    FOG("Neblina", "Neblina"),
    DRIZZLE("Garoa", "Garoa"),
    RAIN("Chovendo", "Chovendo"),
    HEAVY_RAIN("Chuva forte", "Chuva forte"),
    THUNDERSTORM("Trovejando", "Tempestade"),
    SNOW("Granizo / Frio", "Granizo / Frio");

    fun displayLabel(isDay: Boolean = true): String = if (isDay) dayLabelPt else nightLabelPt
}

data class LocalWeather(
    val condition: WeatherCondition = WeatherCondition.CLEAR,
    val wmoCode: Int = 0,
    val temperatureC: Double = 24.0,
    val apparentTempC: Double? = null,
    val cloudCoverPercent: Int = 15,
    val precipitationMm: Double = 0.0,
    val windSpeedKmh: Double = 8.0,
    val humidityPercent: Int = 62,
    val isDay: Boolean = true,
    val cityName: String = "Clima local",
    val regionCode: String = "",
    val latitude: Double = -23.5505,
    val longitude: Double = -46.6333,
    val updatedEpochSec: Long = 0L,
    val isLiveFetched: Boolean = false
) {
    val shortLocationLabel: String
        get() = when {
            cityName.isBlank() -> "Clima local"
            regionCode.isNotBlank() && !cityName.contains(regionCode, ignoreCase = true) && regionCode.length <= 3 ->
                "$cityName, $regionCode"
            else -> cityName
        }
}

object WeatherCodeMapper {
    /**
     * Converte códigos meteorológicos WMO 4677 (Open-Meteo) + precipitação/nebulosidade
     * para condições ambientais visuais da Amarok.
     */
    fun fromWmoCode(
        wmoCode: Int,
        precipitationMm: Double = 0.0,
        cloudCoverPercent: Int = 0
    ): WeatherCondition {
        val safePrecip = if (precipitationMm.isFinite()) max(0.0, precipitationMm) else 0.0
        val safeClouds = cloudCoverPercent.coerceIn(0, 100)

        return when (wmoCode) {
            95, 96, 99 -> WeatherCondition.THUNDERSTORM
            71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
            65, 67, 82 -> WeatherCondition.HEAVY_RAIN
            61, 63, 66, 80, 81 -> WeatherCondition.RAIN
            51, 53, 55, 56, 57 -> WeatherCondition.DRIZZLE
            45, 48 -> WeatherCondition.FOG
            3 -> when {
                safePrecip >= 2.5 -> WeatherCondition.HEAVY_RAIN
                safePrecip >= 0.4 -> WeatherCondition.RAIN
                else -> WeatherCondition.OVERCAST
            }
            2 -> when {
                safePrecip >= 0.5 -> WeatherCondition.RAIN
                safeClouds >= 92 -> WeatherCondition.OVERCAST
                else -> WeatherCondition.PARTLY_CLOUDY
            }
            1 -> when {
                safePrecip >= 0.5 -> WeatherCondition.RAIN
                safeClouds >= 88 -> WeatherCondition.OVERCAST
                safeClouds >= 45 -> WeatherCondition.PARTLY_CLOUDY
                else -> WeatherCondition.MOSTLY_CLEAR
            }
            0 -> when {
                safePrecip >= 0.5 -> WeatherCondition.RAIN
                safeClouds >= 88 -> WeatherCondition.OVERCAST
                safeClouds >= 45 -> WeatherCondition.PARTLY_CLOUDY
                safeClouds >= 20 -> WeatherCondition.MOSTLY_CLEAR
                else -> WeatherCondition.CLEAR
            }
            else -> when {
                wmoCode >= 90 -> WeatherCondition.THUNDERSTORM
                wmoCode in 70..79 -> WeatherCondition.SNOW
                wmoCode in 60..69 || wmoCode in 80..84 -> WeatherCondition.RAIN
                wmoCode in 50..59 -> WeatherCondition.DRIZZLE
                wmoCode in 40..49 -> WeatherCondition.FOG
                safeClouds >= 85 -> WeatherCondition.OVERCAST
                safeClouds >= 40 -> WeatherCondition.PARTLY_CLOUDY
                else -> WeatherCondition.CLEAR
            }
        }
    }
}

data class ControllerAlert(
    val code: String,
    val label: String,
    val severity: String = "error", // "error" ou "warn"
    val register: String = "0x3200"
)

data class VehicleSettings(
    val vehicleName: String = "Volkswagen Amarok - Prata",
    val systemVoltage: Int = 12,
    val batteryCapacityAh: Double = 80.0,
    val solarKwp: Double = 0.20
) {
    val totalBatteryKwh: Double
        get() = (batteryCapacityAh * systemVoltage) / 1000.0

    val installedSolarWatts: Double
        get() = max(50.0, solarKwp * 1000.0)
}

data class TelemetryReading(
    val id: String = "",
    val timestamp: String = "",
    val timestampEpoch: Long = 0L,
    val deviceId: String = "ESP32S3_EPEVER_01",
    val online: Boolean = false,
    val pvVoltage: Double = 0.0,
    val pvCurrent: Double = 0.0,
    val pvPower: Double = 0.0,
    val batteryVoltage: Double = 0.0,
    val batteryCurrent: Double = 0.0,
    val batteryPower: Double = 0.0,
    val batterySoc: Double = 0.0,
    val externalTemp: Double = 25.0,
    val controllerTemp: Double = 25.0,
    val peakPvPower: Double = 0.0,
    val energyToday: Double = 0.0,
    val energyTotal: Double = 0.0,
    val wifiRssi: Int = -100,
    val batteryStatus: Int = 0,
    val chargingStatus: Int = 0,
    val dischargingStatus: Int = 0,
    val controllerErrors: List<ControllerAlert> = emptyList(),
    val chargingStage: String? = null,
    val uplinkVia: String = "direct",
    val uplinkHops: Int = 0
)

data class HistoryPoint(
    val timestampEpoch: Long,
    val pvPower: Double,
    val batteryPower: Double,
    val batteryVoltage: Double,
    val batterySoc: Double,
    val externalTemp: Double,
    val energyToday: Double
)

object PtBrFormat {
    private val localePtBr = Locale.forLanguageTag("pt-BR")
    private val dateTimeFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
        .withZone(ZoneId.systemDefault())
    private val dateDotFmt = DateTimeFormatter.ofPattern("yyyy.MM.dd")
        .withZone(ZoneId.systemDefault())

    fun dec(value: Double?, decimals: Int = 1): String {
        if (value == null || !value.isFinite()) return "—"
        val nf = NumberFormat.getNumberInstance(localePtBr).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }
        return nf.format(value)
    }

    fun intOrDash(value: Double?): String {
        if (value == null || !value.isFinite()) return "—"
        return value.roundToInt().toString()
    }

    fun formatIsoTimestamp(iso: String?, epochSec: Long? = null): String {
        return try {
            val inst = when {
                !iso.isNullOrBlank() -> Instant.parse(iso)
                epochSec != null && epochSec > 0 -> Instant.ofEpochSecond(epochSec)
                else -> return "Aguardando sincronização..."
            }
            dateTimeFmt.format(inst)
        } catch (_: Exception) {
            iso ?: "—"
        }
    }

    fun formatDateDots(epochSec: Long = Instant.now().epochSecond): String {
        return dateDotFmt.format(Instant.ofEpochSecond(epochSec))
    }
}

/**
 * Decodificador completo de diagnósticos Modbus RTU (0x3200, 0x3201, 0x3202)
 * idêntico ao validators.js do servidor web.
 */
object ModbusDiagnosticsDecoder {
    fun decode(
        batteryStatus: Int,
        chargingStatus: Int,
        dischargingStatus: Int,
        batteryVoltage: Double?,
        pvVoltage: Double?,
        externalTemp: Double?,
        batteryCurrent: Double?,
        systemVoltage: Int = 12,
        existingAlerts: List<ControllerAlert> = emptyList()
    ): Pair<List<ControllerAlert>, String?> {
        val alerts = mutableListOf<ControllerAlert>()
        val seen = mutableSetOf<String>()

        fun add(code: String, label: String, severity: String = "error", reg: String = "0x3200") {
            if (code.isNotBlank() && seen.add(code)) {
                alerts.add(ControllerAlert(code, label, severity, reg))
            }
        }

        existingAlerts.forEach { add(it.code, it.label, it.severity, it.register) }

        val batReg = batteryStatus and 0xFFFF
        val chgReg = chargingStatus and 0xFFFF
        val disReg = dischargingStatus and 0xFFFF

        // 0x3200 — Status da Bateria
        when (batReg and 0x000F) {
            0x01 -> add("BAT_OVERVOLT", "Sobretensão na bateria", "error", "0x3200")
            0x02 -> add("BAT_UNDERVOLT", "Subtensão na bateria", "warn", "0x3200")
            0x03 -> add("BAT_LVD", "Desconexão por descarga profunda (LVD)", "error", "0x3200")
            0x04 -> add("BAT_FAULT", "Falha interna na bateria", "error", "0x3200")
        }
        when ((batReg shr 4) and 0x000F) {
            0x01 -> add("BAT_OVERTEMP", "Superaquecimento na bateria", "error", "0x3200")
            0x02 -> add("BAT_LOWTEMP", "Temperatura baixa crítica na bateria", "warn", "0x3200")
        }
        if ((batReg and 0x0100) != 0) add("BAT_INT_RES", "Resistência interna anormal", "warn", "0x3200")
        if ((batReg and 0x8000) != 0) add("SYS_VOLT_ERR", "Erro de tensão nominal do sistema", "error", "0x3200")

        // 0x3201 — Status do Equipamento de Carregamento
        when ((chgReg shr 14) and 0x0003) {
            0x02 -> add("PV_OVERVOLT", "Sobretensão na entrada FV", "error", "0x3201")
            0x03 -> add("PV_VOLT_ERR", "Erro de tensão na entrada FV", "error", "0x3201")
        }
        if ((chgReg and 0x2000) != 0) add("CHG_MOSFET_SHORT", "MOSFET de carga em curto", "error", "0x3201")
        if ((chgReg and 0x1000) != 0) add("CHG_MOSFET_OPEN", "MOSFET de carga aberto", "error", "0x3201")
        if ((chgReg and 0x0800) != 0) add("ANTIREV_MOSFET_SHORT", "MOSFET anti-reverso em curto", "error", "0x3201")
        if ((chgReg and 0x0400) != 0) add("PV_OVERCURRENT", "Sobrecorrente na entrada FV", "error", "0x3201")
        if ((chgReg and 0x0200) != 0) add("LOAD_OVERCURRENT", "Sobrecorrente na saída Load", "error", "0x3201")
        if ((chgReg and 0x0100) != 0) add("LOAD_SHORT", "Curto-circuito na saída Load", "error", "0x3201")
        if ((chgReg and 0x0080) != 0) add("LOAD_MOSFET_SHORT", "MOSFET de saída Load em curto", "error", "0x3201")
        if ((chgReg and 0x0040) != 0) add("CIRCUIT_DISEQ", "Desequilíbrio nos circuitos internos", "warn", "0x3201")
        if ((chgReg and 0x0010) != 0) add("PV_SHORT", "Entrada FV em curto-circuito", "error", "0x3201")
        if ((chgReg and 0x0002) != 0) add("CTRL_FAULT", "Falha interna na controladora MPPT", "error", "0x3201")

        val chargingStage = when ((chgReg shr 2) and 0x0003) {
            1 -> "Flutuação"
            2 -> "Boost (Absorção)"
            3 -> "Equalização"
            else -> null
        }

        // 0x3202 — Status da Descarga
        if ((disReg and 0x0800) != 0) add("DIS_OUT_SHORT", "Curto na saída de descarga", "error", "0x3202")
        if ((disReg and 0x0400) != 0) add("DIS_STOP_ERR", "Falha ao interromper descarga", "error", "0x3202")
        if ((disReg and 0x0100) != 0) add("DIS_VOLT_ABNORMAL", "Tensão de saída anormal", "warn", "0x3202")
        if ((disReg and 0x0040) != 0) add("HV_SIDE_SHORT", "Curto no barramento HV", "error", "0x3202")
        if ((disReg and 0x0020) != 0) add("BOOST_OVERVOLT", "Sobretensão no estágio Boost", "error", "0x3202")
        if ((disReg and 0x0010) != 0) add("DIS_OVERCURRENT", "Sobrecorrente na saída", "error", "0x3202")

        // Limites físicos redundantes
        val scale = if (systemVoltage == 24) 2.0 else 1.0
        if (batteryVoltage != null && batteryVoltage > 0.5) {
            when {
                batteryVoltage >= 15.5 * scale -> add("BAT_OVERVOLT", "Sobretensão na bateria", "error", "0x3200")
                batteryVoltage <= 10.6 * scale -> add("BAT_LVD", "Tensão crítica de descarga (LVD)", "error", "0x3200")
                batteryVoltage <= 11.2 * scale -> add("BAT_UNDERVOLT", "Subtensão na bateria", "warn", "0x3200")
            }
        }
        if (pvVoltage != null && pvVoltage >= 95.0) {
            add("PV_OVERVOLT", "Sobretensão nos painéis FV", "error", "0x3201")
        }
        if (externalTemp != null) {
            when {
                externalTemp >= 50.0 -> add("BAT_OVERTEMP", "Superaquecimento crítico na bateria", "error", "0x3200")
                externalTemp >= 44.0 -> add("BAT_OVERTEMP_WARN", "Temperatura elevada na bateria", "warn", "0x3200")
            }
        }
        if (batteryCurrent != null && batteryCurrent > 20.0) {
            add("CHG_OVERCURRENT", "Corrente acima do nominal (20 A)", "warn", "0x3201")
        }

        return alerts to chargingStage
    }
}

object EnergyAnalytics {
    fun remainingBatteryKwh(soc: Double?, settings: VehicleSettings): Double? {
        if (soc == null || !soc.isFinite()) return null
        return settings.totalBatteryKwh * (soc.coerceIn(0.0, 100.0) / 100.0)
    }

    fun mpptEfficiencyPercent(pvPower: Double?, batPower: Double?): Double? {
        if (pvPower == null || batPower == null || pvPower <= 1.0) return null
        return ((batPower / pvPower) * 100.0).coerceIn(0.0, 99.8)
    }

    fun estimatedFullChargeText(reading: TelemetryReading?, settings: VehicleSettings): String {
        if (reading == null || !reading.online) return "Aguardando telemetria ao vivo"
        val soc = reading.batterySoc.coerceIn(0.0, 100.0)
        if (soc >= 99.5) return "Carga completa atingida (100%)"
        val hasCtrlBlock = reading.controllerErrors.any {
            it.code.equals("CTRL_FAULT", ignoreCase = true) ||
                it.code.equals("CHG_MOSFET_OPEN", ignoreCase = true)
        }
        val power = when {
            hasCtrlBlock -> 0.0
            reading.batteryPower >= 1.0 -> reading.batteryPower
            reading.batteryCurrent > 0.05 && reading.batteryVoltage > 0.5 -> reading.batteryCurrent * reading.batteryVoltage
            else -> 0.0
        }
        if (power < 1.0) return "Em espera solar (sem geração ativa)"
        val totalWh = settings.batteryCapacityAh * settings.systemVoltage
        val remainingWh = totalWh * (1.0 - soc / 100.0)
        val hours = remainingWh / power
        if (hours > 48.0) return "> 48 h no ritmo atual"
        val wholeHours = hours.toInt()
        val mins = ((hours - wholeHours) * 60.0).roundToInt().coerceIn(0, 59)
        return if (wholeHours > 0) "~${wholeHours}h ${mins}min para 100%" else "~${max(1, mins)} min para 100%"
    }

    fun batteryStateTitle(reading: TelemetryReading?): String {
        if (reading == null || !reading.online) return "Sistema offline"
        val isReceivingCharge = reading.batteryPower >= 1.5 || reading.batteryCurrent > 0.08
        return when {
            isReceivingCharge && reading.batterySoc >= 99.5 &&
                reading.controllerErrors.none { it.code.equals("BAT_OVERVOLT", ignoreCase = true) } ->
                "Bateria em flutuação"
            isReceivingCharge -> {
                val stg = reading.chargingStage
                if (!stg.isNullOrBlank()) "Carregando · $stg" else "Bateria carregando"
            }
            reading.chargingStage == "Flutuação" -> "Bateria em flutuação"
            else -> "Bateria em espera"
        }
    }

    data class EnvironmentalImpact(
        val co2Value: Double,
        val co2Unit: String,
        val treesCount: Double,
        val coalValue: Double,
        val coalUnit: String,
        val totalKwhBasis: Double
    )

    fun computeEnvironmentalImpact(energyTotalKwh: Double): EnvironmentalImpact {
        val kwh = max(0.0, energyTotalKwh)
        val co2Kg = kwh * 0.785
        val coalKg = kwh * 0.400
        val trees = (co2Kg / 1000.0) * 15.85

        return if (co2Kg >= 10.0 || kwh == 0.0) {
            EnvironmentalImpact(
                co2Value = co2Kg / 1000.0,
                co2Unit = "t",
                treesCount = trees,
                coalValue = coalKg / 1000.0,
                coalUnit = "t",
                totalKwhBasis = kwh
            )
        } else {
            EnvironmentalImpact(
                co2Value = co2Kg,
                co2Unit = "kg",
                treesCount = trees,
                coalValue = coalKg,
                coalUnit = "kg",
                totalKwhBasis = kwh
            )
        }
    }
}

object TelemetryJsonParser {
    fun parseSettings(obj: JSONObject?): VehicleSettings {
        if (obj == null) return VehicleSettings()
        return VehicleSettings(
            vehicleName = obj.optString("vehicle_name", "Volkswagen Amarok - Prata").ifBlank { "Volkswagen Amarok - Prata" },
            systemVoltage = if (obj.optInt("system_voltage", 12) == 24) 24 else 12,
            batteryCapacityAh = obj.optDouble("battery_capacity_ah", 80.0).takeIf { it.isFinite() && it > 0 } ?: 80.0,
            solarKwp = obj.optDouble("solar_kwp", 0.20).takeIf { it.isFinite() && it > 0 } ?: 0.20
        )
    }

    fun parseReading(obj: JSONObject?, systemVoltage: Int = 12, forceOnline: Boolean? = null): TelemetryReading? {
        if (obj == null) return null
        val existingErrs = mutableListOf<ControllerAlert>()
        val errArr: JSONArray? = obj.optJSONArray("controller_errors")
        if (errArr != null) {
            for (i in 0 until errArr.length()) {
                val item = errArr.optJSONObject(i)
                if (item != null) {
                    existingErrs.add(
                        ControllerAlert(
                            code = item.optString("code", "ERR_$i"),
                            label = item.optString("label", "Alerta na controladora"),
                            severity = item.optString("severity", "error"),
                            register = item.optString("register", "0x3200")
                        )
                    )
                }
            }
        }

        val pvV = obj.optDouble("pv_voltage", 0.0).coerceIn(0.0, 120.0)
        val pvI = obj.optDouble("pv_current", 0.0).coerceIn(0.0, 30.0)
        val pvP = obj.optDouble("pv_power", 0.0).coerceIn(0.0, 1000.0)
        val batV = obj.optDouble("battery_voltage", 0.0).coerceIn(0.0, 36.0)
        val batI = obj.optDouble("battery_current", 0.0).coerceIn(0.0, 30.0)
        val batP = obj.optDouble("battery_power", 0.0).coerceIn(0.0, 1000.0)
        val soc = obj.optDouble("battery_soc", 0.0).coerceIn(0.0, 100.0)
        val extT = obj.optDouble("external_temp", 25.0).coerceIn(-40.0, 85.0)
        val ctrlT = obj.optDouble("controller_temp", extT).coerceIn(-40.0, 85.0)
        val batStat = obj.optInt("battery_status", 0)
        val chgStat = obj.optInt("charging_status", 0)
        val disStat = obj.optInt("discharging_status", 0)

        val (decodedAlerts, decodedStage) = ModbusDiagnosticsDecoder.decode(
            batteryStatus = batStat,
            chargingStatus = chgStat,
            dischargingStatus = disStat,
            batteryVoltage = batV,
            pvVoltage = pvV,
            externalTemp = extT,
            batteryCurrent = batI,
            systemVoltage = systemVoltage,
            existingAlerts = existingErrs
        )

        val serverStage = obj.optString("charging_stage", "").takeIf { it.isNotBlank() && it != "null" }
        val online = forceOnline ?: obj.optBoolean("online", true)

        return TelemetryReading(
            id = obj.optString("id", ""),
            timestamp = obj.optString("timestamp", ""),
            timestampEpoch = obj.optLong("timestamp_epoch", System.currentTimeMillis() / 1000L),
            deviceId = obj.optString("device_id", "ESP32S3_EPEVER_01"),
            online = online,
            pvVoltage = pvV,
            pvCurrent = pvI,
            pvPower = pvP,
            batteryVoltage = batV,
            batteryCurrent = batI,
            batteryPower = batP,
            batterySoc = soc,
            externalTemp = extT,
            controllerTemp = ctrlT,
            peakPvPower = max(pvP, obj.optDouble("peak_pv_power", 0.0)),
            energyToday = max(0.0, obj.optDouble("energy_today", 0.0)),
            energyTotal = max(0.0, obj.optDouble("energy_total", 0.0)),
            wifiRssi = obj.optInt("wifi_rssi", -100),
            batteryStatus = batStat,
            chargingStatus = chgStat,
            dischargingStatus = disStat,
            controllerErrors = decodedAlerts,
            chargingStage = serverStage ?: decodedStage,
            uplinkVia = obj.optString("uplink_via", "direct"),
            uplinkHops = obj.optInt("uplink_hops", 0)
        )
    }

    fun parseHistory(arr: JSONArray?): List<HistoryPoint> {
        if (arr == null) return emptyList()
        val list = ArrayList<HistoryPoint>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val ts = o.optLong("timestamp_epoch", 0L)
            if (ts <= 0L) continue
            list.add(
                HistoryPoint(
                    timestampEpoch = ts,
                    pvPower = o.optDouble("pv_power", 0.0).coerceAtLeast(0.0),
                    batteryPower = o.optDouble("battery_power", 0.0).coerceAtLeast(0.0),
                    batteryVoltage = o.optDouble("battery_voltage", 0.0).coerceAtLeast(0.0),
                    batterySoc = o.optDouble("battery_soc", 0.0).coerceIn(0.0, 100.0),
                    externalTemp = o.optDouble("external_temp", 25.0),
                    energyToday = o.optDouble("energy_today", 0.0).coerceAtLeast(0.0)
                )
            )
        }
        return list
    }

    /**
     * Faz o parse da resposta da API Open-Meteo (/v1/forecast?...&current=...)
     * preservando cidade, coordenadas e horário de atualização.
     */
    fun parseOpenMeteoWeather(
        root: JSONObject?,
        cityName: String,
        regionCode: String = "",
        fallbackLat: Double = -23.5505,
        fallbackLon: Double = -46.6333,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): LocalWeather? {
        val current = root?.optJSONObject("current") ?: return null
        val temp = current.optDouble("temperature_2m", 24.0).let { if (it.isFinite()) it.coerceIn(-45.0, 60.0) else 24.0 }
        val apparent = current.optDouble("apparent_temperature", Double.NaN).takeIf { it.isFinite() }?.coerceIn(-55.0, 65.0)
        val clouds = current.optInt("cloud_cover", 20).coerceIn(0, 100)
        val precip = listOf(
            current.optDouble("precipitation", 0.0),
            current.optDouble("rain", 0.0),
            current.optDouble("showers", 0.0)
        ).filter { it.isFinite() }.maxOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val wind = current.optDouble("wind_speed_10m", 8.0).let { if (it.isFinite()) it.coerceIn(0.0, 220.0) else 8.0 }
        val humidity = current.optInt("relative_humidity_2m", 60).coerceIn(0, 100)
        val isDay = current.optInt("is_day", 1) != 0
        val wmo = current.optInt("weather_code", 0)
        val lat = root.optDouble("latitude", fallbackLat).let { if (it.isFinite()) it else fallbackLat }
        val lon = root.optDouble("longitude", fallbackLon).let { if (it.isFinite()) it else fallbackLon }

        return LocalWeather(
            condition = WeatherCodeMapper.fromWmoCode(wmo, precip, clouds),
            wmoCode = wmo,
            temperatureC = temp,
            apparentTempC = apparent,
            cloudCoverPercent = clouds,
            precipitationMm = precip,
            windSpeedKmh = wind,
            humidityPercent = humidity,
            isDay = isDay,
            cityName = cityName.ifBlank { "Clima local" },
            regionCode = regionCode,
            latitude = lat,
            longitude = lon,
            updatedEpochSec = nowEpochSec,
            isLiveFetched = true
        )
    }

    fun serializeWeather(w: LocalWeather): String = JSONObject().apply {
        put("condition", w.condition.name)
        put("wmo_code", w.wmoCode)
        put("temperature_c", w.temperatureC)
        if (w.apparentTempC != null) put("apparent_temp_c", w.apparentTempC)
        put("cloud_cover", w.cloudCoverPercent)
        put("precipitation_mm", w.precipitationMm)
        put("wind_kmh", w.windSpeedKmh)
        put("humidity", w.humidityPercent)
        put("is_day", w.isDay)
        put("city_name", w.cityName)
        put("region_code", w.regionCode)
        put("latitude", w.latitude)
        put("longitude", w.longitude)
        put("updated_epoch_sec", w.updatedEpochSec)
        put("is_live_fetched", w.isLiveFetched)
    }.toString()

    fun parseCachedWeather(rawJson: String?): LocalWeather? {
        if (rawJson.isNullOrBlank()) return null
        return try {
            val o = JSONObject(rawJson)
            val condName = o.optString("condition", WeatherCondition.CLEAR.name)
            val cond = WeatherCondition.entries.firstOrNull { it.name == condName } ?: WeatherCondition.CLEAR
            LocalWeather(
                condition = cond,
                wmoCode = o.optInt("wmo_code", 0),
                temperatureC = o.optDouble("temperature_c", 24.0),
                apparentTempC = o.optDouble("apparent_temp_c", Double.NaN).takeIf { it.isFinite() },
                cloudCoverPercent = o.optInt("cloud_cover", 15).coerceIn(0, 100),
                precipitationMm = o.optDouble("precipitation_mm", 0.0).coerceAtLeast(0.0),
                windSpeedKmh = o.optDouble("wind_kmh", 8.0).coerceAtLeast(0.0),
                humidityPercent = o.optInt("humidity", 60).coerceIn(0, 100),
                isDay = o.optBoolean("is_day", true),
                cityName = o.optString("city_name", "Clima local"),
                regionCode = o.optString("region_code", ""),
                latitude = o.optDouble("latitude", -23.5505),
                longitude = o.optDouble("longitude", -46.6333),
                updatedEpochSec = o.optLong("updated_epoch_sec", 0L),
                isLiveFetched = o.optBoolean("is_live_fetched", false)
            )
        } catch (_: Exception) {
            null
        }
    }
}
