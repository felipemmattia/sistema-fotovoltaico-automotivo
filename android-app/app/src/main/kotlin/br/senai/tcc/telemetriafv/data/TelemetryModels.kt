package br.senai.tcc.telemetriafv.data

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

const val DEFAULT_VEHICLE_CITY = "Araraquara"
const val DEFAULT_VEHICLE_REGION = "SP"
const val DEFAULT_VEHICLE_LAT = -21.7946
const val DEFAULT_VEHICLE_LON = -48.1756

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
    OVERCAST("Encoberto", "Encoberto"),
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
    val temperatureC: Double = 26.0,
    val apparentTempC: Double? = null,
    val cloudCoverPercent: Int = 10,
    val precipitationMm: Double = 0.0,
    val windSpeedKmh: Double = 8.0,
    val humidityPercent: Int = 55,
    val isDay: Boolean = true,
    val cityName: String = DEFAULT_VEHICLE_CITY,
    val regionCode: String = DEFAULT_VEHICLE_REGION,
    val latitude: Double = DEFAULT_VEHICLE_LAT,
    val longitude: Double = DEFAULT_VEHICLE_LON,
    val updatedEpochSec: Long = 0L,
    val isLiveFetched: Boolean = false
) {
    val shortLocationLabel: String
        get() = when {
            cityName.isBlank() -> "$DEFAULT_VEHICLE_CITY, $DEFAULT_VEHICLE_REGION"
            regionCode.isNotBlank() && !cityName.contains(regionCode, ignoreCase = true) && regionCode.length <= 3 ->
                "$cityName, $regionCode"
            else -> cityName
        }
}

data class ParsedCityQuery(
    val cityQuery: String,
    val stateCodeHint: String = ""
)

data class GeocodeCandidate(
    val name: String,
    val admin1: String = "",
    val countryCode: String = "",
    val lat: Double,
    val lon: Double
)

data class ResolvedGeoLocation(
    val city: String,
    val region: String,
    val lat: Double,
    val lon: Double
)

object WeatherLocationParser {
    private val VALID_BR_UFS = setOf(
        "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO",
        "MA", "MT", "MS", "MG", "PA", "PB", "PR", "PE", "PI",
        "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO"
    )

    private val KNOWN_PRESETS = listOf(
        ResolvedGeoLocation("Araraquara", "SP", -21.7946, -48.1756),
        ResolvedGeoLocation("São Carlos", "SP", -22.0174, -47.8908),
        ResolvedGeoLocation("Matão", "SP", -21.6033, -48.3658),
        ResolvedGeoLocation("Américo Brasiliense", "SP", -21.7231, -48.1017),
        ResolvedGeoLocation("Ribeirão Preto", "SP", -21.1775, -47.8103),
        ResolvedGeoLocation("Campinas", "SP", -22.9056, -47.0608),
        ResolvedGeoLocation("São Paulo", "SP", -23.5505, -46.6333),
        ResolvedGeoLocation("Franca", "SP", -20.5386, -47.4008),
        ResolvedGeoLocation("Bauru", "SP", -22.3145, -49.0587),
        ResolvedGeoLocation("Curitiba", "PR", -25.4284, -49.2733),
        ResolvedGeoLocation("Joinville", "SC", -26.3044, -48.8464)
    )

    fun normalizeAscii(input: String): String {
        val norm = Normalizer.normalize(input.trim(), Normalizer.Form.NFD)
        return norm.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .lowercase(Locale.ROOT)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun abbreviateBrazilState(stateName: String): String {
        val clean = stateName.trim()
        if (clean.isEmpty()) return ""
        val upper = clean.uppercase(Locale.ROOT)
        if (upper in VALID_BR_UFS) return upper
        return when (normalizeAscii(clean)) {
            "acre" -> "AC"
            "alagoas" -> "AL"
            "amapa" -> "AP"
            "amazonas" -> "AM"
            "bahia" -> "BA"
            "ceara" -> "CE"
            "distrito federal" -> "DF"
            "espirito santo" -> "ES"
            "goias" -> "GO"
            "maranhao" -> "MA"
            "mato grosso" -> "MT"
            "mato grosso do sul" -> "MS"
            "minas gerais" -> "MG"
            "para" -> "PA"
            "paraiba" -> "PB"
            "parana" -> "PR"
            "pernambuco" -> "PE"
            "piaui" -> "PI"
            "rio de janeiro" -> "RJ"
            "rio grande do norte" -> "RN"
            "rio grande do sul" -> "RS"
            "rondonia" -> "RO"
            "roraima" -> "RR"
            "santa catarina" -> "SC"
            "sao paulo", "state of sao paulo" -> "SP"
            "sergipe" -> "SE"
            "tocantins" -> "TO"
            else -> if (clean.length <= 3) upper else ""
        }
    }

    /**
     * Aceita formatos como "Araraquara", "Araraquara, SP", "Araraquara - SP",
     * "Araraquara/SP", "Araraquara SP" ou "Araraquara - São Paulo", extraindo o nome
     * limpo do município para a API Open-Meteo (que falha se receber ", SP" concatenado).
     */
    fun parseCityInput(raw: String): ParsedCityQuery {
        val trimmed = raw.trim().replace(Regex("\\s+"), " ")
        if (trimmed.isBlank()) {
            return ParsedCityQuery(DEFAULT_VEHICLE_CITY, DEFAULT_VEHICLE_REGION)
        }

        val sepMatch = Regex("^(.+?)\\s*(?:,|/|\\s[-–—]\\s|-)\\s*([A-Za-zÀ-ÿ\\s]{2,22})$").find(trimmed)
        if (sepMatch != null) {
            val left = sepMatch.groupValues[1].trim()
            val rightRaw = sepMatch.groupValues[2].trim()
            val uf = abbreviateBrazilState(rightRaw)
            if (left.isNotBlank() && uf in VALID_BR_UFS) {
                return ParsedCityQuery(left, uf)
            }
        }

        val spaceUfMatch = Regex("^(.+?)\\s+([A-Za-z]{2})$").find(trimmed)
        if (spaceUfMatch != null) {
            val left = spaceUfMatch.groupValues[1].trim()
            val uf = spaceUfMatch.groupValues[2].uppercase(Locale.ROOT)
            if (left.length >= 3 && uf in VALID_BR_UFS) {
                return ParsedCityQuery(left, uf)
            }
        }

        return ParsedCityQuery(trimmed, "")
    }

    fun lookupKnownPreset(query: ParsedCityQuery): ResolvedGeoLocation? {
        val key = normalizeAscii(query.cityQuery)
        return KNOWN_PRESETS.firstOrNull { preset ->
            normalizeAscii(preset.city) == key &&
                (query.stateCodeHint.isBlank() || preset.region.equals(query.stateCodeHint, ignoreCase = true))
        }
    }

    fun selectBestGeocodeCandidate(
        candidates: List<GeocodeCandidate>,
        stateCodeHint: String
    ): ResolvedGeoLocation? {
        if (candidates.isEmpty()) return null
        var best: ResolvedGeoLocation? = null
        var bestScore = Int.MIN_VALUE

        candidates.forEachIndexed { i, item ->
            if (!item.lat.isFinite() || !item.lon.isFinite()) return@forEachIndexed
            val name = item.name.trim()
            if (name.isBlank()) return@forEachIndexed
            val countryCode = item.countryCode.trim().uppercase(Locale.ROOT)
            val uf = abbreviateBrazilState(item.admin1)

            var score = (candidates.size - i) * 2
            if (countryCode == "BR") score += 100
            if (stateCodeHint.isNotBlank()) {
                if (uf.equals(stateCodeHint, ignoreCase = true)) {
                    score += 200
                } else if (uf.isNotBlank()) {
                    score -= 150
                }
            }

            if (score > bestScore) {
                bestScore = score
                best = ResolvedGeoLocation(
                    city = name,
                    region = uf.ifBlank { countryCode },
                    lat = item.lat,
                    lon = item.lon
                )
            }
        }
        return best
    }

    fun selectBestGeocodeResult(results: JSONArray?, stateCodeHint: String): ResolvedGeoLocation? {
        if (results == null || results.length() == 0) return null
        val list = ArrayList<GeocodeCandidate>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            list.add(
                GeocodeCandidate(
                    name = item.optString("name", ""),
                    admin1 = item.optString("admin1", ""),
                    countryCode = item.optString("country_code", ""),
                    lat = item.optDouble("latitude", Double.NaN),
                    lon = item.optDouble("longitude", Double.NaN)
                )
            )
        }
        return selectBestGeocodeCandidate(list, stateCodeHint)
    }
}

data class MetNoSnapshot(
    val temperatureC: Double,
    val cloudCoverPercent: Int? = null,
    val precipitationMm: Double = 0.0,
    val humidityPercent: Int? = null,
    val windSpeedKmh: Double? = null,
    val symbolCode: String = ""
)

/**
 * Consenso meteorológico gratuito (sem API key) combinando Open-Meteo (NOAA GFS Seamless)
 * e MET.no / Yr.no (Instituto Meteorológico da Noruega) para reduzir distorções de nuvens e falsas garoas.
 */
object WeatherConsensus {
    fun merge(primary: LocalWeather, metNo: MetNoSnapshot?): LocalWeather {
        if (metNo == null) return primary

        val mergedTemp = (primary.temperatureC * 0.65 + metNo.temperatureC * 0.35).coerceIn(-45.0, 60.0)
        val mergedClouds = if (metNo.cloudCoverPercent != null) {
            (primary.cloudCoverPercent * 0.55 + metNo.cloudCoverPercent * 0.45).roundToInt().coerceIn(0, 100)
        } else {
            primary.cloudCoverPercent
        }
        val mergedHumidity = if (metNo.humidityPercent != null) {
            (primary.humidityPercent * 0.60 + metNo.humidityPercent * 0.40).roundToInt().coerceIn(0, 100)
        } else {
            primary.humidityPercent
        }
        val mergedWind = if (metNo.windSpeedKmh != null) {
            (primary.windSpeedKmh * 0.60 + metNo.windSpeedKmh * 0.40).coerceIn(0.0, 220.0)
        } else {
            primary.windSpeedKmh
        }

        // Precipitação: evita falso positivo quando apenas 1 modelo indica traço leve e o outro marca 0,0 mm
        val p1 = primary.precipitationMm.coerceAtLeast(0.0)
        val p2 = metNo.precipitationMm.coerceAtLeast(0.0)
        val mergedPrecip = when {
            p1 >= 0.4 && p2 >= 0.2 -> max(p1, p2)
            p1 == 0.0 && p2 < 0.5 -> 0.0
            p2 == 0.0 && p1 < 0.5 -> 0.0
            else -> (p1 + p2) * 0.5
        }

        val sym = metNo.symbolCode.lowercase(Locale.ROOT)
        val mergedCondition = when {
            primary.condition == WeatherCondition.THUNDERSTORM || sym.contains("thunder") -> WeatherCondition.THUNDERSTORM
            mergedPrecip >= 3.0 -> WeatherCondition.HEAVY_RAIN
            mergedPrecip >= 0.5 -> WeatherCondition.RAIN
            mergedPrecip >= 0.2 -> WeatherCondition.DRIZZLE
            primary.condition == WeatherCondition.FOG || sym.contains("fog") -> WeatherCondition.FOG
            mergedClouds >= 80 -> WeatherCondition.OVERCAST
            mergedClouds >= 45 -> WeatherCondition.PARTLY_CLOUDY
            mergedClouds >= 20 -> WeatherCondition.MOSTLY_CLEAR
            else -> WeatherCondition.CLEAR
        }

        return primary.copy(
            condition = mergedCondition,
            temperatureC = mergedTemp,
            cloudCoverPercent = mergedClouds,
            precipitationMm = mergedPrecip,
            humidityPercent = mergedHumidity,
            windSpeedKmh = mergedWind
        )
    }
}

object WeatherApiCodeMapper {
    /**
     * Converte códigos oficiais da WeatherAPI.com (1000..1282) para WeatherCondition,
     * respeitando will_it_rain e precip_mm para não exibir chuva ativa quando há apenas
     * baixa chance de pancada isolada.
     */
    fun fromConditionCode(
        code: Int,
        precipitationMm: Double = 0.0,
        cloudCoverPercent: Int = 0,
        willItRain: Boolean = true
    ): WeatherCondition {
        val safePrecip = if (precipitationMm.isFinite()) max(0.0, precipitationMm) else 0.0
        val safeClouds = cloudCoverPercent.coerceIn(0, 100)

        fun byClouds(): WeatherCondition = when {
            safeClouds >= 80 -> WeatherCondition.OVERCAST
            safeClouds >= 45 -> WeatherCondition.PARTLY_CLOUDY
            safeClouds >= 20 -> WeatherCondition.MOSTLY_CLEAR
            else -> WeatherCondition.CLEAR
        }

        return when (code) {
            1000 -> WeatherCondition.CLEAR
            1003 -> if (safeClouds < 30) WeatherCondition.MOSTLY_CLEAR else WeatherCondition.PARTLY_CLOUDY
            1006 -> if (safeClouds >= 80) WeatherCondition.OVERCAST else WeatherCondition.PARTLY_CLOUDY
            1009 -> WeatherCondition.OVERCAST
            1030, 1135, 1147 -> WeatherCondition.FOG
            1087, 1273, 1276, 1279, 1282 -> WeatherCondition.THUNDERSTORM
            1066, 1069, 1072, 1114, 1117, 1204, 1207, 1210, 1213, 1216, 1219, 1222, 1225, 1237, 1249, 1252, 1255, 1258, 1261, 1264 ->
                WeatherCondition.SNOW
            1192, 1195, 1201, 1243, 1246 -> WeatherCondition.HEAVY_RAIN
            1183, 1186, 1189, 1198 -> WeatherCondition.RAIN
            // Pancada isolada / chuva fraca passageira: só anima chuva se confirmada (willItRain ou >= 0,8 mm)
            1063, 1180, 1240 -> when {
                safePrecip >= 0.8 -> WeatherCondition.RAIN
                willItRain && safePrecip >= 0.25 -> WeatherCondition.DRIZZLE
                else -> byClouds()
            }
            1150, 1153, 1168, 1171 -> when {
                safePrecip >= 0.6 -> WeatherCondition.RAIN
                willItRain && safePrecip >= 0.20 -> WeatherCondition.DRIZZLE
                else -> byClouds()
            }
            else -> byClouds()
        }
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

        fun fallbackByClouds(): WeatherCondition = when {
            safeClouds >= 80 -> WeatherCondition.OVERCAST
            safeClouds >= 45 -> WeatherCondition.PARTLY_CLOUDY
            safeClouds >= 20 -> WeatherCondition.MOSTLY_CLEAR
            else -> WeatherCondition.CLEAR
        }

        return when (wmoCode) {
            95, 96, 99 -> WeatherCondition.THUNDERSTORM
            71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
            65, 67, 82 -> WeatherCondition.HEAVY_RAIN
            61, 63, 66, 80, 81 -> if (safePrecip < 0.20) fallbackByClouds() else WeatherCondition.RAIN
            // Filtra traços numéricos de modelo (< 0,20 mm/h) para evitar "garoa fantasma" sem chuva real
            51, 53, 55, 56, 57 -> if (safePrecip < 0.20) fallbackByClouds() else WeatherCondition.DRIZZLE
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
                wmoCode in 60..69 || wmoCode in 80..84 -> if (safePrecip < 0.20) fallbackByClouds() else WeatherCondition.RAIN
                wmoCode in 50..59 -> if (safePrecip < 0.20) fallbackByClouds() else WeatherCondition.DRIZZLE
                wmoCode in 40..49 -> WeatherCondition.FOG
                else -> fallbackByClouds()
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
    val batteryCapacityAh: Double = 100.0,
    val solarKwp: Double = 0.20,
    val vehicleCity: String = DEFAULT_VEHICLE_CITY,
    val vehicleRegion: String = DEFAULT_VEHICLE_REGION,
    val vehicleLat: Double = DEFAULT_VEHICLE_LAT,
    val vehicleLon: Double = DEFAULT_VEHICLE_LON
) {
    val totalBatteryKwh: Double
        get() = (batteryCapacityAh * systemVoltage) / 1000.0

    val installedSolarWatts: Double
        get() = max(50.0, solarKwp * 1000.0)

    val vehicleLocationLabel: String
        get() = when {
            vehicleCity.isBlank() -> "$DEFAULT_VEHICLE_CITY, $DEFAULT_VEHICLE_REGION"
            vehicleRegion.isNotBlank() && !vehicleCity.contains(vehicleRegion, ignoreCase = true) && vehicleRegion.length <= 3 ->
                "$vehicleCity, $vehicleRegion"
            else -> vehicleCity
        }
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

    fun estimatedFullChargeText(
        reading: TelemetryReading?,
        settings: VehicleSettings,
        weather: LocalWeather? = null
    ): String {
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
        if (power < 1.0) {
            return when {
                reading.pvPower >= 1.5 -> "Bateria em espera (sem corrente de recarga)"
                weather != null && !weather.isDay -> "Sem geração solar (período noturno)"
                weather != null && weather.isDay && weather.condition in setOf(
                    WeatherCondition.CLEAR,
                    WeatherCondition.MOSTLY_CLEAR,
                    WeatherCondition.PARTLY_CLOUDY
                ) -> "Sem geração (veículo em local coberto ou sombra)"
                weather != null -> "Sem geração ativa (${weather.condition.displayLabel(weather.isDay).lowercase(Locale.forLanguageTag("pt-BR"))} ou local coberto)"
                else -> "Sem geração ativa (local coberto ou sem sol)"
            }
        }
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
    fun parseSettings(obj: JSONObject?, fallback: VehicleSettings = VehicleSettings()): VehicleSettings {
        if (obj == null) return fallback
        val parsedCity = obj.optString("vehicle_city", "").trim()
        val parsedRegion = obj.optString("vehicle_region", "").trim()
        val parsedLat = obj.optDouble("vehicle_lat", Double.NaN)
        val parsedLon = obj.optDouble("vehicle_lon", Double.NaN)
        return VehicleSettings(
            vehicleName = obj.optString("vehicle_name", fallback.vehicleName).ifBlank { fallback.vehicleName },
            systemVoltage = if (obj.optInt("system_voltage", fallback.systemVoltage) == 24) 24 else 12,
            batteryCapacityAh = obj.optDouble("battery_capacity_ah", fallback.batteryCapacityAh).takeIf { it.isFinite() && it > 0 } ?: fallback.batteryCapacityAh,
            solarKwp = obj.optDouble("solar_kwp", fallback.solarKwp).takeIf { it.isFinite() && it > 0 } ?: fallback.solarKwp,
            vehicleCity = parsedCity.ifBlank { fallback.vehicleCity.ifBlank { DEFAULT_VEHICLE_CITY } },
            vehicleRegion = if (parsedCity.isNotBlank()) parsedRegion else fallback.vehicleRegion.ifBlank { DEFAULT_VEHICLE_REGION },
            vehicleLat = parsedLat.takeIf { it.isFinite() } ?: fallback.vehicleLat,
            vehicleLon = parsedLon.takeIf { it.isFinite() } ?: fallback.vehicleLon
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
     * Faz o parse da resposta da WeatherAPI.com (/v1/current.json?key=...&q=lat,lon&lang=pt&aqi=no).
     */
    fun parseWeatherApiCurrent(
        root: JSONObject?,
        cityName: String,
        regionCode: String = DEFAULT_VEHICLE_REGION,
        fallbackLat: Double = DEFAULT_VEHICLE_LAT,
        fallbackLon: Double = DEFAULT_VEHICLE_LON,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): LocalWeather? {
        val current = root?.optJSONObject("current") ?: return null
        val loc = root.optJSONObject("location")
        val condObj = current.optJSONObject("condition")

        val temp = current.optDouble("temp_c", Double.NaN).takeIf { it.isFinite() }?.coerceIn(-45.0, 60.0) ?: return null
        val feels = current.optDouble("feelslike_c", Double.NaN).takeIf { it.isFinite() }?.coerceIn(-55.0, 65.0)
        val clouds = current.optInt("cloud", 20).coerceIn(0, 100)
        val precip = current.optDouble("precip_mm", 0.0).let { if (it.isFinite()) it.coerceAtLeast(0.0) else 0.0 }
        val wind = current.optDouble("wind_kph", 8.0).let { if (it.isFinite()) it.coerceIn(0.0, 220.0) else 8.0 }
        val humidity = current.optInt("humidity", 60).coerceIn(0, 100)
        val isDay = current.optInt("is_day", 1) != 0
        val condCode = condObj?.optInt("code", 1000) ?: 1000
        val willItRain = if (current.has("will_it_rain")) current.optInt("will_it_rain", 1) != 0 else true
        val lat = loc?.optDouble("lat", fallbackLat)?.takeIf { it.isFinite() } ?: fallbackLat
        val lon = loc?.optDouble("lon", fallbackLon)?.takeIf { it.isFinite() } ?: fallbackLon

        return LocalWeather(
            condition = WeatherApiCodeMapper.fromConditionCode(
                code = condCode,
                precipitationMm = precip,
                cloudCoverPercent = clouds,
                willItRain = willItRain
            ),
            wmoCode = condCode,
            temperatureC = temp,
            apparentTempC = feels,
            cloudCoverPercent = clouds,
            precipitationMm = precip,
            windSpeedKmh = wind,
            humidityPercent = humidity,
            isDay = isDay,
            cityName = cityName.ifBlank { loc?.optString("name", DEFAULT_VEHICLE_CITY) ?: DEFAULT_VEHICLE_CITY },
            regionCode = regionCode,
            latitude = lat,
            longitude = lon,
            updatedEpochSec = current.optLong("last_updated_epoch", nowEpochSec).takeIf { it > 0L } ?: nowEpochSec,
            isLiveFetched = true
        )
    }

    /**
     * Faz o parse da resposta da API Open-Meteo (/v1/forecast?...&current=...)
     * preservando cidade, coordenadas e horário de atualização.
     */
    fun parseOpenMeteoWeather(
        root: JSONObject?,
        cityName: String,
        regionCode: String = DEFAULT_VEHICLE_REGION,
        fallbackLat: Double = DEFAULT_VEHICLE_LAT,
        fallbackLon: Double = DEFAULT_VEHICLE_LON,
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
            cityName = cityName.ifBlank { DEFAULT_VEHICLE_CITY },
            regionCode = regionCode,
            latitude = lat,
            longitude = lon,
            updatedEpochSec = nowEpochSec,
            isLiveFetched = true
        )
    }

    /**
     * Faz o parse da API gratuita MET.no / Yr.no (Locationforecast 2.0 compact, sem API key)
     * para cruzamento de consenso com o Open-Meteo GFS Seamless.
     */
    fun parseMetNoWeather(root: JSONObject?): MetNoSnapshot? {
        val ts0 = root?.optJSONObject("properties")
            ?.optJSONArray("timeseries")
            ?.optJSONObject(0)
            ?.optJSONObject("data") ?: return null
        val details = ts0.optJSONObject("instant")?.optJSONObject("details") ?: return null
        val temp = details.optDouble("air_temperature", Double.NaN).takeIf { it.isFinite() } ?: return null
        val clouds = details.optDouble("cloud_area_fraction", Double.NaN).takeIf { it.isFinite() }?.roundToInt()?.coerceIn(0, 100)
        val humidity = details.optDouble("relative_humidity", Double.NaN).takeIf { it.isFinite() }?.roundToInt()?.coerceIn(0, 100)
        val windMs = details.optDouble("wind_speed", Double.NaN).takeIf { it.isFinite() }
        val next1h = ts0.optJSONObject("next_1_hours")
        val precip1h = next1h?.optJSONObject("details")?.optDouble("precipitation_amount", 0.0)?.takeIf { it.isFinite() }?.coerceAtLeast(0.0) ?: 0.0
        val symbol = next1h?.optJSONObject("summary")?.optString("symbol_code", "").orEmpty()

        return MetNoSnapshot(
            temperatureC = temp.coerceIn(-45.0, 60.0),
            cloudCoverPercent = clouds,
            precipitationMm = precip1h,
            humidityPercent = humidity,
            windSpeedKmh = windMs?.let { (it * 3.6).coerceIn(0.0, 220.0) },
            symbolCode = symbol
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
                cityName = o.optString("city_name", DEFAULT_VEHICLE_CITY),
                regionCode = o.optString("region_code", DEFAULT_VEHICLE_REGION),
                latitude = o.optDouble("latitude", DEFAULT_VEHICLE_LAT),
                longitude = o.optDouble("longitude", DEFAULT_VEHICLE_LON),
                updatedEpochSec = o.optLong("updated_epoch_sec", 0L),
                isLiveFetched = o.optBoolean("is_live_fetched", false)
            )
        } catch (_: Exception) {
            null
        }
    }
}
