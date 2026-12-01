package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.ElectricBolt
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.LightMode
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
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.graphics.lerp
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
import br.senai.tcc.telemetriafv.data.WeatherCondition
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.SimulatedAlertPreset
import br.senai.tcc.telemetriafv.ui.SimulatedWeatherPreset
import br.senai.tcc.telemetriafv.ui.SimulatorUpdate
import br.senai.tcc.telemetriafv.ui.components.AmarokSolar3DScene
import br.senai.tcc.telemetriafv.ui.components.AnimatedSpinIconButton
import br.senai.tcc.telemetriafv.ui.components.AnimatedThemeToggleButton
import br.senai.tcc.telemetriafv.ui.components.EnvironmentalBenefitsCard
import br.senai.tcc.telemetriafv.ui.components.LocalWeatherDetailDialog
import br.senai.tcc.telemetriafv.ui.components.SocCircularArcGauge
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.components.SolaxEnergyChart
import br.senai.tcc.telemetriafv.ui.components.StatusPillBadge
import br.senai.tcc.telemetriafv.ui.components.pressableScale
import br.senai.tcc.telemetriafv.ui.theme.LocalSolaxPalette
import br.senai.tcc.telemetriafv.ui.theme.ThemeMode
import kotlinx.coroutines.launch

@Composable
fun OverviewScreen(
    state: AppUiState,
    onOpenSolar: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    onOpenDevicesTab: () -> Unit,
    onRefresh: () -> Unit,
    onRefreshWeather: () -> Unit,
    onSaveCustomWeatherCity: (String) -> Unit,
    onSetThemeMode: (ThemeMode) -> Unit,
    onSelectPeriod: (HistoryPeriod) -> Unit,
    onUpdateSimulator: (SimulatorUpdate) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val palette = LocalSolaxPalette.current
    val reading = state.activeReading
    val online = state.effectiveOnline
    val weather = state.activeWeather
    val settings = state.repo.settings
    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()

    var heroSlide by remember { mutableIntStateOf(0) }
    var menuExpanded by remember { mutableStateOf(false) }
    var showWeatherDialog by remember { mutableStateOf(false) }

    if (showWeatherDialog) {
        LocalWeatherDetailDialog(
            weather = weather,
            customCity = state.repo.customWeatherCity,
            onSaveCustomCity = onSaveCustomWeatherCity,
            onRefreshWeather = onRefreshWeather,
            onDismiss = { showWeatherDialog = false }
        )
    }

    val alerts = reading?.controllerErrors.orEmpty()
    val attention = remember(online, alerts) {
        AmarokSceneLogic.mapComponentAttention(online, alerts)
    }
    val batteryAccentColor = when (attention.batteryTone) {
        AlertTone.ERROR -> palette.alertErrorText
        AlertTone.WARN -> palette.alertWarnText
        AlertTone.NONE -> palette.teal
    }

    // Adapta suavemente o gradiente do céu superior conforme o clima local!
    val weatherSkyTargetTop = when {
        palette.isDark && weather.condition == WeatherCondition.THUNDERSTORM -> Color(0xFF070E1A)
        palette.isDark -> palette.skyGradientTop
        !weather.isDay -> Color(0xFFB8CCE4)
        weather.condition == WeatherCondition.THUNDERSTORM -> Color(0xFFA9BACF)
        weather.condition == WeatherCondition.HEAVY_RAIN || weather.condition == WeatherCondition.RAIN -> Color(0xFFBACCE0)
        weather.condition == WeatherCondition.OVERCAST || weather.condition == WeatherCondition.FOG -> Color(0xFFCAD9EA)
        else -> palette.skyGradientTop
    }
    val animSkyTop by animateColorAsState(weatherSkyTargetTop, tween(650), label = "overviewSkyTop")
    val animSkyMid by animateColorAsState(
        targetValue = if (!palette.isDark && (weather.condition == WeatherCondition.THUNDERSTORM || weather.condition == WeatherCondition.RAIN || weather.condition == WeatherCondition.HEAVY_RAIN)) {
            lerp(palette.skyGradientMid, Color(0xFFD5E1EE), 0.65f)
        } else palette.skyGradientMid,
        animationSpec = tween(650),
        label = "overviewSkyMid"
    )

    val bgBrush = Brush.verticalGradient(
        colors = listOf(animSkyTop, animSkyMid, palette.pageBackground, palette.pageBackground),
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
        // 1. CABEÇALHO SUPERIOR COM BOTÃO RÁPIDO DE TEMA ESCURO E MENU
        // =====================================================================
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val titleUpper = settings.vehicleName.uppercase()
                var titleScaleFactor by remember(titleUpper) { mutableFloatStateOf(1f) }
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val baseTitleSp = (maxWidth.value / (titleUpper.length.coerceAtLeast(1) * 0.655f))
                        .coerceIn(13.0f, 17.5f)
                    Text(
                        text = titleUpper,
                        color = palette.textPrimary,
                        fontSize = (baseTitleSp * titleScaleFactor).coerceAtLeast(12.0f).sp,
                        letterSpacing = (-0.25).sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { result ->
                            if (result.hasVisualOverflow && titleScaleFactor > 0.78f) {
                                titleScaleFactor *= 0.95f
                            }
                        }
                    )
                }

                Spacer(Modifier.width(8.dp))

                AnimatedThemeToggleButton(
                    isDark = palette.isDark,
                    onToggle = {
                        onSetThemeMode(if (palette.isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                    }
                )

                Spacer(Modifier.width(6.dp))

                Box {
                    Box(
                        modifier = Modifier
                            .size(31.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, palette.textPrimary, CircleShape)
                            .pressableScale(pressedScale = 0.88f) { menuExpanded = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MoreHoriz,
                            contentDescription = "Mais opções",
                            tint = palette.textPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        containerColor = palette.cardSurface
                    ) {
                        DropdownMenuItem(
                            text = { Text("Atualizar telemetria e clima", color = palette.textPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.Refresh, contentDescription = null, tint = palette.teal) },
                            onClick = {
                                menuExpanded = false
                                onRefresh()
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (palette.isDark) "Mudar para Tema Claro" else "Mudar para Tema Escuro",
                                    color = palette.textPrimary
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    if (palette.isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                    contentDescription = null,
                                    tint = palette.textPrimary
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onSetThemeMode(if (palette.isDark) ThemeMode.LIGHT else ThemeMode.DARK)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (state.simulator.enabled) "Desativar Simulador de Bancada"
                                    else "Testar Reatividade (Clima, Sol, Cabos e Alertas)",
                                    color = palette.textPrimary
                                )
                            },
                            leadingIcon = { Icon(Icons.Outlined.Tune, contentDescription = null, tint = palette.teal) },
                            onClick = {
                                menuExpanded = false
                                onUpdateSimulator(
                                    SimulatorUpdate(
                                        enabled = !state.simulator.enabled,
                                        pvWatts = state.simulator.simulatedPvWatts,
                                        socPercent = state.simulator.simulatedSocPercent,
                                        tempC = state.simulator.simulatedTempC,
                                        alertPreset = state.simulator.simulatedAlert,
                                        weatherPreset = state.simulator.simulatedWeather
                                    )
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clima e local do veículo", color = palette.textPrimary) },
                            leadingIcon = { Icon(Icons.Outlined.Cloud, contentDescription = null, tint = palette.cableBlue) },
                            onClick = {
                                menuExpanded = false
                                showWeatherDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Configurações do veículo", color = palette.textPrimary) },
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
                        color = palette.cableBlue,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Banner animado de alertas de hardware Epever (0x3200–0x3202)
            AnimatedVisibility(
                visible = online && alerts.isNotEmpty(),
                enter = expandVertically(tween(240)) + fadeIn(tween(220)),
                exit = shrinkVertically(tween(200)) + fadeOut(tween(180))
            ) {
                val sortedAlerts = remember(alerts) {
                    alerts.sortedBy { if (it.severity.equals("error", ignoreCase = true)) 0 else 1 }
                }
                Column {
                    Spacer(Modifier.height(8.dp))
                    sortedAlerts.take(3).forEach { al ->
                        val isErr = al.severity.equals("error", ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isErr) palette.alertErrorBg else palette.alertWarnBg)
                                .pressableScale(pressedScale = 0.98f, onClick = onOpenDevicesTab)
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "⚠ ${al.label}",
                                color = if (isErr) palette.alertErrorText else palette.alertWarnText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = al.register,
                                color = if (isErr) palette.alertErrorText else palette.alertWarnText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Faixa de temperatura NTC estilo "19,0~25,0°C" + botão circular giratório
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
                            withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 22.sp)) {
                                append(tempDisplay)
                            }
                            if (online && reading != null) {
                                withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)) {
                                    append("°C")
                                }
                            }
                        }
                    )

                    AnimatedSpinIconButton(
                        icon = Icons.Outlined.Explore,
                        contentDescription = "Sincronizar leitura e clima da Amarok",
                        onClick = onRefresh
                    )
                }
            }
        }

        // Painel animado de Simulação de Bancada (aparece quando ativado no menu •••)
        AnimatedVisibility(
            visible = state.simulator.enabled,
            enter = expandVertically(tween(280, easing = FastOutSlowInEasing)) + fadeIn(tween(240)),
            exit = shrinkVertically(tween(220)) + fadeOut(tween(180))
        ) {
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
                                color = palette.textPrimary
                            )
                            Text(
                                "Teste chuva, trovoada, nuvens escuras, cabos duplos e alertas",
                                fontSize = 11.sp,
                                color = palette.textMuted
                            )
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

                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Potência Solar FV: ${PtBrFormat.intOrDash(state.simulator.simulatedPvWatts.toDouble())} W / ${PtBrFormat.intOrDash(settings.installedSolarWatts)} Wp",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.teal
                    )
                    val maxPvSim = settings.installedSolarWatts.toFloat().coerceAtLeast(200f)
                    Slider(
                        value = state.simulator.simulatedPvWatts.coerceIn(0f, maxPvSim),
                        onValueChange = {
                            onUpdateSimulator(
                                SimulatorUpdate(
                                    enabled = true,
                                    pvWatts = it,
                                    socPercent = state.simulator.simulatedSocPercent,
                                    tempC = state.simulator.simulatedTempC,
                                    alertPreset = state.simulator.simulatedAlert,
                                    weatherPreset = state.simulator.simulatedWeather
                                )
                            )
                        },
                        valueRange = 0f..maxPvSim,
                        colors = SliderDefaults.colors(thumbColor = palette.teal, activeTrackColor = palette.teal)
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
                                SimulatorUpdate(
                                    enabled = true,
                                    pvWatts = state.simulator.simulatedPvWatts,
                                    socPercent = it,
                                    tempC = state.simulator.simulatedTempC,
                                    alertPreset = state.simulator.simulatedAlert,
                                    weatherPreset = state.simulator.simulatedWeather
                                )
                            )
                        },
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(thumbColor = batteryAccentColor, activeTrackColor = batteryAccentColor)
                    )

                    Text(
                        text = "Ambiente Climático da Amarok:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textMuted
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SimulatedWeatherPreset.entries.forEach { wp ->
                            val selected = state.simulator.simulatedWeather == wp
                            val chipBg by animateColorAsState(
                                targetValue = if (selected) palette.tealSoft else palette.cardSubtleFill,
                                animationSpec = tween(200),
                                label = "wChipBg_${wp.name}"
                            )
                            val chipFg by animateColorAsState(
                                targetValue = if (selected) palette.teal else palette.textMuted,
                                animationSpec = tween(200),
                                label = "wChipFg_${wp.name}"
                            )
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(chipBg)
                                    .pressableScale(pressedScale = 0.93f) {
                                        onUpdateSimulator(
                                            SimulatorUpdate(
                                                enabled = true,
                                                pvWatts = state.simulator.simulatedPvWatts,
                                                socPercent = state.simulator.simulatedSocPercent,
                                                tempC = state.simulator.simulatedTempC,
                                                alertPreset = state.simulator.simulatedAlert,
                                                weatherPreset = wp
                                            )
                                        )
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = wp.shortLabel,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = chipFg
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "Teste de Aviso / Falha nos Componentes:",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.textMuted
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
                                !selected -> palette.cardSubtleFill
                                preset == SimulatedAlertPreset.NONE -> palette.tealSoft
                                preset == SimulatedAlertPreset.BAT_UNDERVOLT -> palette.alertWarnBg
                                else -> palette.alertErrorBg
                            }
                            val chipFg = when {
                                !selected -> palette.textMuted
                                preset == SimulatedAlertPreset.NONE -> palette.teal
                                preset == SimulatedAlertPreset.BAT_UNDERVOLT -> palette.alertWarnText
                                else -> palette.alertErrorText
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(chipBg)
                                    .pressableScale(pressedScale = 0.93f) {
                                        onUpdateSimulator(
                                            SimulatorUpdate(
                                                enabled = true,
                                                pvWatts = state.simulator.simulatedPvWatts,
                                                socPercent = state.simulator.simulatedSocPercent,
                                                tempC = state.simulator.simulatedTempC,
                                                alertPreset = preset,
                                                weatherPreset = state.simulator.simulatedWeather
                                            )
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
        // 2. HERO SUPERIOR COM TRANSIÇÃO ANIMADA DE CARROSSEL
        // =====================================================================
        AnimatedContent(
            targetState = heroSlide,
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally(tween(300, easing = FastOutSlowInEasing)) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(260)))
                    .togetherWith(
                        slideOutHorizontally(tween(260, easing = FastOutSlowInEasing)) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(200))
                    )
            },
            label = "heroCarousel"
        ) { slide ->
            if (slide == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(571f / 490f)
                ) {
                    AmarokSolar3DScene(
                        online = online,
                        reading = reading,
                        installedSolarWatts = settings.installedSolarWatts.toFloat(),
                        weather = weather,
                        onOpenSolar = onOpenSolar,
                        onOpenBattery = onOpenBattery,
                        onOpenDevices = onOpenDevicesTab,
                        onWeatherClick = { showWeatherDialog = true },
                        showCallouts = true,
                        showWeatherBadge = true,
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
        }

        // Indicador animado de página do carrossel ("▬ •")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(0, 1).forEachIndexed { idx, page ->
                if (idx > 0) Spacer(Modifier.width(6.dp))
                val isSelected = heroSlide == page
                val dotW by animateDpAsState(
                    targetValue = if (isSelected) 24.dp else 9.dp,
                    animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow),
                    label = "carouselDotW_$page"
                )
                val dotCol by animateColorAsState(
                    targetValue = if (isSelected) palette.textPrimary else palette.borderSubtle,
                    animationSpec = tween(220),
                    label = "carouselDotCol_$page"
                )
                Box(
                    modifier = Modifier
                        .width(dotW)
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(dotCol)
                        .pressableScale(pressedScale = 0.86f) { heroSlide = page }
                )
            }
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
                    color = palette.textPrimary
                )
                Icon(
                    imageVector = Icons.Outlined.BarChart,
                    contentDescription = "Alternar resumo energético e gráfico",
                    tint = palette.textMuted,
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .pressableScale(pressedScale = 0.88f) {
                            heroSlide = if (heroSlide == 0) 1 else 0
                            scope.launch { scrollState.animateScrollTo(0) }
                        }
                )
            }

            val remKwh = EnergyAnalytics.remainingBatteryKwh(reading?.batterySoc, settings)
            val etaText = EnergyAnalytics.estimatedFullChargeText(reading, settings, weather)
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
                                online && (reading?.batteryPower ?: 0.0) > 1.0 -> palette.teal
                                else -> palette.borderSubtle
                            },
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = EnergyAnalytics.batteryStateTitle(reading),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (attention.batteryTone != AlertTone.NONE) batteryAccentColor else palette.textPrimary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Energia restante: ${if (online && remKwh != null) "${PtBrFormat.dec(remKwh, 2)} kWh" else "—"}",
                            fontSize = 13.sp,
                            color = palette.textMuted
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
                            color = palette.textPrimary
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(
                                HistoryPeriod.HOURS to "24h",
                                HistoryPeriod.DAYS to "7d",
                                HistoryPeriod.WEEKS to "30d"
                            ).forEach { (p, shortLabel) ->
                                val active = state.repo.selectedPeriod == p
                                val chipBg by animateColorAsState(
                                    targetValue = if (active) palette.tealSoft else palette.cardSubtleFill,
                                    animationSpec = tween(220),
                                    label = "periodBg_${p.name}"
                                )
                                val chipFg by animateColorAsState(
                                    targetValue = if (active) palette.teal else palette.textMuted,
                                    animationSpec = tween(220),
                                    label = "periodFg_${p.name}"
                                )
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(chipBg)
                                        .pressableScale(pressedScale = 0.92f) { onSelectPeriod(p) }
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = shortLabel,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = chipFg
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
    val palette = LocalSolaxPalette.current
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
                    Text("Gerado hoje", fontSize = 13.sp, color = palette.textMuted)
                    Spacer(Modifier.height(6.dp))
                    MetricValueUnitText(
                        value = if (online && reading != null) PtBrFormat.dec(reading.energyToday, 2) else "—",
                        unit = if (online && reading != null) "kWh" else ""
                    )
                }

                VerticalDivider(
                    modifier = Modifier.height(38.dp),
                    thickness = 1.dp,
                    color = palette.divider
                )

                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("Pico solar hoje", fontSize = 13.sp, color = palette.textMuted)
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
                iconBg = palette.infoSoftBg,
                iconTint = palette.infoTint,
                value = if (online && reading != null) PtBrFormat.dec(reading.energyTotal, 2) else "—",
                unit = if (online && reading != null) "kWh" else "",
                label = "Total gerado\npelo painel solar",
                modifier = Modifier.weight(1f)
            )
            QuadMetricCard(
                icon = Icons.Outlined.BatteryChargingFull,
                iconBg = palette.neutralSoftBg,
                iconTint = palette.neutralIconTint,
                value = if (online && remKwh != null) PtBrFormat.dec(remKwh, 2) else "—",
                unit = if (online && remKwh != null) "kWh" else "",
                label = "Carga atual na\nbateria ${settings.batteryCapacityAh.toInt()}Ah",
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            QuadMetricCard(
                icon = Icons.Outlined.ElectricBolt,
                iconBg = palette.tealSoft,
                iconTint = palette.teal,
                value = if (online && reading != null) PtBrFormat.dec(reading.pvPower, 1) else "—",
                unit = if (online && reading != null) "W" else "",
                label = "Geração solar\ninstantânea",
                modifier = Modifier.weight(1f)
            )
            QuadMetricCard(
                icon = Icons.Outlined.Bolt,
                iconBg = palette.neutralSoftBg,
                iconTint = palette.neutralIconTint,
                value = if (online && reading != null) PtBrFormat.dec(reading.batteryVoltage, 2) else "—",
                unit = if (online && reading != null) "V" else "",
                label = "Tensão atual da\nbateria ${settings.systemVoltage}V",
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
    val palette = LocalSolaxPalette.current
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
                    color = palette.textMuted
                )
            }
        }
    }
}

@Composable
private fun MetricValueUnitText(value: String, unit: String, fontSizeSp: Int = 21) {
    val palette = LocalSolaxPalette.current
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = fontSizeSp.sp)) {
                append(value)
            }
            if (unit.isNotBlank()) {
                withStyle(SpanStyle(color = palette.textMuted, fontWeight = FontWeight.Normal, fontSize = 12.sp)) {
                    append(" $unit")
                }
            }
        },
        maxLines = 1
    )
}
