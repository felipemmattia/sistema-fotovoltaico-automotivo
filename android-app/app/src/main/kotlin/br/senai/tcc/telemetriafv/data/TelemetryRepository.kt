package br.senai.tcc.telemetriafv.data

import android.content.Context
import br.senai.tcc.telemetriafv.BuildConfig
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
        // Migração v6: atualiza capacidade nominal padrão da Amarok de 80 Ah -> 100 Ah e limpa cache climático antigo
        val schemaVersion = prefs.getInt("weather_location_schema", 0)
        val rawCustomCity = (prefs.getString("custom_weather_city", "") ?: "").trim()

        if (schemaVersion < 6) {
            val seedQuery = WeatherLocationParser.parseCityInput(rawCustomCity)
            val seedPreset = WeatherLocationParser.lookupKnownPreset(seedQuery)
            val currentCap = prefs.getFloat("battery_capacity_ah", 100f)
            val updatedCap = if (currentCap == 80f) 100f else currentCap
            prefs.edit()
                .remove("cached_weather_json")
                .putFloat("battery_capacity_ah", updatedCap)
                .putString("vehicle_city", seedPreset?.city ?: seedQuery.cityQuery.ifBlank { DEFAULT_VEHICLE_CITY })
                .putString("vehicle_region", seedPreset?.region ?: seedQuery.stateCodeHint.ifBlank { DEFAULT_VEHICLE_REGION })
                .putFloat("vehicle_lat", (seedPreset?.lat ?: DEFAULT_VEHICLE_LAT).toFloat())
                .putFloat("vehicle_lon", (seedPreset?.lon ?: DEFAULT_VEHICLE_LON).toFloat())
                .putInt("weather_location_schema", 6)
                .apply()
        }

        val vehCity = prefs.getString("vehicle_city", DEFAULT_VEHICLE_CITY)?.ifBlank { DEFAULT_VEHICLE_CITY } ?: DEFAULT_VEHICLE_CITY
        val vehRegion = prefs.getString("vehicle_region", DEFAULT_VEHICLE_REGION) ?: DEFAULT_VEHICLE_REGION
        val vehLat = prefs.getFloat("vehicle_lat", DEFAULT_VEHICLE_LAT.toFloat()).toDouble()
        val vehLon = prefs.getFloat("vehicle_lon", DEFAULT_VEHICLE_LON.toFloat()).toDouble()

        val savedSettings = VehicleSettings(
            vehicleName = prefs.getString("vehicle_name", "Volkswagen Amarok - Prata") ?: "Volkswagen Amarok - Prata",
            systemVoltage = prefs.getInt("system_voltage", 12).let { if (it == 24) 24 else 12 },
            batteryCapacityAh = prefs.getFloat("battery_capacity_ah", 100f).toDouble(),
            solarKwp = prefs.getFloat("solar_kwp", 0.20f).toDouble(),
            vehicleCity = vehCity,
            vehicleRegion = vehRegion,
            vehicleLat = vehLat,
            vehicleLon = vehLon
        )
        val customUrl = prefs.getString("custom_backend_url", "") ?: ""
        val bridgeOn = prefs.getBoolean("local_bridge_enabled", true)
        val pendingSync = prefs.getBoolean("pending_settings_sync", false)
        val themeMode = ThemeMode.fromKey(prefs.getString("theme_mode", ThemeMode.LIGHT.storageKey))
        val activeCityField = rawCustomCity.ifBlank { savedSettings.vehicleLocationLabel }

        val parsedCached = TelemetryJsonParser.parseCachedWeather(prefs.getString("cached_weather_json", null))
        val initialWeather = if (parsedCached != null &&
            WeatherLocationParser.normalizeAscii(parsedCached.cityName) == WeatherLocationParser.normalizeAscii(vehCity)
        ) {
            parsedCached
        } else {
            LocalWeather(
                cityName = vehCity,
                regionCode = vehRegion,
                latitude = vehLat,
                longitude = vehLon
            )
        }

        return RepositorySnapshot(
            customBackendUrl = customUrl,
            localBridgeEnabled = bridgeOn,
            settings = savedSettings,
            pendingSettingsSync = pendingSync,
            weather = initialWeather,
            customWeatherCity = activeCityField,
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
        val parsed = WeatherLocationParser.parseCityInput(clean)
        val preset = WeatherLocationParser.lookupKnownPreset(parsed)

        val immediateCity = preset?.city ?: parsed.cityQuery.ifBlank { DEFAULT_VEHICLE_CITY }
        val immediateRegion = preset?.region ?: parsed.stateCodeHint.ifBlank {
            if (clean.isBlank()) DEFAULT_VEHICLE_REGION else ""
        }
        val immediateLabel = if (immediateRegion.isNotBlank() && !immediateCity.contains(immediateRegion, ignoreCase = true)) {
            "$immediateCity, $immediateRegion"
        } else {
            immediateCity
        }

        prefs.edit()
            .putString("custom_weather_city", immediateLabel)
            .remove("cached_weather_json")
            .apply()

        _state.update { cur ->
            val nextSettings = cur.settings.copy(
                vehicleCity = immediateCity,
                vehicleRegion = immediateRegion,
                vehicleLat = preset?.lat ?: cur.settings.vehicleLat,
                vehicleLon = preset?.lon ?: cur.settings.vehicleLon
            )
            cur.copy(
                customWeatherCity = immediateLabel,
                settings = nextSettings,
                weather = cur.weather.copy(
                    cityName = immediateCity,
                    regionCode = immediateRegion,
                    latitude = preset?.lat ?: cur.weather.latitude,
                    longitude = preset?.lon ?: cur.weather.longitude
                )
            )
        }

        scope.launch {
            val resolved = geocodeCityOpenMeteo(parsed) ?: preset ?: ResolvedGeoLocation(
                city = immediateCity,
                region = immediateRegion,
                lat = _state.value.settings.vehicleLat,
                lon = _state.value.settings.vehicleLon
            )
            val finalLabel = if (resolved.region.isNotBlank() && !resolved.city.contains(resolved.region, ignoreCase = true) && resolved.region.length <= 3) {
                "${resolved.city}, ${resolved.region}"
            } else {
                resolved.city
            }

            val updatedSettings = _state.value.settings.copy(
                vehicleCity = resolved.city,
                vehicleRegion = resolved.region,
                vehicleLat = resolved.lat,
                vehicleLon = resolved.lon
            )
            persistSettingsLocally(updatedSettings, markPendingSync = true, locationLabel = finalLabel)
            _state.update { cur ->
                cur.copy(
                    settings = updatedSettings,
                    customWeatherCity = finalLabel,
                    pendingSettingsSync = true,
                    weather = cur.weather.copy(
                        cityName = resolved.city,
                        regionCode = resolved.region,
                        latitude = resolved.lat,
                        longitude = resolved.lon
                    )
                )
            }
            launch { pushPendingSettings() }
            fetchLocalWeather()
        }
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

    private fun persistSettingsLocally(
        newSettings: VehicleSettings,
        markPendingSync: Boolean,
        locationLabel: String = newSettings.vehicleLocationLabel
    ) {
        prefs.edit()
            .putString("vehicle_name", newSettings.vehicleName)
            .putInt("system_voltage", newSettings.systemVoltage)
            .putFloat("battery_capacity_ah", newSettings.batteryCapacityAh.toFloat())
            .putFloat("solar_kwp", newSettings.solarKwp.toFloat())
            .putString("vehicle_city", newSettings.vehicleCity)
            .putString("vehicle_region", newSettings.vehicleRegion)
            .putFloat("vehicle_lat", newSettings.vehicleLat.toFloat())
            .putFloat("vehicle_lon", newSettings.vehicleLon.toFloat())
            .putString("custom_weather_city", locationLabel)
            .putBoolean("pending_settings_sync", markPendingSync)
            .apply()
    }

    fun saveVehicleSettings(newSettings: VehicleSettings) {
        persistSettingsLocally(newSettings, markPendingSync = true)
        _state.update {
            it.copy(
                settings = newSettings,
                customWeatherCity = newSettings.vehicleLocationLabel,
                pendingSettingsSync = true
            )
        }
        scope.launch {
            pushPendingSettings()
            fetchLocalWeather()
        }
    }

    private fun geocodeCityOpenMeteo(query: ParsedCityQuery): ResolvedGeoLocation? {
        if (query.cityQuery.isBlank()) return null
        return try {
            val enc = URLEncoder.encode(query.cityQuery, "UTF-8")
            val url = "https://geocoding-api.open-meteo.com/v1/search?name=$enc&count=10&language=pt&format=json"
            httpClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val root = JSONObject(resp.body?.string().orEmpty())
                WeatherLocationParser.selectBestGeocodeResult(
                    results = root.optJSONArray("results"),
                    stateCodeHint = query.stateCodeHint
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Resolve sempre as coordenadas da localização configurada do VEÍCULO (padrão: Araraquara, SP),
     * sem jamais usar IP da operadora ou GPS do aparelho de quem está apenas visualizando o app.
     */
    private fun resolveCoordinatesForWeather(): ResolvedGeoLocation {
        val s = _state.value.settings
        val cityField = _state.value.customWeatherCity.trim()
        val parsed = WeatherLocationParser.parseCityInput(cityField.ifBlank { s.vehicleLocationLabel })

        // Se o campo de cidade difere da cidade já geocodificada em VehicleSettings, resolve via Open-Meteo
        if (WeatherLocationParser.normalizeAscii(parsed.cityQuery) != WeatherLocationParser.normalizeAscii(s.vehicleCity) ||
            !s.vehicleLat.isFinite() || !s.vehicleLon.isFinite()
        ) {
            val geocoded = geocodeCityOpenMeteo(parsed) ?: WeatherLocationParser.lookupKnownPreset(parsed)
            if (geocoded != null) {
                val updated = s.copy(
                    vehicleCity = geocoded.city,
                    vehicleRegion = geocoded.region,
                    vehicleLat = geocoded.lat,
                    vehicleLon = geocoded.lon
                )
                persistSettingsLocally(updated, markPendingSync = _state.value.pendingSettingsSync)
                _state.update { it.copy(settings = updated) }
                return geocoded
            }
        }

        return ResolvedGeoLocation(
            city = s.vehicleCity.ifBlank { DEFAULT_VEHICLE_CITY },
            region = s.vehicleRegion.ifBlank {
                if (s.vehicleCity.isBlank() || s.vehicleCity.equals(DEFAULT_VEHICLE_CITY, ignoreCase = true)) DEFAULT_VEHICLE_REGION else ""
            },
            lat = s.vehicleLat.takeIf { it.isFinite() } ?: DEFAULT_VEHICLE_LAT,
            lon = s.vehicleLon.takeIf { it.isFinite() } ?: DEFAULT_VEHICLE_LON
        )
    }

    private fun fetchMetNoSnapshot(lat: Double, lon: Double): MetNoSnapshot? {
        return try {
            val url = String.format(
                Locale.US,
                "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
                lat,
                lon
            )
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "TelemetriaFV-TCC-SENAI/1.0 github.com/felipemmattia/sistema-fotovoltaico-automotivo")
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                TelemetryJsonParser.parseMetNoWeather(JSONObject(resp.body?.string().orEmpty()))
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchWeatherApiCurrent(coords: ResolvedGeoLocation): LocalWeather? {
        val apiKey = BuildConfig.WEATHERAPI_KEY.trim()
        if (apiKey.isBlank()) return null
        return try {
            val url = String.format(
                Locale.US,
                "https://api.weatherapi.com/v1/current.json?key=%s&q=%.4f,%.4f&lang=pt&aqi=no",
                URLEncoder.encode(apiKey, "UTF-8"),
                coords.lat,
                coords.lon
            )
            httpClient.newCall(Request.Builder().url(url).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) return null
                TelemetryJsonParser.parseWeatherApiCurrent(
                    root = JSONObject(resp.body?.string().orEmpty()),
                    cityName = coords.city,
                    regionCode = coords.region,
                    fallbackLat = coords.lat,
                    fallbackLon = coords.lon
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchLocalWeather() = withContext(Dispatchers.IO) {
        try {
            val coords = resolveCoordinatesForWeather()

            // 1. Provedor principal de alta precisão: WeatherAPI.com (estações locais + radar + satélite)
            val fromWeatherApi = fetchWeatherApiCurrent(coords)
            if (fromWeatherApi != null) {
                prefs.edit().putString("cached_weather_json", TelemetryJsonParser.serializeWeather(fromWeatherApi)).apply()
                _state.update { it.copy(weather = fromWeatherApi) }
                return@withContext
            }

            // 2. Fallback automático gratuito (sem chave): Open-Meteo GFS Seamless + MET.no (Yr.no)
            val weatherUrl = String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f&models=gfs_seamless&current=temperature_2m,relative_humidity_2m,apparent_temperature,is_day,precipitation,rain,showers,weather_code,cloud_cover,wind_speed_10m&timezone=auto",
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
                        val metNo = fetchMetNoSnapshot(coords.lat, coords.lon)
                        val consensus = WeatherConsensus.merge(parsed, metNo)
                        prefs.edit().putString("cached_weather_json", TelemetryJsonParser.serializeWeather(consensus)).apply()
                        _state.update { it.copy(weather = consensus) }
                    }
                }
            }
        } catch (_: Exception) {
            // Mantém último clima do veículo em cache se sem internet no momento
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
            put("vehicle_city", s.vehicleCity)
            put("vehicle_region", s.vehicleRegion)
            put("vehicle_lat", s.vehicleLat)
            put("vehicle_lon", s.vehicleLon)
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
                "SETTINGS_UPDATE", "SETTINGS_UPDATED" -> {
                    if (!_state.value.pendingSettingsSync) {
                        val sObj = msg.optJSONObject("payload") ?: msg.optJSONObject("data")
                        val prevCity = _state.value.settings.vehicleCity
                        val s = TelemetryJsonParser.parseSettings(sObj, fallback = _state.value.settings)
                        persistSettingsLocally(s, markPendingSync = false)
                        _state.update {
                            it.copy(
                                settings = s,
                                customWeatherCity = s.vehicleLocationLabel
                            )
                        }
                        if (!s.vehicleCity.equals(prevCity, ignoreCase = true)) {
                            scope.launch { fetchLocalWeather() }
                        }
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
                    val prevCity = _state.value.settings.vehicleCity
                    val parsed = TelemetryJsonParser.parseSettings(sObj, fallback = _state.value.settings)
                    persistSettingsLocally(parsed, markPendingSync = false)
                    _state.update {
                        it.copy(
                            settings = parsed,
                            customWeatherCity = parsed.vehicleLocationLabel
                        )
                    }
                    if (!parsed.vehicleCity.equals(prevCity, ignoreCase = true)) {
                        fetchLocalWeather()
                    }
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
