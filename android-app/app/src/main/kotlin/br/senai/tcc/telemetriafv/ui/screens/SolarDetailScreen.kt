package br.senai.tcc.telemetriafv.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBackIos
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.SolarPower
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.AmarokSceneLogic
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.data.VehicleSettings
import br.senai.tcc.telemetriafv.ui.AppUiState
import br.senai.tcc.telemetriafv.ui.components.SolarPanels3DHero
import br.senai.tcc.telemetriafv.ui.components.SolaxCard
import br.senai.tcc.telemetriafv.ui.theme.DividerLight
import br.senai.tcc.telemetriafv.ui.theme.NavyPrimary
import br.senai.tcc.telemetriafv.ui.theme.OfflineBadgeBg
import br.senai.tcc.telemetriafv.ui.theme.OfflineBadgeText
import br.senai.tcc.telemetriafv.ui.theme.PageBackground
import br.senai.tcc.telemetriafv.ui.theme.SkyGradientMid
import br.senai.tcc.telemetriafv.ui.theme.SkyGradientTop
import br.senai.tcc.telemetriafv.ui.theme.SolaxTeal
import br.senai.tcc.telemetriafv.ui.theme.SolaxTealSoft
import br.senai.tcc.telemetriafv.ui.theme.TextMuted

/**
 * Tela "Solar" fiel à Imagem 2:
 * - Topo com botão voltar + título "Solar".
 * - Hero 3D dos painéis fotovoltaicos sobre malha solar + "Hora da última atualização".
 * - Card da instalação (Volkswagen Amarok - Prata + Capacidade fotovoltaica editável kWp).
 * - Card expansível da controladora Epever XTRA 2210N + tabela MPPT (Tensão V, Atual A, Poder W).
 */
@Composable
fun SolarDetailScreen(
    state: AppUiState,
    onBack: () -> Unit,
    onSaveSettings: (VehicleSettings) -> Unit,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val reading = state.activeReading
    val online = state.effectiveOnline
    val settings = state.repo.settings
    var controllerExpanded by remember { mutableStateOf(true) }
    var showEditKwpDialog by remember { mutableStateOf(false) }
    var kwpInput by remember(settings.solarKwp) { mutableStateOf(settings.solarKwp.toString()) }

    if (showEditKwpDialog) {
        AlertDialog(
            onDismissRequest = { showEditKwpDialog = false },
            title = { Text("Capacidade Fotovoltaica (kWp)", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    Text(
                        "Informe a potência nominal instalada no teto da Amarok (ex.: 0.20 kWp = 200 Wp):",
                        fontSize = 13.sp,
                        color = TextMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = kwpInput,
                        onValueChange = { kwpInput = it.replace(',', '.') },
                        label = { Text("Potência instalada (kWp)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val parsed = kwpInput.toDoubleOrNull()
                        if (parsed != null && parsed in 0.02..10.0) {
                            onSaveSettings(settings.copy(solarKwp = parsed))
                        }
                        showEditKwpDialog = false
                    }
                ) {
                    Text("Salvar", color = SolaxTeal, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditKwpDialog = false }) {
                    Text("Cancelar", color = TextMuted)
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SkyGradientTop, SkyGradientMid, PageBackground),
                    startY = 0f,
                    endY = 1100f
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(bottom = contentPadding.calculateBottomPadding() + 24.dp)
    ) {
        // Barra superior "< Solar" limpa sem círculo de fundo (fiel à Imagem 2)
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
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onBack() },
                contentAlignment = Alignment.CenterStart
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBackIos,
                    contentDescription = "Voltar",
                    tint = NavyPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Text(
                text = "Solar",
                fontSize = 19.sp,
                fontWeight = FontWeight.SemiBold,
                color = NavyPrimary,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        // Hero 3D dos módulos fotovoltaicos + horário da última leitura (Imagem 2)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
        ) {
            val attention = remember(online, reading?.controllerErrors) {
                AmarokSceneLogic.mapComponentAttention(online, reading?.controllerErrors.orEmpty())
            }
            SolarPanels3DHero(
                online = online,
                pvPowerWatts = reading?.pvPower?.toFloat() ?: 0f,
                installedSolarWatts = settings.installedSolarWatts.toFloat(),
                alertTone = attention.solarTone,
                modifier = Modifier.fillMaxSize()
            )
            Text(
                text = "Hora da última atualização: ${
                    if (online && reading != null) PtBrFormat.formatIsoTimestamp(reading.timestamp, reading.timestampEpoch)
                    else "Offline"
                }",
                fontSize = 12.sp,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1 — Dados da Usina Veicular (Imagem 2)
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xFFE6F0FA)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DirectionsCar,
                                contentDescription = null,
                                tint = NavyPrimary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.vehicleName.uppercase(),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = NavyPrimary
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (online) SolaxTealSoft else OfflineBadgeBg)
                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Link,
                                    contentDescription = null,
                                    tint = if (online) SolaxTeal else OfflineBadgeText,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (online) "Normal" else "Offline",
                                    fontSize = 12.sp,
                                    color = if (online) SolaxTeal else OfflineBadgeText,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    HorizontalDivider(color = DividerLight)
                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showEditKwpDialog = true },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.SolarPower,
                                contentDescription = null,
                                tint = NavyPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Capacidade fotovoltaica da usina",
                                fontSize = 13.sp,
                                color = NavyPrimary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${PtBrFormat.dec(settings.solarKwp, 2)} kWp",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = NavyPrimary
                            )
                            Spacer(Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Outlined.Edit,
                                contentDescription = "Editar kWp",
                                tint = NavyPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Card 2 — Controladora Epever XTRA 2210N + Tabela MPPT (idêntica à Imagem 2!)
            SolaxCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { controllerExpanded = !controllerExpanded },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFFF1F5F9)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Memory,
                                contentDescription = null,
                                tint = NavyPrimary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = "XTRA-2210N",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = NavyPrimary
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(11.dp))
                                        .background(if (online) SolaxTealSoft else OfflineBadgeBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Wifi,
                                        contentDescription = null,
                                        tint = if (online) SolaxTeal else OfflineBadgeText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = reading?.deviceId ?: "ESP32S3_EPEVER_01",
                                fontSize = 12.sp,
                                color = TextMuted
                            )
                        }
                        Icon(
                            imageVector = if (controllerExpanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "Expandir",
                            tint = TextMuted
                        )
                    }

                    AnimatedVisibility(visible = controllerExpanded) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.height(16.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showEditKwpDialog = true },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Capacidade total de FV(kWp)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = NavyPrimary
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "${PtBrFormat.intOrDash(settings.installedSolarWatts)} Wp",
                                        fontSize = 14.sp,
                                        color = TextMuted
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Outlined.Edit,
                                        contentDescription = null,
                                        tint = TextMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.height(18.dp))

                            // Cabeçalho da Tabela MPPT (exatamente como na Imagem 2: MPPT | Tensão(V) | Atual(A) | Poder(W))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                Text("MPPT", fontSize = 13.sp, color = NavyPrimary, modifier = Modifier.weight(1.15f))
                                Text("Tensão(V)", fontSize = 13.sp, color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                                Text("Atual(A)", fontSize = 13.sp, color = TextMuted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                                Text("Poder(W)", fontSize = 13.sp, color = TextMuted, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                            }

                            Spacer(Modifier.height(14.dp))

                            MpptTableRow(
                                name = "MPPT1 (Teto)",
                                voltage = if (online && reading != null) PtBrFormat.dec(reading.pvVoltage, 1) else "—",
                                current = if (online && reading != null) PtBrFormat.dec(reading.pvCurrent, 2) else "—",
                                power = if (online && reading != null) PtBrFormat.dec(reading.pvPower, 1) else "—"
                            )
                            Spacer(Modifier.height(14.dp))
                            MpptTableRow(
                                name = "Saída 12V",
                                voltage = if (online && reading != null) PtBrFormat.dec(reading.batteryVoltage, 2) else "—",
                                current = if (online && reading != null) PtBrFormat.dec(reading.batteryCurrent, 2) else "—",
                                power = if (online && reading != null) PtBrFormat.dec(reading.batteryPower, 1) else "—"
                            )
                            Spacer(Modifier.height(14.dp))
                            MpptTableRow(
                                name = "Pico Hoje",
                                voltage = "—",
                                current = "—",
                                power = if (online && reading != null) PtBrFormat.dec(reading.peakPvPower, 1) else "—"
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MpptTableRow(
    name: String,
    voltage: String,
    current: String,
    power: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = NavyPrimary,
            modifier = Modifier.weight(1.15f)
        )
        Text(
            text = voltage,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = NavyPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = current,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = NavyPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = power,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = NavyPrimary,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}
