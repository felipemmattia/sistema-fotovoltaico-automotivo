package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SolarPower
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import br.senai.tcc.telemetriafv.data.AlertTone
import br.senai.tcc.telemetriafv.data.AmarokSceneLogic
import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.HistoryPeriod
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.SimulatedAlertPreset
import br.senai.tcc.telemetriafv.ui.components.AmarokSolar3DScene
import br.senai.tcc.telemetriafv.ui.components.EnvironmentalBenefitsCard
import br.senai.tcc.telemetriafv.ui.components.SocCircularArcGauge
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.components.SolaxEnergyChart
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
    onUpdateSimulator: (Boolean, Float, Float, Float, SimulatedAlertPreset) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val reading = state.activeReading
    val online = state.effectiveOnline
    val settings = state.repo.settings
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    var heroSlide by remember { mutableIntStateOf(0) } // 0 = Amarok em Corte, 1 = Resumo Energético
    var menuExpanded by remember { mutableStateOf(false) }

    val alerts = reading?.controllerErrors.orEmpty()
    val attention = remember(online, alerts) {
        AmarokSceneLogic.mapComponentAttention(online, alerts)
    }
    val batteryAccentColor = when (attention.batteryTone) {
        AlertTone.ERROR -> AlertErrorText
        AlertTone.WARN -> AlertWarnText
        AlertTone.NONE -> SolaxTeal
    }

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
        // 1. CABEÇALHO SUPERIOR (Fiel à imagem de referência da Amarok)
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
                                    if (state.simulator.enabled) "Desativar Simulador de Bancada"
                                    else "Testar Reatividade (Sol, Cabos, Bateria e Alertas)"
                                )
                            },
                            leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onUpdateSimulator(
                                    !state.simulator.enabled,
                                    state.simulator.simulatedPvWatts,
                                    state.simulator.simulatedSocPercent,
                                    state.simulator.simulatedTempC,
                                    state.simulator.simulatedAlert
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
                    alerts = alerts,
                    isSimulator = state.simulator.enabled,
                    onClick = if (alerts.isNotEmpty()) onOpenDevicesTab else null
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

            // Banner de alertas de hardware Epever (0x3200–0x3202) caso haja falha/aviso ativo
            if (online && alerts.isNotEmpty()) {
                val sortedAlerts = remember(alerts) {
                    alerts.sortedBy { if (it.severity.equals("error", ignoreCase = true)) 0 else 1 }
                }
                Spacer(Modifier.height(8.dp))
                sortedAlerts.take(3).forEach { al ->
                    val isErr = al.severity.equals("error", ignoreCase = true)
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

            // Faixa de temperatura NTC estilo "19,0~25,0°C" + botão circular direito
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

                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.55f))
                            .border(1.2.dp, Color(0xFFB6C6D8), CircleShape)
                            .clickable { onRefresh() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Explore,
                            contentDescription = "Sincronizar leitura da Amarok",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }
        }

        // Painel opcional de Simulação de Bancada (aparece apenas quando ativado no menu •••)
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
                            Text(
                                "Simulador de Reatividade (Bancada)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = NavyPrimary
                            )
                            Text(
                                "0 W deixa cabos translúcidos e céu nublado; mais W acelera partículas e reflexo solar",
                                fontSize = 11.sp,
                                color = TextMuted
                            )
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

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Potência Solar FV: ${PtBrFormat.intOrDash(state.simulator.simulatedPvWatts.toDouble())} W / ${PtBrFormat.intOrDash(settings.installedSolarWatts)} Wp",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = SolaxTeal
                    )
                    val maxPvSim = settings.installedSolarWatts.toFloat().coerceAtLeast(200f)
                    Slider(
                        value = state.simulator.simulatedPvWatts.coerceIn(0f, maxPvSim),
                        onValueChange = {
                            onUpdateSimulator(
                                true,
                                it,
                                state.simulator.simulatedSocPercent,
                                state.simulator.simulatedTempC,
                                state.simulator.simulatedAlert
                            )
                        },
                        valueRange = 0f..maxPvSim,
                        colors = SliderDefaults.colors(thumbColor = SolaxTeal, activeTrackColor = SolaxTeal)
                    )

                    Text(
                        text = "Carga da Bateria (SOC): ${PtBrFormat.intOrDash(state.simulator.simulatedSocPercent.toDouble())}%",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = batteryAccentColor
                    )
                    Slider(
                        value = state.simulator.simulatedSocPercent,
                        onValueChange = {
                            onUpdateSimulator(
                                true,
                                state.simulator.simulatedPvWatts,
                                it,
                                state.simulator.simulatedTempC,
                                state.simulator.simulatedAlert
                            )
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = batteryAccentColor, activeTrackColor = batteryAccentColor)
                    )

                    Text(
                        text = "Teste de Aviso / Falha nos Componentes:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SimulatedAlertPreset.entries.forEach { preset ->
                            val selected = state.simulator.simulatedAlert == preset
                            val chipBg = when {
                                !selected -> Color(0xFFF1F5F9)
                                preset == SimulatedAlertPreset.NONE -> SolaxTealSoft
                                preset == SimulatedAlertPreset.BAT_UNDERVOLT -> AlertWarnBg
                                else -> AlertErrorBg
                            }
                            val chipFg = when {
                                !selected -> TextMuted
                                preset == SimulatedAlertPreset.NONE -> SolaxTeal
                                preset == SimulatedAlertPreset.BAT_UNDERVOLT -> AlertWarnText
                                else -> AlertErrorText
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(chipBg)
                                    .clickable {
                                        onUpdateSimulator(
                                            true,
                                            state.simulator.simulatedPvWatts,
                                            state.simulator.simulatedSocPercent,
                                            state.simulator.simulatedTempC,
                                            preset
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = preset.shortLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = chipFg
                                )
                            }
                        }
                    }
                }
            }
        }

        // =====================================================================
        // 2. HERO SUPERIOR COM CARROSSEL (Slide 0: AMAROK EM CORTE | Slide 1: BALANÇO)
        // =====================================================================
        if (heroSlide == 0) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(571f / 490f)
            ) {
                AmarokSolar3DScene(
                    online = online,
                    reading = reading,
                    installedSolarWatts = settings.installedSolarWatts.toFloat(),
                    onOpenSolar = onOpenSolar,
                    onOpenBattery = onOpenBattery,
                    onOpenDevices = onOpenDevicesTab,
                    showCallouts = true,
                    modifier = Modifier.fillMaxSize()
                )
            }
        } else {
            EnergySummaryGridSection(
                online = online,
                reading = reading,
                settings = settings,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp)
            )
        }

        // Indicador de página do carrossel ("▬ •")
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
        // 3. SEÇÃO "ENERGIA DIÁRIA" + CARD DE BATERIA COM ARCO 245°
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
                            tint = when {
                                attention.batteryTone != AlertTone.NONE -> batteryAccentColor
                                online && (reading?.batteryPower ?: 0.0) > 1.0 -> SolaxTeal
                                else -> Color(0xFFCBD5E1)
                            },
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = EnergyAnalytics.batteryStateTitle(reading),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (attention.batteryTone != AlertTone.NONE) batteryAccentColor else NavyPrimary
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
                            color = batteryAccentColor,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    SocCircularArcGauge(
                        online = online,
                        socPercent = reading?.batterySoc,
                        arcColor = batteryAccentColor,
                        sizeDp = 114.dp
                    )
                }
            }

            if (heroSlide == 0) {
                EnergySummaryGridSection(
                    online = online,
                    reading = reading,
                    settings = settings
                )
            }

            // =====================================================================
            // 4. CARD "GRÁFICO DE ENERGIA" (Multi-Série com 24h / 7d / 30d)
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
            // 5. CARD "BENEFÍCIOS AMBIENTAIS" (CO2, Árvores, Carvão)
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
