package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.data.TelemetryRepository
import br.senai.tcc.telemetriafv.data.VehicleSettings
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.SimulatedAlertPreset
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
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
fun AccountSettingsScreen(
    state: AppUiState,
    onSaveSettings: (VehicleSettings) -> Unit,
    onSetCustomBackend: (String) -> Unit,
    onSetLocalBridge: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onUpdateSimulator: (Boolean, Float, Float, Float, SimulatedAlertPreset) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val saved = state.repo.settings
    var vehicleName by remember(saved.vehicleName) { mutableStateOf(saved.vehicleName) }
    var sysVoltage by remember(saved.systemVoltage) { mutableIntStateOf(saved.systemVoltage) }
    var capacityAh by remember(saved.batteryCapacityAh) { mutableStateOf(saved.batteryCapacityAh.toInt().toString()) }
    var solarKwp by remember(saved.solarKwp) { mutableStateOf(saved.solarKwp.toString()) }
    var customServer by remember(state.repo.customBackendUrl) { mutableStateOf(state.repo.customBackendUrl) }
    var savedBanner by remember { mutableStateOf(false) }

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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Text("Conta e Configurações", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = NavyPrimary)
            Spacer(Modifier.height(4.dp))
            Text("Parâmetros da Amarok, servidor 24/7 e simulação 3D", fontSize = 13.sp, color = TextMuted)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Cabeçalho Institucional SENAI TCC
            SolaxCard {
                Row(
                    modifier = Modifier.padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(50.dp).clip(CircleShape).background(SolaxTealSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.School, contentDescription = null, tint = SolaxTeal, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TCC SENAI — Fotovoltaico Automotivo", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = NavyPrimary)
                        Text("Domínio oficial: telemetriafv.duckdns.org", fontSize = 12.sp, color = SolaxTeal, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (state.repo.pendingSettingsSync) "Alterações salvas localmente (sincronizando...)"
                            else "Configurações sincronizadas com o servidor",
                            fontSize = 11.sp,
                            color = TextMuted
                        )
                    }
                }
            }

            // 2. Configurações do Veículo e Usina (Offline-First + Sync POST /api/settings)
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Parâmetros do Veículo e Bateria", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = NavyPrimary)
                    }

                    Spacer(Modifier.height(14.dp))

                    OutlinedTextField(
                        value = vehicleName,
                        onValueChange = { vehicleName = it },
                        label = { Text("Nome do veículo / instalação") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = capacityAh,
                            onValueChange = { capacityAh = it.filter { ch -> ch.isDigit() || ch == '.' } },
                            label = { Text("Capacidade (Ah)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = solarKwp,
                            onValueChange = { solarKwp = it.replace(',', '.') },
                            label = { Text("Painel FV (kWp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Text("Tensão nominal do sistema", fontSize = 13.sp, color = TextMuted)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(12, 24).forEach { v ->
                            val selected = sysVoltage == v
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) SolaxTeal else Color(0xFFF1F5F9))
                                    .clickable { sysVoltage = v }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$v V Automotivo",
                                    color = if (selected) Color.White else NavyPrimary,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = {
                            val newSettings = VehicleSettings(
                                vehicleName = vehicleName.trim().ifBlank { "Volkswagen Amarok - Prata" },
                                systemVoltage = sysVoltage,
                                batteryCapacityAh = capacityAh.toDoubleOrNull()?.coerceIn(10.0, 1000.0) ?: 80.0,
                                solarKwp = solarKwp.toDoubleOrNull()?.coerceIn(0.02, 10.0) ?: 0.20
                            )
                            onSaveSettings(newSettings)
                            savedBanner = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = SolaxTeal),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Salvar Configurações", fontWeight = FontWeight.Bold)
                    }

                    if (savedBanner) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "✓ Salvo e enfileirado para sincronização com o servidor!",
                            fontSize = 12.sp,
                            color = SolaxTeal,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // 3. Servidor 24/7 da Sala de Aula & Ponte Uplink Local
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = CableBlue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Conexão com o Servidor 24/7", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = NavyPrimary)
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Túnel ativo resolvido: ${state.repo.activeBackendUrl.ifBlank { "Resolvendo via GitHub Raw..." }}",
                        fontSize = 12.sp,
                        color = TextMuted
                    )

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ponte Uplink Local ESP32-S3", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = NavyPrimary)
                            Text("Lê direto o ESP32 no Wi-Fi local se o túnel oscilar e retransmite ao servidor", fontSize = 11.sp, color = TextMuted)
                        }
                        Switch(
                            checked = state.repo.localBridgeEnabled,
                            onCheckedChange = onSetLocalBridge,
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SolaxTeal)
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = DividerLight)
                    Spacer(Modifier.height(12.dp))

                    OutlinedTextField(
                        value = customServer,
                        onValueChange = { customServer = it },
                        label = { Text("Servidor customizado opcional (vazio = Automático)") },
                        placeholder = { Text(TelemetryRepository.OFFICIAL_DOMAIN_URL) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                customServer = ""
                                onSetCustomBackend("")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Automático", color = NavyPrimary, fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                onSetCustomBackend(customServer)
                                onRefresh()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reconectar", fontSize = 13.sp)
                        }
                    }
                }
            }

            // 4. Simulador Interativo de Bancada (para apresentação à banca em local fechado)
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = SolaxTeal, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Simulador de Bancada", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = NavyPrimary)
                                Text("Demonstra nuvens, reflexo solar, cabos, bateria e alertas", fontSize = 11.sp, color = TextMuted)
                            }
                        }
                        Switch(
                            checked = state.simulator.enabled,
                            onCheckedChange = {
                                onUpdateSimulator(
                                    it,
                                    state.simulator.simulatedPvWatts,
                                    state.simulator.simulatedSocPercent,
                                    state.simulator.simulatedTempC,
                                    state.simulator.simulatedAlert
                                )
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SolaxTeal)
                        )
                    }

                    if (state.simulator.enabled) {
                        val maxPvSim = state.repo.settings.installedSolarWatts.toFloat().coerceAtLeast(200f)
                        Spacer(Modifier.height(12.dp))
                        Text("Potência Solar FV: ${PtBrFormat.intOrDash(state.simulator.simulatedPvWatts.toDouble())} W / ${PtBrFormat.intOrDash(state.repo.settings.installedSolarWatts)} Wp", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NavyPrimary)
                        Slider(
                            value = state.simulator.simulatedPvWatts.coerceIn(0f, maxPvSim),
                            onValueChange = { onUpdateSimulator(true, it, state.simulator.simulatedSocPercent, state.simulator.simulatedTempC, state.simulator.simulatedAlert) },
                            valueRange = 0f..maxPvSim,
                            colors = SliderDefaults.colors(thumbColor = SolaxTeal, activeTrackColor = SolaxTeal)
                        )

                        Text("Estado de Carga (SOC): ${PtBrFormat.intOrDash(state.simulator.simulatedSocPercent.toDouble())} %", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NavyPrimary)
                        Slider(
                            value = state.simulator.simulatedSocPercent,
                            onValueChange = { onUpdateSimulator(true, state.simulator.simulatedPvWatts, it, state.simulator.simulatedTempC, state.simulator.simulatedAlert) },
                            valueRange = 0f..100f,
                            colors = SliderDefaults.colors(thumbColor = SolaxTeal, activeTrackColor = SolaxTeal)
                        )

                        Text("Temperatura NTC: ${PtBrFormat.dec(state.simulator.simulatedTempC.toDouble(), 1)} °C", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = NavyPrimary)
                        Slider(
                            value = state.simulator.simulatedTempC,
                            onValueChange = { onUpdateSimulator(true, state.simulator.simulatedPvWatts, state.simulator.simulatedSocPercent, it, state.simulator.simulatedAlert) },
                            valueRange = 5f..55f,
                            colors = SliderDefaults.colors(thumbColor = SolaxTeal, activeTrackColor = SolaxTeal)
                        )
                    }
                }
            }
        }
    }
}

