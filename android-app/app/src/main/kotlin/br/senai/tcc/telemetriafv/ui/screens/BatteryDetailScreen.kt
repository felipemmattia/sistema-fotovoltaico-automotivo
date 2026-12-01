package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.CloseFullscreen
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.OpenInFull
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.AlertTone
import br.senai.tcc.telemetriafv.data.AmarokSceneLogic
import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.HistoryPeriod
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.components.BatteryPack3DHero
import br.senai.tcc.telemetriafv.ui.components.SocCircularArcGauge
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.components.SolaxEnergyChart
import br.senai.tcc.telemetriafv.ui.components.pressableScale
import br.senai.tcc.telemetriafv.ui.theme.LocalSolaxPalette

@Composable
fun BatteryDetailScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onSelectPeriod: (HistoryPeriod) -> Unit,
    onOpenSettingsTab: () -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val palette = LocalSolaxPalette.current
    val reading = state.activeReading
    val online = state.effectiveOnline
    val settings = state.repo.settings
    var chartTall by remember { mutableStateOf(false) }
    var periodDropdown by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(palette.skyGradientTop, palette.skyGradientMid, palette.pageBackground),
                    startY = 0f,
                    endY = 1000f
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.CenterStart)
                    .pressableScale(pressedScale = 0.86f, onClick = onBack),
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
                    contentDescription = "Voltar",
                    tint = palette.textPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = "Bateria",
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = palette.textPrimary,
                modifier = Modifier.align(Alignment.Center)
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .align(Alignment.CenterEnd)
                    .pressableScale(pressedScale = 0.86f, onClick = onOpenSettingsTab),
                contentAlignment = Alignment.CenterEnd
            ) {
                Icon(
                    imageVector = Icons.Outlined.MoreHoriz,
                    contentDescription = "Ajustes da bateria",
                    tint = palette.textPrimary
                )
            }
        }

        val dotCol = if (palette.isDark) {
            Color(0xFF2B4160).copy(alpha = 0.45f)
        } else {
            Color(0xFFC5D5E6).copy(alpha = 0.55f)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(235.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val step = 20.dp.toPx()
                var y = step * 0.5f
                while (y < size.height) {
                    var x = step * 0.5f
                    while (x < size.width) {
                        drawCircle(dotCol, radius = 1.6f, center = Offset(x, y))
                        x += step
                    }
                    y += step
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1.05f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.pressableScale(pressedScale = 0.96f, onClick = onOpenSettingsTab)
                    ) {
                        Text(
                            text = "Bateria Automotiva ${settings.systemVoltage}V",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary,
                            maxLines = 1
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = palette.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Text("Capacidade nominal", fontSize = 13.sp, color = palette.textMuted)
                    Text(
                        text = "${settings.systemVoltage}V · ${PtBrFormat.intOrDash(settings.batteryCapacityAh)} Ah (${PtBrFormat.dec(settings.totalBatteryKwh, 2)} kWh)",
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                    Spacer(Modifier.height(16.dp))
                    Text("Temperatura da bateria", fontSize = 13.sp, color = palette.textMuted)
                    Spacer(Modifier.height(2.dp))
                    val tempTxt = when {
                        !online || reading == null -> "— °C"
                        state.repo.tempMinToday != null && state.repo.tempMaxToday != null &&
                            kotlin.math.abs(state.repo.tempMaxToday - state.repo.tempMinToday) >= 0.3 ->
                            "${PtBrFormat.dec(state.repo.tempMinToday, 0)}°C~${PtBrFormat.dec(state.repo.tempMaxToday, 0)}°C (${PtBrFormat.dec(reading.externalTemp, 1)}°C)"
                        else -> "${PtBrFormat.dec(reading.externalTemp, 1)}°C"
                    }
                    Text(
                        text = tempTxt,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.textPrimary
                    )
                }

                val attention = remember(online, reading?.controllerErrors) {
                    AmarokSceneLogic.mapComponentAttention(online, reading?.controllerErrors.orEmpty())
                }
                BatteryPack3DHero(
                    online = online,
                    socPercent = reading?.batterySoc?.toFloat() ?: 0f,
                    tempCelsius = reading?.externalTemp?.toFloat() ?: 25f,
                    alertTone = attention.batteryTone,
                    modifier = Modifier
                        .weight(0.95f)
                        .height(210.dp)
                )
            }
        }

        val batteryAttentionTone = remember(online, reading?.controllerErrors) {
            AmarokSceneLogic.mapComponentAttention(online, reading?.controllerErrors.orEmpty()).batteryTone
        }
        val batArcColor = when (batteryAttentionTone) {
            AlertTone.ERROR -> palette.alertErrorText
            AlertTone.WARN -> palette.alertWarnText
            AlertTone.NONE -> palette.teal
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            val remKwh = EnergyAnalytics.remainingBatteryKwh(reading?.batterySoc, settings)
            SolaxCard {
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
                                batteryAttentionTone != AlertTone.NONE -> batArcColor
                                online && (reading?.batteryPower ?: 0.0) > 1.0 -> palette.teal
                                else -> palette.borderSubtle
                            },
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = EnergyAnalytics.batteryStateTitle(reading),
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (batteryAttentionTone != AlertTone.NONE) batArcColor else palette.textPrimary
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (online && reading != null) {
                                "${PtBrFormat.dec(reading.batteryVoltage, 2)} V · ${PtBrFormat.dec(reading.batteryCurrent, 2)} A · ${PtBrFormat.dec(reading.batteryPower, 1)} W"
                            } else "Sem telemetria ativa",
                            fontSize = 13.sp,
                            color = palette.textMuted
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = EnergyAnalytics.estimatedFullChargeText(reading, settings, state.activeWeather),
                            fontSize = 12.sp,
                            color = batArcColor,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    SocCircularArcGauge(
                        online = online,
                        socPercent = reading?.batterySoc,
                        subLabelKwh = if (online && remKwh != null) "${PtBrFormat.dec(remKwh, 2)} kWh" else "—",
                        arcColor = batArcColor,
                        sizeDp = 114.dp
                    )
                }
            }

            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Análise energética",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = palette.textPrimary
                        )
                        Icon(
                            imageVector = if (chartTall) Icons.Outlined.CloseFullscreen else Icons.Outlined.OpenInFull,
                            contentDescription = "Expandir gráfico",
                            tint = palette.textPrimary,
                            modifier = Modifier
                                .size(22.dp)
                                .pressableScale(pressedScale = 0.88f) { chartTall = !chartTall }
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    val periods = HistoryPeriod.entries
                    val curIdx = periods.indexOf(state.repo.selectedPeriod).coerceAtLeast(0)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, palette.divider, RoundedCornerShape(6.dp))
                                .pressableScale(pressedScale = 0.88f) {
                                    val prev = periods[(curIdx - 1 + periods.size) % periods.size]
                                    onSelectPeriod(prev)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Anterior", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                        }

                        Box {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .pressableScale(pressedScale = 0.94f) { periodDropdown = true }
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val centerLabel = when (state.repo.selectedPeriod) {
                                    HistoryPeriod.HOURS -> PtBrFormat.formatDateDots()
                                    HistoryPeriod.DAYS -> "Últimos 7 dias"
                                    HistoryPeriod.WEEKS -> "Últimos 30 dias"
                                }
                                Text(
                                    text = "$centerLabel ▾",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = palette.textPrimary
                                )
                            }

                            DropdownMenu(
                                expanded = periodDropdown,
                                onDismissRequest = { periodDropdown = false },
                                containerColor = palette.cardSurface
                            ) {
                                periods.forEach { p ->
                                    DropdownMenuItem(
                                        text = { Text(p.labelPt, color = palette.textPrimary) },
                                        onClick = {
                                            periodDropdown = false
                                            onSelectPeriod(p)
                                        }
                                    )
                                }
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .border(1.dp, palette.divider, RoundedCornerShape(6.dp))
                                .pressableScale(pressedScale = 0.88f) {
                                    val next = periods[(curIdx + 1) % periods.size]
                                    onSelectPeriod(next)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Próximo", tint = palette.textPrimary, modifier = Modifier.size(18.dp))
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    SolaxEnergyChart(
                        points = state.effectiveHistory,
                        singleBatteryMode = true,
                        heightDp = if (chartTall) 300.dp else 210.dp
                    )
                }
            }
        }
    }
}
