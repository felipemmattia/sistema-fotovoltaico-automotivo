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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.components.AnimatedSpinIconButton
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.components.StatusPillBadge
import br.senai.tcc.telemetriafv.ui.theme.LocalSolaxPalette
import java.util.Locale

@Composable
fun DevicesScreen(
    state: AppUiState,
    onOpenSolar: () -> Unit,
    onOpenBattery: () -> Unit,
    onRefresh: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val palette = LocalSolaxPalette.current
    val reading = state.activeReading
    val online = state.effectiveOnline
    val settings = state.repo.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.skyGradientTop, palette.skyGradientMid, palette.pageBackground),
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
                Text("Dispositivos e Telemetria", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                Spacer(Modifier.height(4.dp))
                StatusPillBadge(
                    online = online,
                    alerts = reading?.controllerErrors.orEmpty(),
                    isSimulator = state.simulator.enabled
                )
            }
            AnimatedSpinIconButton(
                icon = Icons.Outlined.Refresh,
                contentDescription = "Atualizar",
                onClick = onRefresh
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SolaxCard(modifier = Modifier.weight(1f), onClick = onOpenSolar) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(palette.infoSoftBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.SolarPower, contentDescription = null, tint = palette.infoTint, modifier = Modifier.size(19.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Painel Solar", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${PtBrFormat.intOrDash(settings.installedSolarWatts)} Wp", fontSize = 12.sp, color = palette.textMuted, maxLines = 1)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.textMuted)
                    }
                }

                SolaxCard(modifier = Modifier.weight(1f), onClick = onOpenBattery) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(palette.tealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.BatteryChargingFull, contentDescription = null, tint = palette.teal, modifier = Modifier.size(19.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Bateria", fontWeight = FontWeight.Bold, fontSize = 13.5.sp, color = palette.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${settings.systemVoltage}V · ${settings.batteryCapacityAh.toInt()}Ah", fontSize = 12.sp, color = palette.textMuted, maxLines = 1)
                        }
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = palette.textMuted)
                    }
                }
            }

            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(palette.cardSubtleFill),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Memory, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Epever XTRA 2210N MPPT", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text("RS485 Modbus RTU · 115200 8N1 · Slave 0x01", fontSize = 12.sp, color = palette.textMuted)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = palette.divider)
                    Spacer(Modifier.height(10.dp))

                    DeviceKeyValRow("Painel solar (tensão / corrente)", if (online && reading != null) "${PtBrFormat.dec(reading.pvVoltage, 2)} V · ${PtBrFormat.dec(reading.pvCurrent, 2)} A" else "—")
                    DeviceKeyValRow("Potência gerada / pico hoje", if (online && reading != null) "${PtBrFormat.dec(reading.pvPower, 1)} W (Pico ${PtBrFormat.dec(reading.peakPvPower, 1)} W)" else "—")
                    DeviceKeyValRow("Bateria (tensão / corrente / pot.)", if (online && reading != null) "${PtBrFormat.dec(reading.batteryVoltage, 2)} V · ${PtBrFormat.dec(reading.batteryCurrent, 2)} A · ${PtBrFormat.dec(reading.batteryPower, 1)} W" else "—")
                    DeviceKeyValRow("Carga da bateria (SOC)", if (online && reading != null) "${PtBrFormat.dec(reading.batterySoc, 0)} %" else "—")
                    DeviceKeyValRow("Temperatura da bateria (NTC)", if (online && reading != null) "${PtBrFormat.dec(reading.externalTemp, 1)} °C" else "—")
                    DeviceKeyValRow("Estágio de carregamento", if (online && reading != null) (reading.chargingStage ?: "Em espera") else "—")
                    DeviceKeyValRow("Energia gerada (hoje / total)", if (online && reading != null) "${PtBrFormat.dec(reading.energyToday, 2)} / ${PtBrFormat.dec(reading.energyTotal, 2)} kWh" else "—")
                }
            }

            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text("Diagnóstico de Hardware (0x3200–0x3202)", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    Spacer(Modifier.height(10.dp))

                    val hexBat = if (online && reading != null) "0x%04X".format(Locale.US, reading.batteryStatus and 0xFFFF) else "—"
                    val hexChg = if (online && reading != null) "0x%04X".format(Locale.US, reading.chargingStatus and 0xFFFF) else "—"
                    val hexDis = if (online && reading != null) "0x%04X".format(Locale.US, reading.dischargingStatus and 0xFFFF) else "—"

                    DeviceKeyValRow("Reg. 0x3200 (Status Bateria)", hexBat)
                    DeviceKeyValRow("Reg. 0x3201 (Status Carregador)", hexChg)
                    DeviceKeyValRow("Reg. 0x3202 (Status Descarga)", hexDis)

                    Spacer(Modifier.height(10.dp))
                    val errs = reading?.controllerErrors.orEmpty()
                    if (!online) {
                        Text("Controladora sem telemetria ativa no momento.", fontSize = 13.sp, color = palette.textMuted)
                    } else if (errs.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(palette.tealSoft)
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = palette.teal, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Nenhuma falha ou alarme ativo nos registradores.", fontSize = 13.sp, color = palette.teal, fontWeight = FontWeight.Medium)
                        }
                    } else {
                        errs.forEach { al ->
                            val isErr = al.severity.equals("error", ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isErr) palette.alertErrorBg else palette.alertWarnBg)
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = if (isErr) palette.alertErrorText else palette.alertWarnText, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("${al.label} (${al.register})", fontSize = 13.sp, color = if (isErr) palette.alertErrorText else palette.alertWarnText, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }

            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)).background(palette.infoSoftBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Router, contentDescription = null, tint = palette.cableBlue, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Waveshare ESP32-S3-RS485-CAN", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text("ESPHome · OTA Nativo 3232 · Multi-Wi-Fi", fontSize = 12.sp, color = palette.textMuted)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = palette.divider)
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

                    val uplinkLabel = when (reading?.uplinkVia) {
                        "direct" -> "Direto (Wi-Fi)"
                        "local_esp32_bridge" -> "Ponte Wi-Fi local"
                        "bench_simulator" -> "Simulador de bancada"
                        "mesh" -> "Rede Mesh P2P"
                        else -> reading?.uplinkVia ?: "—"
                    }
                    DeviceKeyValRow("Sinal Wi-Fi e cadência", rssiText)
                    DeviceKeyValRow("Modo de comunicação", if (online && reading != null) uplinkLabel else "—")
                    DeviceKeyValRow("Conexão em tempo real (WSS)", if (state.repo.wsConnected) "Conectado" else "Sincronizando via HTTP")
                    DeviceKeyValRow("Última leitura recebida", state.repo.secondsSinceLastPacket?.let { "há ${it}s" } ?: "—")

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.cardElevatedFill)
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Outlined.Hub, contentDescription = null, tint = palette.cableBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "Rede Cooperativa Mesh / Ponte Local: ${state.repo.meshNodes} nó(s) ativo(s)" +
                                (state.repo.discoveredEspIp?.let { " · ESP32 local em $it" } ?: ""),
                            fontSize = 12.sp,
                            color = palette.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceKeyValRow(label: String, value: String) {
    val palette = LocalSolaxPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, fontSize = 13.sp, color = palette.textMuted, modifier = Modifier.weight(1.1f))
        Spacer(Modifier.width(8.dp))
        Text(text = value, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary, textAlign = TextAlign.End)
    }
}
