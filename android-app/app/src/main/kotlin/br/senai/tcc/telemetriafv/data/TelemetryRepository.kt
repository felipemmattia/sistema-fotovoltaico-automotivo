package br.senai.tcc.telemetriafv.data

import android.content.Context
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
    val lastSyncError: String? = null
)

class TelemetryRepository(context: Context) {
    private val prefs = context.getSharedPreferences("telemetria_fv_prefs", Context.MODE_PRIVATE)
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
    private var wsJob: Job? = null
    private var pollJob: Job? = null
    private var localBridgeJob: Job? = null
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
        return RepositorySnapshot(
            customBackendUrl = customUrl,
            localBridgeEnabled = bridgeOn,
            settings = savedSettings,
            pendingSettingsSync = pendingSync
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
                // Se o WebSocket cair ou a cada 15s, revalida túnel/dados por HTTP
                if (!_state.value.wsConnected || tick % 3 == 0) {
                    if (!_state.value.wsConnected && tick % 3 == 0) {
                        resolveBackendOrigin()
                        connectWebSocket()
                    }
                    fetchLatestAndHistory(includeHistory = (tick % 6 == 0))
                }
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
            resolveBackendOrigin()
            connectWebSocket()
            if (_state.value.pendingSettingsSync) pushPendingSettings()
            fetchSettingsFromServer()
            fetchLatestAndHistory(includeHistory = true)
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
            // Mantém pendingSettingsSync = true para sincronizar assim que reconectar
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
                    // Se o túnel renovou (502/530/404), resolve novamente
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
                    // Regra estrita: quando offline, não exibe leituras antigas como se fossem atuais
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

            // Adiciona ponto ao histórico em memória se for mais novo que 45s do último bucket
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

    /**
     * Ponte Uplink Automática Local:
     * Se o smartphone estiver conectado no mesmo Wi-Fi/Hotspot do ESP32-S3 da Amarok
     * e o servidor remoto estiver sem pacotes recentes, descobre o ESP32-S3 localmente
     * na porta 80, exibe as leituras no app e retransmite para /api/telemetry/uplink!
     */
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
                    // Retransmite em segundo plano para o servidor da sala de aula!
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
                                // Testa primeiro IPs mais comuns (.199, .104, .100..120) antes do restante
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

