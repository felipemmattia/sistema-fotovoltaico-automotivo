package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.components.EnvironmentalBenefitsCard
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.theme.LocalSolaxPalette
import java.util.Locale

@Composable
fun IntelligenceScreen(
    state: AppUiState,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val palette = LocalSolaxPalette.current
    val reading = state.activeReading
    val online = state.effectiveOnline
    val weather = state.activeWeather
    val settings = state.repo.settings

    val effPercent = EnergyAnalytics.mpptEfficiencyPercent(reading?.pvPower, reading?.batteryPower)
    val solarUtilization = if (online && reading != null) {
        ((reading.pvPower / settings.installedSolarWatts) * 100.0).coerceIn(0.0, 100.0)
    } else null

    val animProgress by animateFloatAsState(
        targetValue = if (online && reading != null) (reading.batterySoc.toFloat() / 100f).coerceIn(0f, 1f) else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
        label = "intelSocProgress"
    )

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
            Text("Inteligência Energética", fontSize = 21.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Análise preditiva de recarga, clima local, MPPT e proteção de partida",
                fontSize = 13.sp,
                color = palette.textMuted
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(42.dp).clip(CircleShape).background(palette.tealSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Schedule, contentDescription = null, tint = palette.teal, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Estimativa para Carga Total (100%)", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text(
                                text = EnergyAnalytics.estimatedFullChargeText(reading, settings),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.teal
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    LinearProgressIndicator(
                        progress = { animProgress },
                        color = palette.teal,
                        trackColor = palette.tealTrack,
                        modifier = Modifier.fillMaxWidth().height(9.dp).clip(RoundedCornerShape(5.dp))
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "SOC atual: ${if (online && reading != null) "${PtBrFormat.dec(reading.batterySoc, 0)}%" else "—"}",
                            fontSize = 12.sp,
                            color = palette.textMuted
                        )
                        Text(
                            text = "Capacidade total: ${PtBrFormat.dec(settings.totalBatteryKwh, 2)} kWh (${settings.batteryCapacityAh.toInt()}Ah)",
                            fontSize = 12.sp,
                            color = palette.textMuted
                        )
                    }
                }
            }

            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(42.dp).clip(CircleShape).background(palette.infoSoftBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.AutoGraph, contentDescription = null, tint = palette.cableBlue, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Desempenho Solar, Clima & MPPT", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text("Balanço instantâneo entre teto solar, clima e bateria", fontSize = 12.sp, color = palette.textMuted)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = palette.divider)
                    Spacer(Modifier.height(10.dp))

                    IntelMetricRow(
                        label = "Clima Local (${weather.shortLocationLabel})",
                        value = "${PtBrFormat.intOrDash(weather.temperatureC)}°C · ${weather.condition.displayLabel(weather.isDay)}"
                    )
                    IntelMetricRow(
                        label = "Aproveitamento do Painel (${settings.installedSolarWatts.toInt()} Wp)",
                        value = if (solarUtilization != null) "${PtBrFormat.dec(solarUtilization, 1)} %" else "—"
                    )
                    IntelMetricRow(
                        label = "Eficiência Instantânea MPPT (η)",
                        value = if (effPercent != null) "${PtBrFormat.dec(effPercent, 1)} %" else "Em espera"
                    )
                    IntelMetricRow(
                        label = "Compensação Térmica NTC (-3 mV/°C/2V)",
                        value = if (online && reading != null) {
                            val deltaMv = (reading.externalTemp - 25.0) * -3.0 * (settings.systemVoltage / 2.0)
                            "%+.0f mV (${PtBrFormat.dec(reading.externalTemp, 1)} °C)".format(Locale.US, deltaMv)
                        } else "—"
                    )
                }
            }

            val scale = if (settings.systemVoltage == 24) 2.0 else 1.0
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier.size(42.dp).clip(CircleShape).background(palette.envTreesBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.Shield, contentDescription = null, tint = palette.teal, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Proteção da Bateria da Amarok", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                            Text("Patamares programados via Modbus (0x9000–0x900E)", fontSize = 12.sp, color = palette.textMuted)
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    HorizontalDivider(color = palette.divider)
                    Spacer(Modifier.height(10.dp))

                    IntelMetricRow("Absorção (Boost · 0x9007)", "${PtBrFormat.dec(14.40 * scale, 2)} V")
                    IntelMetricRow("Flutuação Segura (Float · 0x9008)", "${PtBrFormat.dec(13.60 * scale, 2)} V")
                    IntelMetricRow("Reconexão Automática Load (LVR · 0x900A)", "${PtBrFormat.dec(12.20 * scale, 2)} V")
                    IntelMetricRow("Alerta de Subtensão (UVW · 0x900C)", "${PtBrFormat.dec(11.80 * scale, 2)} V")
                    IntelMetricRow("Corte Protetor de Partida (LVD · 0x900D)", "${PtBrFormat.dec(11.10 * scale, 2)} V")
                }
            }

            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.WbSunny, contentDescription = null, tint = palette.teal, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Diagnóstico Operacional Automático", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary)
                    }
                    Spacer(Modifier.height(10.dp))

                    val advice = when {
                        !online || reading == null ->
                            "O veículo está fora de comunicação no momento. Clima local atual em ${weather.shortLocationLabel}: ${weather.condition.displayLabel(weather.isDay)} (${PtBrFormat.intOrDash(weather.temperatureC)}°C). Assim que o ESP32-S3 conectar ao Wi-Fi, as leituras retornarão."
                        reading.pvVoltage >= 11.5 && reading.pvPower < 1.0 ->
                            "Tensão solar detectada (${PtBrFormat.dec(reading.pvVoltage, 1)} V) com corrente zero: veículo em área coberta/sombra ou céu encoberto (${weather.cloudCoverPercent}% nuvens). Posicione ao sol direto para iniciar o estágio Boost."
                        reading.batteryVoltage < 12.0 * scale ->
                            "Atenção: tensão da bateria abaixo de ${PtBrFormat.dec(12.0 * scale, 1)} V. Evite cargas auxiliares prolongadas com o motor desligado até recuperar acima de ${PtBrFormat.dec(12.6 * scale, 1)} V."
                        reading.pvPower >= 15.0 ->
                            "Geração solar ativa (${PtBrFormat.dec(reading.pvPower, 1)} W)! A controladora está recarregando a bateria da Amarok pelos cabos duplos e preservando a reserva de partida."
                        else ->
                            "Sistema estabilizado e protegido. Saída Load ativa mantendo a telemetria ESP32-S3 em monitoramento contínuo."
                    }

                    Text(text = advice, fontSize = 13.sp, lineHeight = 19.sp, color = palette.textPrimary)
                }
            }

            EnvironmentalBenefitsCard(
                energyTotalKwh = reading?.energyTotal ?: state.repo.latest?.energyTotal ?: 0.0
            )
        }
    }
}

@Composable
private fun IntelMetricRow(label: String, value: String) {
    val palette = LocalSolaxPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = palette.textMuted, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = palette.textPrimary, textAlign = TextAlign.End)
    }
}
