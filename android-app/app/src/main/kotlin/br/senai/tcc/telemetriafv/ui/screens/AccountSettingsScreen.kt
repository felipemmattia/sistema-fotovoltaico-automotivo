package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDone
import androidx.compose.material.icons.outlined.DarkMode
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
import br.senai.tcc.telemetriafv.ui.SimulatedWeatherPreset
import br.senai.tcc.telemetriafv.ui.SimulatorUpdate
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.components.pressableScale
import br.senai.tcc.telemetriafv.ui.theme.LocalSolaxPalette
import br.senai.tcc.telemetriafv.ui.theme.ThemeMode

@Composable
fun AccountSettingsScreen(
    state: AppUiState,
    onSaveSettings: (VehicleSettings) -> Unit,
    onSetCustomBackend: (String) -> Unit,
    onSetLocalBridge: (Boolean) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSaveCustomWeatherCity: (String) -> Unit,
    onRefresh: () -> Unit,
    onUpdateSimulator: (SimulatorUpdate) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val palette = LocalSolaxPalette.current
    val saved = state.repo.settings
    var vehicleName by remember(saved.vehicleName) { mutableStateOf(saved.vehicleName) }
    var sysVoltage by remember(saved.systemVoltage) { mutableIntStateOf(saved.systemVoltage) }
    var capacityAh by remember(saved.batteryCapacityAh) { mutableStateOf(saved.batteryCapacityAh.toInt().toString()) }
    var solarKwp by remember(saved.solarKwp) { mutableStateOf(saved.solarKwp.toString()) }
    var customServer by remember(state.repo.customBackendUrl) { mutableStateOf(state.repo.customBackendUrl) }
    var weatherCity by remember(state.repo.customWeatherCity) { mutableStateOf(state.repo.customWeatherCity) }
    var savedBanner by remember { mutableStateOf(false) }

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
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp)
        ) {
            Text("Conta e Configurações", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text("Aparência, localização do veículo, bateria e servidor 24/7", fontSize = 13.sp, color = palette.textMuted)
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
                        modifier = Modifier.size(50.dp).clip(CircleShape).background(palette.tealSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.School, contentDescription = null, tint = palette.teal, modifier = Modifier.size(26.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("TCC SENAI — Fotovoltaico Automotivo", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textPrimary)
                        Text("Domínio oficial: telemetriafv.duckdns.org", fontSize = 12.sp, color = palette.teal, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (state.repo.pendingSettingsSync) "Alterações salvas localmente (sincronizando...)"
                            else "Configurações sincronizadas com o servidor",
                            fontSize = 11.sp,
                            color = palette.textMuted
                        )
                    }
                }
            }

            // 2. Tema e Clima Local (Aparência Clara / Escura / Sistema + Cidade Meteorológica)
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DarkMode, contentDescription = null, tint = palette.teal, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Aparência e Localização do Veículo", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = palette.textPrimary)
                    }

                    Spacer(Modifier.height(12.dp))
                    Text("Tema do aplicativo", fontSize = 13.sp, color = palette.textMuted)
                    Spacer(Modifier.height(8.dp))

                    val primaryActionFill = if (palette.isDark) Color(0xFF13A388) else palette.teal

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ThemeMode.entries.forEach { mode ->
                            val selected = state.repo.themeMode == mode
                            val bg by animateColorAsState(
                                targetValue = if (selected) primaryActionFill else palette.cardSubtleFill,
                                animationSpec = tween(220),
                                label = "themeSegBg_${mode.name}"
                            )
                            val fg by animateColorAsState(
                                targetValue = if (selected) Color.White else palette.textPrimary,
                                animationSpec = tween(220),
                                label = "themeSegFg_${mode.name}"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(bg)
                                    .pressableScale(pressedScale = 0.94f) { onSetThemeMode(mode) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.labelPt,
                                    color = fg,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = palette.divider)
                    Spacer(Modifier.height(12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Cloud, contentDescription = null, tint = palette.cableBlue, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Clima no veículo: ${state.activeWeather.shortLocationLabel} · ${PtBrFormat.intOrDash(state.activeWeather.temperatureC)}°C (${state.activeWeather.condition.displayLabel(state.activeWeather.isDay)})",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = palette.textPrimary
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = weatherCity,
                        onValueChange = { weatherCity = it },
                        label = { Text("Cidade onde o veículo está") },
                        placeholder = { Text("Ex.: Araraquara, SP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = {
                                weatherCity = "Araraquara, SP"
                                onSaveCustomWeatherCity("Araraquara, SP")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Araraquara, SP", color = palette.textPrimary, fontSize = 13.sp)
                        }
                        Button(
                            onClick = { onSaveCustomWeatherCity(weatherCity) },
                            colors = ButtonDefaults.buttonColors(containerColor = primaryActionFill),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Salvar Cidade", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    }
                }
            }

            // 3. Configurações do Veículo e Usina
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.DirectionsCar, contentDescription = null, tint = palette.textPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Parâmetros do Veículo e Bateria", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = palette.textPrimary)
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
                            label = { Text("Painel solar (kWp)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    Text("Tensão nominal do sistema", fontSize = 13.sp, color = palette.textMuted)
                    Spacer(Modifier.height(6.dp))
                    val vehicleActionFill = if (palette.isDark) Color(0xFF13A388) else palette.teal
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(12, 24).forEach { v ->
                            val selected = sysVoltage == v
                            val vBg by animateColorAsState(
                                targetValue = if (selected) vehicleActionFill else palette.cardSubtleFill,
                                animationSpec = tween(200),
                                label = "voltBg_$v"
                            )
                            val vFg by animateColorAsState(
                                targetValue = if (selected) Color.White else palette.textPrimary,
                                animationSpec = tween(200),
                                label = "voltFg_$v"
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(vBg)
                                    .pressableScale(pressedScale = 0.95f) { sysVoltage = v }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$v V Automotivo",
                                    color = vFg,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Button(
                        onClick = {
                            val newSettings = saved.copy(
                                vehicleName = vehicleName.trim().ifBlank { "Volkswagen Amarok - Prata" },
                                systemVoltage = sysVoltage,
                                batteryCapacityAh = capacityAh.toDoubleOrNull()?.coerceIn(10.0, 1000.0) ?: 100.0,
                                solarKwp = solarKwp.toDoubleOrNull()?.coerceIn(0.02, 10.0) ?: 0.20
                            )
                            onSaveSettings(newSettings)
                            if (weatherCity.trim() != state.repo.customWeatherCity.trim()) {
                                onSaveCustomWeatherCity(weatherCity)
                            }
                            savedBanner = true
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = vehicleActionFill),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(46.dp)
                    ) {
                        Icon(Icons.Outlined.Save, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Salvar Configurações", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    AnimatedVisibility(visible = savedBanner) {
                        Column {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "✓ Salvo e enfileirado para sincronização com o servidor!",
                                fontSize = 12.sp,
                                color = palette.teal,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            // 4. Servidor 24/7 da Sala de Aula & Ponte Uplink Local
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.CloudDone, contentDescription = null, tint = palette.cableBlue, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Conexão com o Servidor 24/7", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = palette.textPrimary)
                    }

                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Túnel ativo resolvido: ${state.repo.activeBackendUrl.ifBlank { "Resolvendo via GitHub Raw..." }}",
                        fontSize = 12.sp,
                        color = palette.textMuted
                    )

                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Ponte Uplink Local ESP32-S3", fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = palette.textPrimary)
                            Text("Lê direto o ESP32 no Wi-Fi local se o túnel oscilar e retransmite ao servidor", fontSize = 11.sp, color = palette.textMuted)
                        }
                        Switch(
                            checked = state.repo.localBridgeEnabled,
                            onCheckedChange = onSetLocalBridge,
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = palette.teal)
                        )
                    }

                    Spacer(Modifier.height(12.dp))
                    HorizontalDivider(color = palette.divider)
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
                            Text("Automático", color = palette.textPrimary, fontSize = 13.sp)
                        }
                        Button(
                            onClick = {
                                onSetCustomBackend(customServer)
                                onRefresh()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (palette.isDark) palette.cableBlue else palette.textPrimary
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Reconectar", color = Color.White, fontSize = 13.sp)
                        }
                    }
                }
            }

            // 5. Simulador Interativo de Bancada
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Outlined.Tune, contentDescription = null, tint = palette.teal, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Simulador de Bancada", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textPrimary)
                                Text("Demonstra chuva, trovoada, nuvens escuras, cabos e alertas", fontSize = 11.sp, color = palette.textMuted)
                            }
                        }
                        Switch(
                            checked = state.simulator.enabled,
                            onCheckedChange = {
                                onUpdateSimulator(
                                    SimulatorUpdate(
                                        enabled = it,
                                        pvWatts = state.simulator.simulatedPvWatts,
                                        socPercent = state.simulator.simulatedSocPercent,
                                        tempC = state.simulator.simulatedTempC,
                                        alertPreset = state.simulator.simulatedAlert,
                                        weatherPreset = state.simulator.simulatedWeather
                                    )
                                )
                            },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = palette.teal)
                        )
                    }

                    AnimatedVisibility(
                        visible = state.simulator.enabled,
                        enter = expandVertically(tween(260, easing = FastOutSlowInEasing)) + fadeIn(tween(220)),
                        exit = shrinkVertically(tween(220)) + fadeOut(tween(180))
                    ) {
                        Column {
                            val maxPvSim = state.repo.settings.installedSolarWatts.toFloat().coerceAtLeast(200f)
                            Spacer(Modifier.height(12.dp))
                            Text("Potência Solar FV: ${PtBrFormat.intOrDash(state.simulator.simulatedPvWatts.toDouble())} W / ${PtBrFormat.intOrDash(state.repo.settings.installedSolarWatts)} Wp", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            Slider(
                                value = state.simulator.simulatedPvWatts.coerceIn(0f, maxPvSim),
                                onValueChange = {
                                    onUpdateSimulator(
                                        SimulatorUpdate(true, it, state.simulator.simulatedSocPercent, state.simulator.simulatedTempC, state.simulator.simulatedAlert, state.simulator.simulatedWeather)
                                    )
                                },
                                valueRange = 0f..maxPvSim,
                                colors = SliderDefaults.colors(thumbColor = palette.teal, activeTrackColor = palette.teal)
                            )

                            Text("Estado de Carga (SOC): ${PtBrFormat.intOrDash(state.simulator.simulatedSocPercent.toDouble())} %", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            Slider(
                                value = state.simulator.simulatedSocPercent,
                                onValueChange = {
                                    onUpdateSimulator(
                                        SimulatorUpdate(true, state.simulator.simulatedPvWatts, it, state.simulator.simulatedTempC, state.simulator.simulatedAlert, state.simulator.simulatedWeather)
                                    )
                                },
                                valueRange = 0f..100f,
                                colors = SliderDefaults.colors(thumbColor = palette.teal, activeTrackColor = palette.teal)
                            )

                            Text("Temperatura NTC: ${PtBrFormat.dec(state.simulator.simulatedTempC.toDouble(), 1)} °C", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.textPrimary)
                            Slider(
                                value = state.simulator.simulatedTempC,
                                onValueChange = {
                                    onUpdateSimulator(
                                        SimulatorUpdate(true, state.simulator.simulatedPvWatts, state.simulator.simulatedSocPercent, it, state.simulator.simulatedAlert, state.simulator.simulatedWeather)
                                    )
                                },
                                valueRange = 5f..55f,
                                colors = SliderDefaults.colors(thumbColor = palette.teal, activeTrackColor = palette.teal)
                            )

                            Spacer(Modifier.height(4.dp))
                            Text("Clima simulado na Amarok:", fontSize = 12.sp, color = palette.textMuted)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SimulatedWeatherPreset.entries.forEach { wp ->
                                    val selected = state.simulator.simulatedWeather == wp
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) palette.tealSoft else palette.cardSubtleFill)
                                            .pressableScale(pressedScale = 0.93f) {
                                                onUpdateSimulator(
                                                    SimulatorUpdate(true, state.simulator.simulatedPvWatts, state.simulator.simulatedSocPercent, state.simulator.simulatedTempC, state.simulator.simulatedAlert, wp)
                                                )
                                            }
                                            .padding(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = wp.shortLabel,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selected) palette.teal else palette.textMuted
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
