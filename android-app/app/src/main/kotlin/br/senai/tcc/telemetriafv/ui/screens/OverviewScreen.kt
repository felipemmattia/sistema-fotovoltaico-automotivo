package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SolarPower
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.HistoryPeriod
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.components.AmarokSolar3DScene
import br.senai.tcc.telemetriafv.ui.components.EnvironmentalBenefitsCard
import br.senai.tcc.telemetriafv.ui.components.FloatingSceneCallout
import br.senai.tcc.telemetriafv.ui.components.SocCircularArcGauge
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.components.SolaxEnergyChart
import br.senai.tcc.telemetriafv.ui.components.StatusPillBadge
import br.senai.tcc.telemetriafv.ui.theme.AlertErrorBg
import br.senai.tcc.telemetriafv.ui.theme.AlertErrorText
import br.senai.tcc.telemetriafv.ui.theme.AlertWarnBg
import br.senai.tcc.telemetriafv.ui.theme.AlertWarnText
import br.senai.tcc.telemetriafv.ui.theme.CableBlue
import br.senai.tcc.telemetriafv.ui.theme.CardWhite
import br.senai.tcc.telemetriafv.ui.theme.DividerLight
import br.senai.tcc.telemetriafv.ui.theme.NavyPrimary
import br.senai.tcc.telemetriafv.ui.theme.PageBackground
import br.senai.tcc.telemetriafv.ui.theme.SkyGradientMid
import br.senai.tcc.telemetriafv.ui.theme.SkyGradientTop
import br.senai.tcc.telemetriafv.ui.theme.SolaxTeal
import br.senai.tcc.telemetriafv.ui.theme.SolaxTealSoft
import br.senai.tcc.telemetriafv.ui.theme.TextMuted
import kotlinx.coroutines.launch

@Composable
fun OverviewScreen(
    state: AppUiState,
    onOpenSolar: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    onOpenDevicesTab: () -> Unit,
    onRefresh: () -> Unit,
    onSelectPeriod: (HistoryPeriod) -> Unit,
    onUpdateSimulator: (Boolean, Float, Float, Float) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val reading = state.activeReading
    val online = state.effectiveOnline
    val settings = state.repo.settings
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    var heroSlide by remember { mutableIntStateOf(0) } // 0 = Amarok 3D (Img 1), 1 = Resumo Energético (Img 4)
    var reset3DCameraCount by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }

    val bgBrush = Brush.verticalGradient(
        colors = listOf(SkyGradientTop, SkyGradientMid, PageBackground, PageBackground),
        startY = 0f,
        endY = 1450f
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .verticalScroll(scrollState)
            .padding(bottom = contentPadding.calculateBottomPadding() + 20.dp)
    ) {
        // =====================================================================
        // 1. CABEÇALHO SUPERIOR (Fiel à Imagem 1 e Imagem 4)
        // =====================================================================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = settings.vehicleName.uppercase(),
                    color = NavyPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(Modifier.width(8.dp))

                // Botão redondo (...) no canto superior direito igual ao mockup
                Box {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, NavyPrimary, CircleShape)
                            .clickable { menuExpanded = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = "Mais opções",
                            tint = NavyPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("Atualizar telemetria agora") },
                            leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onRefresh()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (state.simulator.enabled) "Desativar Simulador 3D de Bancada"
                                    else "Testar Reatividade 3D (Nuvens / Cabos)"
                                )
                            },
                            leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onUpdateSimulator(
                                    !state.simulator.enabled,
                                    state.simulator.simulatedPvWatts,
                                    state.simulator.simulatedSocPercent,
                                    state.simulator.simulatedTempC
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Configurações do veículo") },
                            onClick = {
                                menuExpanded = false
                                onOpenSettingsTab()
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatusPillBadge(
                    online = online,
                    alerts = reading?.controllerErrors.orEmpty(),
                    isSimulator = state.simulator.enabled,
                    onClick = if (!reading?.controllerErrors.isNullOrEmpty()) onOpenDevicesTab else null
                )

                if (state.repo.meshNodes > 0) {
                    Text(
                        text = "Mesh P2P · ${state.repo.meshNodes} nó(s)",
                        fontSize = 11.sp,
                        color = CableBlue,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Banner de alertas de hardware Epever (0x3200–0x3202) caso haja falha ativa
            val alerts = reading?.controllerErrors.orEmpty()
            if (online && alerts.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                alerts.take(2).forEach { al ->
                    val isErr = al.severity == "error"
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isErr) AlertErrorBg else AlertWarnBg)
                            .clickable { onOpenDevicesTab() }
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "⚠ ${al.label}",
                            color = if (isErr) AlertErrorText else AlertWarnText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = al.register,
                            color = if (isErr) AlertErrorText else AlertWarnText,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Faixa de temperatura NTC estilo "19,0~25,0°C" + botão redondo de câmera 3D à direita (Imagem 1)
            if (heroSlide == 0) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val tempDisplay = when {
                        !online || reading == null -> "— °C"
                        state.repo.tempMinToday != null && state.repo.tempMaxToday != null &&
                            kotlin.math.abs(state.repo.tempMaxToday - state.repo.tempMinToday) >= 0.3 ->
                            "${PtBrFormat.dec(state.repo.tempMinToday, 1)}~${PtBrFormat.dec(state.repo.tempMaxToday, 1)}"
                        else -> PtBrFormat.dec(reading.externalTemp, 1)
                    }

                    Text(
                        text = buildAnnotatedString {
                            withStyle(SpanStyle(color = NavyPrimary, fontWeight = FontWeight.Bold, fontSize = 22.sp)) {
                                append(tempDisplay)
                            }
                            if (online && reading != null) {
                                withStyle(SpanStyle(color = NavyPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)) {
                                    append("°C")
                                }
                            }
                        }
                    )

                    // Botão circular direito da Imagem 1 (reseta ângulo 3D da Amarok)
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.55f))
                            .border(1.2.dp, Color(0xFFB6C6D8), CircleShape)
                            .clickable { reset3DCameraCount++ },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = "Centralizar modelo 3D da Amarok",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // Painel opcional de Simulação 3D de Bancada (aparece apenas quando ativado no menu •••)
        if (state.simulator.enabled) {
            SolaxCard(
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Teste Interativo 3D (Nuvens & Cabos)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = NavyPrimary)
                            Text("Reduza a potência FV para ver as nuvens cinzas surgirem", fontSize = 11.sp, color = TextMuted)
                        }
                        Switch(
                            checked = state.simulator.enabled,
                            onCheckedChange = { onUpdateSimulator(it, state.simulator.simulatedPvWatts, state.simulator.simulatedSocPercent, state.simulator.simulatedTempC) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = SolaxTeal)
                        )
                    }
                    Text(
                        text = "Potência Solar FV: ${PtBrFormat.intOrDash(state.simulator.simulatedPvWatts.toDouble())} W / ${PtBrFormat.intOrDash(settings.installedSolarWatts)} Wp",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SolaxTeal
                    )
                    Slider(
                        value = state.simulator.simulatedPvWatts,
                        onValueChange = { onUpdateSimulator(true, it, state.simulator.simulatedSocPercent, state.simulator.simulatedTempC) },
                        valueRange = 0f..settings.installedSolarWatts.toFloat().coerceAtLeast(200f),
                        colors = SliderDefaults.colors(thumbColor = SolaxTeal, activeTrackColor = SolaxTeal)
                    )
                }
            }
        }

        // =====================================================================
        // 2. HERO SUPERIOR COM CARROSSEL (Slide 0: AMAROK 3D | Slide 1: BALANÇO IMG 4)
        // =====================================================================
        if (heroSlide == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(350.dp)
            ) {
                AmarokSolar3DScene(
                    online = online,
                    pvPowerWatts = reading?.pvPower?.toFloat() ?: 0f,
                    installedSolarWatts = settings.installedSolarWatts.toFloat(),
                    batterySocPercent = reading?.batterySoc?.toFloat() ?: 0f,
                    resetTrigger = reset3DCameraCount,
                    modifier = Modifier.fillMaxSize()
                )

                // Callout 1 (Superior Direito — "172 W Solar >" -> abre Tela Solar!)
                FloatingSceneCallout(
                    valueText = if (online && reading != null) PtBrFormat.intOrDash(reading.pvPower) else "—",
                    unitText = if (online && reading != null) "W" else "",
                    label = "Solar",
                    showChevron = true,
                    onClick = onOpenSolar,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 18.dp, end = 22.dp)
                )

                // Callout 2 (Superior Esquerdo — Sistema 12V Amarok, equivalente a "Casa" do mockup)
                FloatingSceneCallout(
                    valueText = if (online && reading != null) PtBrFormat.dec(reading.batteryVoltage, 1) else "—",
                    unitText = if (online && reading != null) "V" else "",
                    label = "Amarok 12V",
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = 56.dp, start = 20.dp)
                )

                // Callout 3 (Centro-Direita — "Bateria > SOC%" -> abre Tela Bateria!)
                FloatingSceneCallout(
                    valueText = if (online && reading != null) PtBrFormat.intOrDash(reading.batteryPower) else "—",
                    unitText = if (online && reading != null) "W" else "",
                    label = "Bateria",
                    highlightPercent = if (online && reading != null) "${PtBrFormat.dec(reading.batterySoc, 1)}%" else null,
                    showChevron = true,
                    onClick = onOpenBattery,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(top = 52.dp, end = 14.dp)
                )

                // Callout 4 (Inferior Direito — Estágio MPPT / Eficiência, equivalente a "Rede" do mockup)
                val eff = EnergyAnalytics.mpptEfficiencyPercent(reading?.pvPower, reading?.batteryPower)
                FloatingSceneCallout(
                    valueText = when {
                        !online || reading == null -> "—"
                        eff != null -> PtBrFormat.dec(eff, 0)
                        else -> PtBrFormat.dec(reading.pvVoltage, 1)
                    },
                    unitText = when {
                        !online || reading == null -> ""
                        eff != null -> "%"
                        else -> "V"
                    },
                    label = reading?.chargingStage ?: "MPPT Epever",
                    onClick = onOpenDevicesTab,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(bottom = 12.dp, end = 22.dp)
                )
            }
        } else {
            // Slide 1: Resumo Energético Superior idêntico ao topo da Imagem 4
            EnergySummaryGridSection(
                online = online,
                reading = reading,
                settings = settings,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }

        // Indicador de página do carrossel ("▬ •") idêntico à Imagem 1
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(if (heroSlide == 0) 24.dp else 9.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (heroSlide == 0) NavyPrimary else Color(0xFFCBD5E1))
                    .clickable { heroSlide = 0 }
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .width(if (heroSlide == 1) 24.dp else 9.dp)
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(if (heroSlide == 1) NavyPrimary else Color(0xFFCBD5E1))
                    .clickable { heroSlide = 1 }
            )
        }

        Spacer(Modifier.height(6.dp))

        // =====================================================================
        // 3. SEÇÃO "ENERGIA DIÁRIA" + CARD DE BATERIA COM ARCO 245° (Imagem 1)
        // =====================================================================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Energia diária",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
                Icon(
                    imageVector = Icons.Outlined.BarChart,
                    contentDescription = "Alternar resumo energético e gráfico",
                    tint = TextMuted,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .clickable {
                            heroSlide = if (heroSlide == 0) 1 else 0
                            scope.launch { scrollState.animateScrollTo(0) }
                        }
                )
            }

            // Card da Bateria com Arco Turquesa (Imagem 1 + ETA para 100% herdado do site!)
            val remKwh = EnergyAnalytics.remainingBatteryKwh(reading?.batterySoc, settings)
            val etaText = EnergyAnalytics.estimatedFullChargeText(reading, settings)
            SolaxCard(onClick = onOpenBattery) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Icon(
                            imageVector = Icons.Outlined.Bolt,
                            contentDescription = null,
                            tint = if (online && (reading?.batteryPower ?: 0.0) > 1.0) SolaxTeal else Color(0xFFCBD5E1),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = EnergyAnalytics.batteryStateTitle(reading),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Energia restante: ${if (online && remKwh != null) "${PtBrFormat.dec(remKwh, 2)} kWh" else "—"}",
                            fontSize = 13.sp,
                            color = TextMuted
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = etaText,
                            fontSize = 12.sp,
                            color = SolaxTeal,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    SocCircularArcGauge(
                        online = online,
                        socPercent = reading?.batterySoc,
                        sizeDp = 114.dp
                    )
                }
            }

            // Se estiver no Slide 0 (Amarok 3D), exibe também a grade energética 2x2 rolando a tela
            if (heroSlide == 0) {
                EnergySummaryGridSection(
                    online = online,
                    reading = reading,
                    settings = settings
                )
            }

            // =====================================================================
            // 4. CARD "GRÁFICO DE ENERGIA" (Imagem 4 — Multi-Série com 24h / 7d / 30d)
            // =====================================================================
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Gráfico de energia",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = NavyPrimary
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                HistoryPeriod.HOURS to "24h",
                                HistoryPeriod.DAYS to "7d",
                                HistoryPeriod.WEEKS to "30d"
                            ).forEach { (p, shortLabel) ->
                                val active = state.repo.selectedPeriod == p
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (active) SolaxTealSoft else Color(0xFFF1F5F9))
                                        .clickable { onSelectPeriod(p) }
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = shortLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (active) SolaxTeal else TextMuted
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    SolaxEnergyChart(
                        points = state.effectiveHistory,
                        singleBatteryMode = false,
                        heightDp = 210.dp
                    )
                }
            }

            // =====================================================================
            // 5. CARD "BENEFÍCIOS AMBIENTAIS" (Imagem 5 — CO2, Árvores, Carvão)
            // =====================================================================
            EnvironmentalBenefitsCard(
                energyTotalKwh = reading?.energyTotal ?: state.repo.latest?.energyTotal ?: 0.0
            )
        }
    }
}

@Composable
private fun EnergySummaryGridSection(
    online: Boolean,
    reading: br.senai.tcc.telemetriafv.data.TelemetryReading?,
    settings: br.senai.tcc.telemetriafv.data.VehicleSettings,
    modifier: Modifier = Modifier
) {
    val remKwh = EnergyAnalytics.remainingBatteryKwh(reading?.batterySoc, settings)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card superior dividido ao meio ("Gerada hoje" | "Pico FV hoje") igual à Imagem 4
        SolaxCard {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp, horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Gerada hoje", fontSize = 13.sp, color = TextMuted)
                    Spacer(Modifier.height(6.dp))
                    MetricValueUnitText(
                        value = if (online && reading != null) PtBrFormat.dec(reading.energyToday, 2) else "—",
                        unit = if (online && reading != null) "kWh" else ""
                    )
                }

                VerticalDivider(
                    modifier = Modifier.height(38.dp),
                    thickness = 1.dp,
                    color = DividerLight
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Pico FV hoje", fontSize = 13.sp, color = TextMuted)
                    Spacer(Modifier.height(6.dp))
                    MetricValueUnitText(
                        value = if (online && reading != null) PtBrFormat.dec(reading.peakPvPower, 1) else "—",
                        unit = if (online && reading != null) "W" else ""
                    )
                }
            }
        }

        // Grade 2x2 de cartões brancos com ícones circulares pastel (Imagem 4 adaptada à Amarok)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuadMetricCard(
                icon = Icons.Outlined.SolarPower,
                iconBg = Color(0xFFE6F2FE),
                iconTint = Color(0xFF2B7DE9),
                value = if (online && reading != null) PtBrFormat.dec(reading.energyTotal, 2) else "—",
                unit = if (online && reading != null) "kWh" else "",
                label = "Produzido pela\ncontroladora MPPT",
                modifier = Modifier.weight(1f)
            )
            QuadMetricCard(
                icon = Icons.Outlined.BatteryChargingFull,
                iconBg = Color(0xFFEDF2F7),
                iconTint = Color(0xFF4A5568),
                value = if (online && remKwh != null) PtBrFormat.dec(remKwh, 2) else "—",
                unit = if (online && remKwh != null) "kWh" else "",
                label = "Armazenada na\nbateria 80Ah",
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuadMetricCard(
                icon = Icons.Outlined.ElectricBolt,
                iconBg = SolaxTealSoft,
                iconTint = SolaxTeal,
                value = if (online && reading != null) PtBrFormat.dec(reading.pvPower, 1) else "—",
                unit = if (online && reading != null) "W" else "",
                label = "Geração solar\ninstantânea",
                modifier = Modifier.weight(1f)
            )
            QuadMetricCard(
                icon = Icons.Outlined.Bolt,
                iconBg = Color(0xFFEDF2F7),
                iconTint = Color(0xFF4A5568),
                value = if (online && reading != null) PtBrFormat.dec(reading.batteryVoltage, 2) else "—",
                unit = if (online && reading != null) "V" else "",
                label = "Tensão atual\nno cofre 12V",
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun QuadMetricCard(
    icon: ImageVector,
    iconBg: Color,
    iconTint: Color,
    value: String,
    unit: String,
    label: String,
    modifier: Modifier = Modifier
) {
    SolaxCard(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                MetricValueUnitText(value = value, unit = unit, fontSizeSp = 19)
                Spacer(Modifier.height(3.dp))
                Text(
                    text = label,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun MetricValueUnitText(value: String, unit: String, fontSizeSp: Int = 21) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = NavyPrimary, fontWeight = FontWeight.Bold, fontSize = fontSizeSp.sp)) {
                append(value)
            }
            if (unit.isNotBlank()) {
                withStyle(SpanStyle(color = TextMuted, fontWeight = FontWeight.Normal, fontSize = 12.sp)) {
                    append(" $unit")
                }
            }
        },
        maxLines = 1
    )
}
