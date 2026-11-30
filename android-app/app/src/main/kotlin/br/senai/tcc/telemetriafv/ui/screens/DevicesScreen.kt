package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Router
import androidx.compose.material.icons.outlined.SolarPower
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.components.StatusPillBadge
import br.senai.tcc.telemetriafv.ui.theme.AlertErrorBg
import br.senai.tcc.telemetriafv.ui.theme.AlertErrorText
import br.senai.tcc.telemetriafv.ui.theme.AlertWarnBg
import br.senai.tcc.telemetriafv.ui.theme.AlertWarnText
import br.senai.tcc.telemetriafv.ui.theme.CableBlue
import br.senai.tcc.telemetriafv.ui.theme.DividerLight
import br.senai.tcc.telemetriafv.ui.theme.NavyPrimary
import br.senai.tcc.telemetriafv.ui.theme.PageBackground
import br.senai.tcc.telemetriafv.ui.theme.SkyGradientMid
import br.senai.tcc.telemetriafv.ui.theme.SkyGradientTop
import br.senai.tcc.telemetriafv.ui.theme.SolaxTeal
import br.senai.tcc.telemetriafv.ui.theme.SolaxTealSoft
import br.senai.tcc.telemetriafv.ui.theme.TextMuted

@Composable
fun DevicesScreen(
    state: AppUiState,
    onOpenSolar: () -> Unit,
    onOpenBattery: () -> Unit,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val reading = state.activeReading
    val online = state.effectiveOnline
    val settings = state.repo.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SkyGradientTop, SkyGradientMid, PageBackground),
                    startY = 0f,
                    endY = 950f
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Dispositivos e Telemetria", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                Spacer(Modifier.height(4.dp))
                StatusPillBadge(
                    online = online,
                    alerts = reading?.controllerErrors.orEmpty(),
                    isSimulator = state.simulator.enabled
                )
            }
            IconButton(onClick = onRefresh) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Atualizar", tint = NavyPrimary)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Atalhos rápidos para os sub-módulos 3D Solar e Bateria
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SolaxCard(modifier = Modifier.weight(1f), onClick = onOpenSolar) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(CircleShape).background(Color(0xFFE6F2FE)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.SolarPower, contentDescription = null, tint = Color(0xFF2B7DE9), modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Painel FV", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = NavyPrimary)
                            Text("${PtBrFormat.intOrDash(settings.installedSolarWatts)} Wp", fontSize = 12.sp, color = TextMuted)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                    }
                }

                SolaxCard(modifier = Modifier.weight(1f), onClick = onOpenBattery) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(38.dp).clip(CircleShape).background(SolaxTealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = SolaxTeal, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bateria", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = NavyPrimary)
                            Text("${settings.systemVoltage}V · ${settings.batteryCapacityAh.toInt()}Ah", fontSize = 12.sp, color = TextMuted)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
                    }
                }
            }

            // 1. Controladora Solar MPPT Epever XTRA 2210N (Registradores Modbus RTU)
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1F5F9)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Memory, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Epever XTRA 2210N MPPT", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                            Text("RS485 Modbus RTU · 115200 8N1 · Slave 0x01", fontSize = 12.sp, color = TextMuted)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = DividerLight)
                    Spacer(Modifier.height(10.dp))

                    DeviceKeyValRow("Tensão / Corrente FV (0x3100–01)", if (online && reading != null) "${PtBrFormat.dec(reading.pvVoltage, 2)} V · ${PtBrFormat.dec(reading.pvCurrent, 2)} A" else "—")
                    DeviceKeyValRow("Potência FV / Pico (0x3102)", if (online && reading != null) "${PtBrFormat.dec(reading.pvPower, 1)} W (Pico ${PtBrFormat.dec(reading.peakPvPower, 1)} W)" else "—")
                    DeviceKeyValRow("Bateria Carga (0x3104–06)", if (online && reading != null) "${PtBrFormat.dec(reading.batteryVoltage, 2)} V · ${PtBrFormat.dec(reading.batteryCurrent, 2)} A · ${PtBrFormat.dec(reading.batteryPower, 1)} W" else "—")
                    DeviceKeyValRow("Estado de Carga SOC (0x311A)", if (online && reading != null) "${PtBrFormat.dec(reading.batterySoc, 0)} %" else "—")
                    DeviceKeyValRow("Sonda Térmica NTC (0x3110)", if (online && reading != null) "${PtBrFormat.dec(reading.externalTemp, 1)} °C" else "—")
                    DeviceKeyValRow("Estágio MPPT (0x3201 D3..D2)", if (online && reading != null) (reading.chargingStage ?: "Em espera") else "—")
                    DeviceKeyValRow("Energia Hoje / Total (0x330C/12)", if (online && reading != null) "${PtBrFormat.dec(reading.energyToday, 2)} / ${PtBrFormat.dec(reading.energyTotal, 2)} kWh" else "—")
                }
            }

            // 2. Diagnóstico de Falhas e Registradores de Status (0x3200, 0x3201, 0x3202)
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Diagnóstico de Hardware (0x3200–0x3202)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                    Spacer(Modifier.height(10.dp))

                    val hexBat = if (online && reading != null) "0x%04X".format(reading.batteryStatus and 0xFFFF) else "—"
                    val hexChg = if (online && reading != null) "0x%04X".format(reading.chargingStatus and 0xFFFF) else "—"
                    val hexDis = if (online && reading != null) "0x%04X".format(reading.dischargingStatus and 0xFFFF) else "—"

                    DeviceKeyValRow("Reg. 0x3200 (Status Bateria)", hexBat)
                    DeviceKeyValRow("Reg. 0x3201 (Status Carregador)", hexChg)
                    DeviceKeyValRow("Reg. 0x3202 (Status Descarga)", hexDis)

                    Spacer(Modifier.height(10.dp))
                    val errs = reading?.controllerErrors.orEmpty()
                    if (!online) {
                        Text("Controladora sem telemetria ativa no momento.", fontSize = 13.sp, color = TextMuted)
                    } else if (errs.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(SolaxTealSoft)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = SolaxTeal, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Nenhuma falha ou alarme ativo nos registradores.", fontSize = 13.sp, color = SolaxTeal, fontWeight = FontWeight.Medium)
                        }
                    } else {
                        errs.forEach { al ->
                            val isErr = al.severity == "error"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isErr) AlertErrorBg else AlertWarnBg)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = if (isErr) AlertErrorText else AlertWarnText, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("${al.label} (${al.register})", fontSize = 13.sp, color = if (isErr) AlertErrorText else AlertWarnText, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            // 3. Módulo IoT Waveshare ESP32-S3-RS485-CAN + Rede Mesh P2P
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE6F2FE)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Router, contentDescription = null, tint = CableBlue, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Waveshare ESP32-S3-RS485-CAN", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
                            Text("ESPHome · OTA Nativo 3232 · Multi-Wi-Fi", fontSize = 12.sp, color = TextMuted)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = DividerLight)
                    Spacer(Modifier.height(10.dp))

                    val rssiVal = reading?.wifiRssi
                    val rssiText = if (online && rssiVal != null) {
                        val qual = when {
                            rssiVal >= -55 -> "Excelente (1s)"
                            rssiVal >= -70 -> "Bom (2s)"
                            else -> "Distante (5s)"
                        }
                        "$rssiVal dBm · $qual"
                    } else "—"

                    DeviceKeyValRow("Sinal Wi-Fi & Cadência", rssiText)
                    DeviceKeyValRow("Via de Recepção (Uplink)", if (online && reading != null) reading.uplinkVia else "—")
                    DeviceKeyValRow("WebSocket Tempo Real (WSS)", if (state.repo.wsConnected) "Conectado" else "Reconectando / HTTP Poll")
                    DeviceKeyValRow("Último Pacote Recebido", state.repo.secondsSinceLastPacket?.let { "há ${it}s (timeout 180s)" } ?: "—")

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFFF1F6FB))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Hub, contentDescription = null, tint = CableBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Rede Cooperativa Mesh / Ponte Local: ${state.repo.meshNodes} nó(s) ativo(s)" +
                                (state.repo.discoveredEspIp?.let { " · ESP32 local em $it" } ?: ""),
                            fontSize = 12.sp,
                            color = NavyPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceKeyValRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 13.sp, color = TextMuted, modifier = Modifier.weight(1.1f))
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = NavyPrimary)
    }
}

