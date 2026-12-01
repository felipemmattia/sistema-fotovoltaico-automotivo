package br.senai.tcc.telemetriafv.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.content.ContextCompat
import br.senai.tcc.telemetriafv.ui.theme.ThemeMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min

data class RepositorySnapshot(
    val online: Boolean = false,
    val wsConnected: Boolean = false,
    val activeBackendUrl: String = "",
    val customBackendUrl: String = "",
    val localBridgeEnabled: Boolean = true,
    val discoveredEspIp: String? = null,
    val meshNodes: Int = 0,
    val secondsSinceLastPacket: Int? = null,
    val latest: TelemetryReading? = null,
    val history: List<HistoryPoint> = emptyList(),
    val selectedPeriod: HistoryPeriod = HistoryPeriod.HOURS,
    val settings: VehicleSettings = VehicleSettings(),
    val pendingSettingsSync: Boolean = false,
    val tempMinToday: Double? = null,
    val tempMaxToday: Double? = null,
    val weather: LocalWeather = LocalWeather(),
    val customWeatherCity: String = "",
    val themeMode: ThemeMode = ThemeMode.LIGHT,
    val lastSyncError: String? = null
)

class TelemetryRepository(private val appContext: Context) {
    private val prefs = appContext.getSharedPreferences("telemetria_fv_prefs", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val localEspHttpClient = OkHttpClient.Builder()
        .connectTimeout(1200, TimeUnit.MILLISECONDS)
        .readTimeout(2500, TimeUnit.MILLISECONDS)
        .build()

    private val _state = MutableStateFlow(loadInitialSnapshot())
    val state: StateFlow<RepositorySnapshot> = _state.asStateFlow()

    private var webSocket: WebSocket? = null
    private var pollJob: Job? = null
    private var localBridgeJob: Job? = null
    private var weatherJob: Job? = null
    private var lastServerPacketEpochMs: Long = 0L

    companion object {
        const val OFFICIAL_DOMAIN_URL = "https://telemetriafv.duckdns.org"
        private const val RAW_RUNTIME_CONFIG =
            "https://raw.githubusercontent.com/felipemmattia/sistema-fotovoltaico-automotivo/gh-pages/runtime-config.json"
        private const val DUCK_RUNTIME_CONFIG =
            "https://telemetriafv.duckdns.org/runtime-config.json"

        private val ESP_SENSOR_MAP = listOf(
            "pv_voltage" to "Tensão de Entrada FV (Painel)",
            "pv_current" to "Corrente de Entrada FV (Painel)",
            "pv_power" to "Potência de Entrada FV (Painel)",
            "battery_voltage" to "Tensão de Carga Bateria",
            "battery_current" to "Corrente de Carga Bateria",
            "battery_power" to "Potência de Saída (Carga Bateria)",
            "battery_soc" to "Estado de Carga Bateria (SOC)",
            "external_temp" to "Temperatura da Bateria (Sensor Externo)",
            "energy_today" to "Energia Gerada Hoje",
            "energy_total" to "Energia Gerada Acumulada Total",
            "wifi_rssi" to "WiFi Signal RSSI",
            "battery_status" to "Registrador de Status da Bateria (0x3200)",
            "charging_status" to "Registrador de Status do Carregador (0x3201)",
            "discharging_status" to "Registrador de Status da Descarga (0x3202)"
        )
    }

    private fun loadInitialSnapshot(): RepositorySnapshot {
        val savedSettings = VehicleSettings(
            vehicleName = prefs.getString("vehicle_name", "Volkswagen Amarok - Prata") ?: "Volkswagen Amarok - Prata",
            systemVoltage = prefs.getInt("system_voltage", 12).let { if (it == 24) 24 else 12 },
            batteryCapacityAh = prefs.getFloat("battery_capacity_ah", 80f).toDouble(),
            solarKwp = prefs.getFloat("solar_kwp", 0.20f).toDouble()
        )
        val customUrl = prefs.getString("custom_backend_url", "") ?: ""
        val bridgeOn = prefs.getBoolean("local_bridge_enabled", true)
        val pendingSync = prefs.getBoolean("pending_settings_sync", false)
        val themeMode = ThemeMode.fromKey(prefs.getString("theme_mode", ThemeMode.LIGHT.storageKey))
        val customCity = prefs.getString("custom_weather_city", "") ?: ""
        val cachedWeather = TelemetryJsonParser.parseCachedWeather(prefs.getString("cached_weather_json", null))
            ?: LocalWeather()

        return RepositorySnapshot(
            customBackendUrl = customUrl,
            localBridgeEnabled = bridgeOn,
            settings = savedSettings,
            pendingSettingsSync = pendingSync,
            weather = cachedWeather,
            customWeatherCity = customCity,
            themeMode = themeMode
        )
    }

    fun start() {
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            resolveBackendOrigin()
            connectWebSocket()
            fetchSettingsFromServer()
            fetchLatestAndHistory(includeHistory = true)

            var tick = 0
            while (isActive) {
                delay(5000L)
                tick++
                checkStrictOfflineTimeout()
                if (_state.value.pendingSettingsSync) {
                    pushPendingSettings()
                }
                if (!_state.value.wsConnected || tick % 3 == 0) {
                    if (!_state.value.wsConnected && tick % 3 == 0) {
                        resolveBackendOrigin()
                        connectWebSocket()
                    }
                    fetchLatestAndHistory(includeHistory = (tick % 6 == 0))
                }
            }
        }

        weatherJob = scope.launch {
            fetchLocalWeather()
            while (isActive) {
                delay(10 * 60 * 1000L) // Atualiza o clima local a cada 10 minutos
                fetchLocalWeather()
            }
        }

        localBridgeJob = scope.launch {
            while (isActive) {
                delay(4500L)
                if (_state.value.localBridgeEnabled) {
                    val elapsedSinceRemote = System.currentTimeMillis() - lastServerPacketEpochMs
                    if (!_state.value.online || elapsedSinceRemote > 16000L) {
                        pollLocalEsp32Bridge()
                    }
                }
            }
        }
    }

    fun refreshNow() {
        scope.launch {
            launch { fetchLocalWeather() }
            resolveBackendOrigin()
            connectWebSocket()
            if (_state.value.pendingSettingsSync) pushPendingSettings()
            fetchSettingsFromServer()
            fetchLatestAndHistory(includeHistory = true)
        }
    }

    fun refreshWeatherNow() {
        scope.launch {
            fetchLocalWeather()
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.storageKey).apply()
        _state.update { it.copy(themeMode = mode) }
    }

    fun setCustomWeatherCity(city: String) {
        val clean = city.trim()
        prefs.edit().putString("custom_weather_city", clean).apply()
        _state.update { it.copy(customWeatherCity = clean) }
        scope.launch { fetchLocalWeather() }
    }

    fun selectPeriod(period: HistoryPeriod) {
        _state.update { it.copy(selectedPeriod = period) }
        scope.launch {
            fetchHistory(period)
        }
    }

    fun setLocalBridgeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("local_bridge_enabled", enabled).apply()
        _state.update { it.copy(localBridgeEnabled = enabled, discoveredEspIp = if (enabled) it.discoveredEspIp else null) }
    }

    fun setCustomBackendUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        prefs.edit().putString("custom_backend_url", clean).apply()
        _state.update { it.copy(customBackendUrl = clean) }
        refreshNow()
    }

    fun saveVehicleSettings(newSettings: VehicleSettings) {
        prefs.edit()
            .putString("vehicle_name", newSettings.vehicleName)
            .putInt("system_voltage", newSettings.systemVoltage)
            .putFloat("battery_capacity_ah", newSettings.batteryCapacityAh.toFloat())
            .putFloat("solar_kwp", newSettings.solarKwp.toFloat())
            .putBoolean("pending_settings_sync", true)
            .apply()

        _state.update { it.copy(settings = newSettings, pendingSettingsSync = true) }
        scope.launch { pushPendingSettings() }
    }

    private data class ResolvedCoordinates(
        val lat: Double,
        val lon: Double,
        val city: String,
        val region: String
    )

    @SuppressLint("MissingPermission")
    private fun getLastCoarseDeviceCoordinates(): Pair<Double, Double>? {
        val hasPerm = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPerm) return null
        return try {
            val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
            val providers = listOf(
                LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER,
                LocationManager.GPS_PROVIDER
            )
            val best = providers
                .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
                .maxByOrNull { it.time }
            if (best != null && best.latitude.isFinite() && best.longitude.isFinite()) {
                best.latitude to best.longitude
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveCoordinatesForWeather(): ResolvedCoordinates {
        val curWeather = _state.value.weather
        val customCity = _state.value.customWeatherCity

        // 1. Cidade definida manualmente pelo usuário via Geocoding Open-Meteo
        if (customCity.isNotBlank()) {
            try {
                val enc = URLEncoder.encode(customCity, "UTF-8")
                val url = "https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=1&language=pt&format=json"
                httpClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val root = JSONObject(resp.body?.string().orEmpty())
                        val first = root.optJSONArray("results")?.optJSONObject(0)
                        if (first != null) {
                            val lat = first.optDouble("latitude", Double.NaN)
                            val lon = first.optDouble("longitude", Double.NaN)
                            val name = first.optString("name", customCity)
                            val admin = first.optString("admin1", "")
                            if (lat.isFinite() && lon.isFinite()) {
                                return ResolvedCoordinates(lat, lon, name, abbreviateBrazilState(admin))
                            }
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 2. Coordenada local do Android (se permissão já estiver concedida) + Reverse Geocode gratuito
        val deviceLoc = getLastCoarseDeviceCoordinates()
        if (deviceLoc != null) {
            val (lat, lon) = deviceLoc
            var city = curWeather.cityName.takeIf { it != "Clima local" }.orEmpty()
            var region = curWeather.regionCode
            try {
                val revUrl = String.format(
                    Locale.US,
                    "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=%.4f&longitude=%.4f&localityLanguage=pt",
                    lat,
                    lon
                )
                httpClient.newCall(Request.Builder().url(revUrl).get().build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val o = JSONObject(resp.body?.string().orEmpty())
                        city = o.optString("city", "").ifBlank { o.optString("locality", city) }
                        val subdiv = o.optString("principalSubdivisionCode", "")
                            .substringAfter("-", "")
                            .ifBlank { abbreviateBrazilState(o.optString("principalSubdivision", "")) }
                        if (subdiv.isNotBlank()) region = subdiv
                    }
                }
            } catch (_: Exception) {
            }
            return ResolvedCoordinates(lat, lon, city.ifBlank { "Local atual" }, region)
        }

        // 3. Geolocalização automática por IP via HTTPS (sem exigir permissão invasiva)
        val geoUrls = listOf(
            "https://ipwho.is/?lang=pt-BR",
            "https://get.geojs.io/v1/ip/geo.json",
            "https://ipapi.co/json/"
        )
        for (gUrl in geoUrls) {
            try {
                httpClient.newCall(Request.Builder().url(gUrl).get().build()).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val o = JSONObject(resp.body?.string().orEmpty())
                        val lat = o.optString("latitude", "").toDoubleOrNull()
                            ?: o.optDouble("latitude", Double.NaN)
                        val lon = o.optString("longitude", "").toDoubleOrNull()
                            ?: o.optDouble("longitude", Double.NaN)
                        val city = o.optString("city", "")
                        val region = o.optString("region_code", "")
                            .ifBlank { abbreviateBrazilState(o.optString("region", "")) }
                        if (lat.isFinite() && lon.isFinite() && city.isNotBlank()) {
                            return ResolvedCoordinates(lat, lon, city, region)
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        // 4. Fallback em cache anterior (ou São Paulo/SP no primeiro boot totalmente offline)
        return ResolvedCoordinates(
            lat = curWeather.latitude,
            lon = curWeather.longitude,
            city = curWeather.cityName.ifBlank { "Clima local" },
            region = curWeather.regionCode
        )
    }

    private suspend fun fetchLocalWeather() = withContext(Dispatchers.IO) {
        try {
            val coords = resolveCoordinatesForWeather()
            val weatherUrl = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,rain,showers,weather_code,cloud_cover,wind_speed_10m&timezone=auto",
                coords.lat,
                coords.lon
            )
            httpClient.newCall(Request.Builder().url(weatherUrl).get().build()).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val parsed = TelemetryJsonParser.parseOpenMeteoWeather(
                        root = root,
                        cityName = coords.city,
                        regionCode = coords.region,
                        fallbackLat = coords.lat,
                        fallbackLon = coords.lon
                    )
                    if (parsed != null) {
                        prefs.edit().putString("cached_weather_json", TelemetryJsonParser.serializeWeather(parsed)).apply()
                        _state.update { it.copy(weather = parsed) }
                    }
                }
            }
        } catch (_: Exception) {
            // Mantém último clima em cache se sem internet no momento
        }
    }

    private fun abbreviateBrazilState(stateName: String): String {
        val clean = stateName.trim()
        if (clean.length <= 3) return clean.uppercase()
        return when (clean.lowercase(Locale.ROOT)) {
            "acre" -> "AC"
            "alagoas" -> "AL"
            "amapá", "amapa" -> "AP"
            "amazonas" -> "AM"
            "bahia" -> "BA"
            "ceará", "ceara" -> "CE"
            "distrito federal" -> "DF"
            "espírito santo", "espirito santo" -> "ES"
            "goiás", "goias" -> "GO"
            "maranhão", "maranhao" -> "MA"
            "mato grosso" -> "MT"
            "mato grosso do sul" -> "MS"
            "minas gerais" -> "MG"
            "pará", "para" -> "PA"
            "paraíba", "paraiba" -> "PB"
            "paraná", "parana" -> "PR"
            "pernambuco" -> "PE"
            "piauí", "piaui" -> "PI"
            "rio de janeiro" -> "RJ"
            "rio grande do norte" -> "RN"
            "rio grande do sul" -> "RS"
            "rondônia", "rondonia" -> "RO"
            "roraima" -> "RR"
            "santa catarina" -> "SC"
            "são paulo", "sao paulo", "state of são paulo" -> "SP"
            "sergipe" -> "SE"
            "tocantins" -> "TO"
            else -> ""
        }
    }

    private suspend fun pushPendingSettings() = withContext(Dispatchers.IO) {
        val base = _state.value.activeBackendUrl
        if (base.isBlank()) return@withContext
        val s = _state.value.settings
        val bodyJson = JSONObject().apply {
            put("vehicle_name", s.vehicleName)
            put("system_voltage", s.systemVoltage)
            put("battery_capacity_ah", s.batteryCapacityAh)
            put("solar_kwp", s.solarKwp)
        }.toString()

        try {
            val req = Request.Builder()
                .url("$base/api/settings")
                .post(bodyJson.toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    prefs.edit().putBoolean("pending_settings_sync", false).apply()
                    _state.update { it.copy(pendingSettingsSync = false, lastSyncError = null) }
                }
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun resolveBackendOrigin(): String = withContext(Dispatchers.IO) {
        val custom = _state.value.customBackendUrl
        if (custom.isNotBlank()) {
            _state.update { it.copy(activeBackendUrl = custom) }
            return@withContext custom
        }

        val candidates = listOf(
            "$RAW_RUNTIME_CONFIG?_=${System.currentTimeMillis()}",
            "$DUCK_RUNTIME_CONFIG?_=${System.currentTimeMillis()}"
        )

        for (url in candidates) {
            try {
                val req = Request.Builder().url(url).get().build()
                httpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val txt = resp.body?.string().orEmpty()
                        val obj = JSONObject(txt)
                        val tun = obj.optString("tunnel_url", "").trim().trimEnd('/')
                        if (tun.startsWith("http")) {
                            val changed = tun != _state.value.activeBackendUrl
                            _state.update { it.copy(activeBackendUrl = tun, lastSyncError = null) }
                            if (changed) {
                                webSocket?.cancel()
                                webSocket = null
                            }
                            return@withContext tun
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }
        return@withContext _state.value.activeBackendUrl
    }

    private fun connectWebSocket() {
        val base = _state.value.activeBackendUrl
        if (base.isBlank()) return
        if (_state.value.wsConnected && webSocket != null) return

        webSocket?.cancel()
        val wsUrl = when {
            base.startsWith("https://") -> "wss://" + base.removePrefix("https://") + "/ws"
            base.startsWith("http://") -> "ws://" + base.removePrefix("http://") + "/ws"
            else -> return
        }

        val req = Request.Builder().url(wsUrl).build()
        webSocket = httpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                _state.update { it.copy(wsConnected = true, lastSyncError = null) }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleWsMessage(text)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                _state.update { it.copy(wsConnected = false) }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                _state.update { it.copy(wsConnected = false) }
            }
        })
    }

    private fun handleWsMessage(raw: String) {
        try {
            val msg = JSONObject(raw)
            when (msg.optString("type")) {
                "TELEMETRY_UPDATE" -> {
                    val dataObj = msg.optJSONObject("data")
                    val meshCount = msg.optInt("mesh_nodes", _state.value.meshNodes)
                    val reading = TelemetryJsonParser.parseReading(
                        dataObj,
                        systemVoltage = _state.value.settings.systemVoltage,
                        forceOnline = true
                    )
                    if (reading != null) {
                        lastServerPacketEpochMs = System.currentTimeMillis()
                        applyLiveReading(reading, meshNodes = meshCount, secAgo = 0)
                    }
                }
                "STATUS_CHANGE" -> {
                    val isOn = msg.optBoolean("online", false)
                    if (!isOn) {
                        _state.update { it.copy(online = false, latest = null) }
                    }
                }
                "SETTINGS_UPDATED" -> {
                    if (!_state.value.pendingSettingsSync) {
                        val s = TelemetryJsonParser.parseSettings(msg.optJSONObject("data"))
                        _state.update { it.copy(settings = s) }
                    }
                }
                "MESH_PEERS" -> {
                    val peers = msg.optJSONArray("peers")?.length() ?: 0
                    _state.update { it.copy(meshNodes = peers) }
                }
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchSettingsFromServer() = withContext(Dispatchers.IO) {
        if (_state.value.pendingSettingsSync) return@withContext
        val base = _state.value.activeBackendUrl
        if (base.isBlank()) return@withContext
        try {
            val req = Request.Builder().url("$base/api/settings").get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val obj = JSONObject(resp.body?.string().orEmpty())
                    val sObj = obj.optJSONObject("data") ?: obj
                    val parsed = TelemetryJsonParser.parseSettings(sObj)
                    _state.update { it.copy(settings = parsed) }
                }
            }
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchLatestAndHistory(includeHistory: Boolean) = withContext(Dispatchers.IO) {
        val base = _state.value.activeBackendUrl
        if (base.isBlank()) return@withContext
        try {
            val req = Request.Builder().url("$base/api/telemetry/latest").get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code in listOf(404, 502, 503, 530)) {
                        resolveBackendOrigin()
                    }
                    return@use
                }
                val root = JSONObject(resp.body?.string().orEmpty())
                val statusObj = root.optJSONObject("status")
                val isOnline = statusObj?.optBoolean("online", false) ?: false
                val secSince = if (statusObj != null && !statusObj.isNull("seconds_since_last_packet")) {
                    statusObj.optInt("seconds_since_last_packet", 0)
                } else null
                val meshNodes = root.optInt("mesh_nodes", _state.value.meshNodes)
                val vehName = root.optString("vehicle_name", "")

                if (isOnline && !root.isNull("data")) {
                    val reading = TelemetryJsonParser.parseReading(
                        root.optJSONObject("data"),
                        systemVoltage = _state.value.settings.systemVoltage,
                        forceOnline = true
                    )
                    if (reading != null) {
                        lastServerPacketEpochMs = System.currentTimeMillis() - ((secSince ?: 0) * 1000L)
                        applyLiveReading(reading, meshNodes = meshNodes, secAgo = secSince, serverVehicleName = vehName)
                    }
                } else {
                    _state.update {
                        it.copy(
                            online = false,
                            latest = null,
                            meshNodes = meshNodes,
                            secondsSinceLastPacket = secSince
                        )
                    }
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(lastSyncError = e.localizedMessage) }
        }

        if (includeHistory) {
            fetchHistory(_state.value.selectedPeriod)
        }
    }

    private suspend fun fetchHistory(period: HistoryPeriod) = withContext(Dispatchers.IO) {
        val base = _state.value.activeBackendUrl
        if (base.isBlank()) return@withContext
        try {
            val req = Request.Builder().url("$base/api/telemetry/history?period=${period.queryKey}").get().build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val root = JSONObject(resp.body?.string().orEmpty())
                    val arr: JSONArray? = root.optJSONArray("data")
                    val pts = TelemetryJsonParser.parseHistory(arr)
                    val temps = pts.map { it.externalTemp }.filter { it in -30.0..85.0 }
                    _state.update { cur ->
                        val tMin = temps.minOrNull() ?: cur.tempMinToday
                        val tMax = temps.maxOrNull() ?: cur.tempMaxToday
                        cur.copy(history = pts, tempMinToday = tMin, tempMaxToday = tMax)
                    }
                }
            }
        } catch (_: Exception) {
        }
    }

    private fun applyLiveReading(
        reading: TelemetryReading,
        meshNodes: Int,
        secAgo: Int?,
        serverVehicleName: String? = null
    ) {
        _state.update { cur ->
            val t = reading.externalTemp
            val nextMin = if (cur.tempMinToday == null) t else min(cur.tempMinToday, t)
            val nextMax = if (cur.tempMaxToday == null) t else max(cur.tempMaxToday, t)
            val updatedSettings = if (!cur.pendingSettingsSync && !serverVehicleName.isNullOrBlank()) {
                cur.settings.copy(vehicleName = serverVehicleName)
            } else cur.settings

            val updatedHistory = if (cur.history.isEmpty() || (reading.timestampEpoch - cur.history.last().timestampEpoch) >= 45L) {
                (cur.history + HistoryPoint(
                    timestampEpoch = reading.timestampEpoch,
                    pvPower = reading.pvPower,
                    batteryPower = reading.batteryPower,
                    batteryVoltage = reading.batteryVoltage,
                    batterySoc = reading.batterySoc,
                    externalTemp = reading.externalTemp,
                    energyToday = reading.energyToday
                )).takeLast(1440)
            } else cur.history

            cur.copy(
                online = true,
                latest = reading,
                meshNodes = meshNodes,
                secondsSinceLastPacket = secAgo,
                settings = updatedSettings,
                tempMinToday = nextMin,
                tempMaxToday = nextMax,
                history = updatedHistory,
                lastSyncError = null
            )
        }
    }

    private fun checkStrictOfflineTimeout() {
        val cur = _state.value
        if (cur.online && lastServerPacketEpochMs > 0L) {
            val elapsedSec = ((System.currentTimeMillis() - lastServerPacketEpochMs) / 1000L).toInt()
            if (elapsedSec > 180) {
                _state.update { it.copy(online = false, latest = null, secondsSinceLastPacket = elapsedSec) }
            } else {
                _state.update { it.copy(secondsSinceLastPacket = elapsedSec) }
            }
        }
    }

    private suspend fun pollLocalEsp32Bridge() = withContext(Dispatchers.IO) {
        var ip = _state.value.discoveredEspIp
        if (ip == null) {
            ip = discoverEsp32OnLocalSubnet()
            if (ip != null) {
                _state.update { it.copy(discoveredEspIp = ip) }
            }
        }
        if (ip == null) return@withContext

        try {
            val json = JSONObject().apply {
                put("device_id", "ESP32S3_EPEVER_01")
                put("online", true)
                put("uplink_via", "android_mesh_bridge:$ip")
            }
            var okCount = 0
            for ((field, sensorName) in ESP_SENSOR_MAP) {
                val encoded = URLEncoder.encode(sensorName, "UTF-8").replace("+", "%20")
                val req = Request.Builder().url("http://$ip/sensor/$encoded").get().build()
                localEspHttpClient.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val sObj = JSONObject(resp.body?.string().orEmpty())
                        val v = sObj.optDouble("value", Double.NaN)
                        if (v.isFinite()) {
                            json.put(field, v)
                            okCount++
                        }
                    }
                }
            }
            if (okCount >= 3) {
                val reading = TelemetryJsonParser.parseReading(
                    json,
                    systemVoltage = _state.value.settings.systemVoltage,
                    forceOnline = true
                )
                if (reading != null) {
                    lastServerPacketEpochMs = System.currentTimeMillis()
                    applyLiveReading(reading, meshNodes = max(1, _state.value.meshNodes), secAgo = 0)
                    val base = _state.value.activeBackendUrl
                    if (base.isNotBlank()) {
                        try {
                            val upReq = Request.Builder()
                                .url("$base/api/telemetry/uplink")
                                .post(json.toString().toRequestBody("application/json".toMediaType()))
                                .build()
                            httpClient.newCall(upReq).execute().close()
                        } catch (_: Exception) {
                        }
                    }
                }
            } else {
                _state.update { it.copy(discoveredEspIp = null) }
            }
        } catch (_: Exception) {
            _state.update { it.copy(discoveredEspIp = null) }
        }
    }

    private fun discoverEsp32OnLocalSubnet(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
            for (nif in interfaces) {
                if (!nif.isUp || nif.isLoopback) continue
                for (addr in nif.inetAddresses) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val host = addr.hostAddress ?: continue
                        if (host.startsWith("10.") || host.startsWith("192.168.") || host.startsWith("172.")) {
                            val parts = host.split(".")
                            if (parts.size == 4) {
                                val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
                                val selfOctet = parts[3].toIntOrNull() ?: -1
                                val priorityOctets = (listOf(199, 104, 100, 101, 102, 105, 50) + (1..254)).distinct()
                                for (i in priorityOctets) {
                                    if (i == selfOctet) continue
                                    val candidate = "$prefix.$i"
                                    if (isEsp32HttpOpen(candidate)) {
                                        return candidate
                                    }
                                }
                            }
                        }
                    }
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun isEsp32HttpOpen(ip: String): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(ip, 80), 120)
            }
            val encoded = URLEncoder.encode("Tensão de Carga Bateria", "UTF-8").replace("+", "%20")
            val req = Request.Builder().url("http://$ip/sensor/$encoded").get().build()
            localEspHttpClient.newCall(req).execute().use { resp ->
                resp.isSuccessful && resp.body?.string().orEmpty().contains("\"value\"")
            }
        } catch (_: Exception) {
            false
        }
    }
}
