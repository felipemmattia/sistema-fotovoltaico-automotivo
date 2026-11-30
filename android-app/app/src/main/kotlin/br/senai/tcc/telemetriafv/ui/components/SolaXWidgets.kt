package br.senai.tcc.telemetriafv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.ControllerAlert
import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.HistoryPoint
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.ui.BottomTab
import br.senai.tcc.telemetriafv.ui.theme.AlertErrorBg
import br.senai.tcc.telemetriafv.ui.theme.AlertErrorText
import br.senai.tcc.telemetriafv.ui.theme.AlertWarnBg
import br.senai.tcc.telemetriafv.ui.theme.AlertWarnText
import br.senai.tcc.telemetriafv.ui.theme.CardWhite
import br.senai.tcc.telemetriafv.ui.theme.DividerLight
import br.senai.tcc.telemetriafv.ui.theme.EnvCo2Bg
import br.senai.tcc.telemetriafv.ui.theme.EnvCoalBg
import br.senai.tcc.telemetriafv.ui.theme.EnvTreesBg
import br.senai.tcc.telemetriafv.ui.theme.NavyPrimary
import br.senai.tcc.telemetriafv.ui.theme.OfflineBadgeBg
import br.senai.tcc.telemetriafv.ui.theme.OfflineBadgeText
import br.senai.tcc.telemetriafv.ui.theme.SocPurpleLine
import br.senai.tcc.telemetriafv.ui.theme.SolarAmberLine
import br.senai.tcc.telemetriafv.ui.theme.SolarLimeLine
import br.senai.tcc.telemetriafv.ui.theme.SolaxTeal
import br.senai.tcc.telemetriafv.ui.theme.SolaxTealSoft
import br.senai.tcc.telemetriafv.ui.theme.SolaxTealTrack
import br.senai.tcc.telemetriafv.ui.theme.TextMuted
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Badge de status idêntico ao "Normal" da Imagem 1 (e reativo a Offline / Alarmes Modbus 0x3200–0x3202).
 */
@Composable
fun StatusPillBadge(
    online: Boolean,
    alerts: List<ControllerAlert>,
    isSimulator: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val topAlert = alerts.firstOrNull { it.severity == "error" } ?: alerts.firstOrNull()
    val (bg, fg, text) = when {
        !online -> Triple(OfflineBadgeBg, OfflineBadgeText, "Offline")
        topAlert != null && topAlert.severity == "error" -> Triple(AlertErrorBg, AlertErrorText, topAlert.label)
        topAlert != null -> Triple(AlertWarnBg, AlertWarnText, topAlert.label)
        isSimulator -> Triple(Color(0xFFE0F2FE), Color(0xFF0369A1), "Simulação")
        else -> Triple(CardWhite.copy(alpha = 0.92f), SolaxTeal, "Normal")
    }

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

/**
 * Cartão branco translúcido flutuante sobre a cena da Amarok (igual aos callouts "172 W Solar >" e "0 W Bateria > 99,0%").
 */
@Composable
fun FloatingSceneCallout(
    valueText: String,
    unitText: String,
    label: String,
    highlightPercent: String? = null,
    highlightColor: Color = SolaxTeal,
    attentionColor: Color? = null,
    showChevron: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val brush = Brush.horizontalGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.95f),
            Color.White.copy(alpha = 0.82f),
            Color.White.copy(alpha = 0.22f)
        )
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(brush)
            .then(
                if (attentionColor != null) {
                    Modifier.border(1.2.dp, attentionColor.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                } else Modifier
            )
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp)
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = attentionColor ?: NavyPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                ) {
                    append(valueText)
                }
                if (unitText.isNotBlank()) {
                    withStyle(SpanStyle(color = TextMuted, fontWeight = FontWeight.Normal, fontSize = 12.sp)) {
                        append(" $unitText")
                    }
                }
            }
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = attentionColor ?: TextMuted,
                fontSize = 12.sp,
                fontWeight = if (attentionColor != null) FontWeight.SemiBold else FontWeight.Normal
            )
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = label,
                    tint = attentionColor ?: TextMuted,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
        if (!highlightPercent.isNullOrBlank()) {
            Text(
                text = highlightPercent,
                color = attentionColor ?: highlightColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/**
 * Medidor em arco circular 245° verde-turquesa SolaX (idêntico às Imagens 1 e 3, e reativo à cor de atenção).
 */
@Composable
fun SocCircularArcGauge(
    online: Boolean,
    socPercent: Double?,
    subLabelKwh: String? = null,
    arcColor: Color = SolaxTeal,
    sizeDp: Dp = 112.dp
) {
    val targetSweep = if (online && socPercent != null && socPercent.isFinite()) {
        (socPercent.coerceIn(0.0, 100.0).toFloat() / 100f) * 245f
    } else 0f
    val animSweep by animateFloatAsState(targetValue = targetSweep, animationSpec = tween(700), label = "socArc")

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(sizeDp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                val stroke = 8.5.dp.toPx()
                drawArc(
                    color = SolaxTealTrack,
                    startAngle = 147.5f,
                    sweepAngle = 245f,
                    useCenter = false,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
                if (animSweep > 0.5f) {
                    drawArc(
                        color = arcColor,
                        startAngle = 147.5f,
                        sweepAngle = animSweep,
                        useCenter = false,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
            }
            Text(
                text = buildAnnotatedString {
                    val mainVal = if (online && socPercent != null) PtBrFormat.dec(socPercent, 1) else "—"
                    withStyle(SpanStyle(color = NavyPrimary, fontWeight = FontWeight.Bold, fontSize = 23.sp)) {
                        append(mainVal)
                    }
                    if (online && socPercent != null) {
                        withStyle(SpanStyle(color = NavyPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)) {
                            append("%")
                        }
                    }
                }
            )
        }
        if (!subLabelKwh.isNullOrBlank()) {
            Text(
                text = subLabelKwh,
                color = NavyPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * Cartão branco padrão SolaX com cantos arredondados suaves e sombra difusa leve.
 */
@Composable
fun SolaxCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(elevation = 3.dp, shape = RoundedCornerShape(20.dp), ambientColor = Color(0x140F1D30), spotColor = Color(0x180F1D30))
            .clip(RoundedCornerShape(20.dp))
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        color = CardWhite,
        shape = RoundedCornerShape(20.dp)
    ) {
        content()
    }
}

/**
 * Gráfico de energia multi-curva com duplo eixo W / % (fiel à Imagem 4 e Imagem 3).
 * Suporta toque/inspeção de pontos históricos reais!
 */
@Composable
fun SolaxEnergyChart(
    points: List<HistoryPoint>,
    singleBatteryMode: Boolean = false,
    heightDp: Dp = 215.dp
) {
    var selectedIdx by remember(points.size) { mutableIntStateOf(-1) }
    val timeFmt = remember {
        DateTimeFormatter.ofPattern("HH:mm").withZone(ZoneId.systemDefault())
    }

    val maxWattsRaw = remember(points) {
        val peak = points.maxOfOrNull { max(it.pvPower, it.batteryPower) } ?: 200.0
        when {
            peak <= 60.0 -> 100.0
            peak <= 220.0 -> 250.0
            peak <= 500.0 -> 500.0
            else -> ((peak / 250.0).toInt() + 1) * 250.0
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        if (selectedIdx in points.indices) {
            val pt = points[selectedIdx]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFFF1F6FB))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = timeFmt.format(Instant.ofEpochSecond(pt.timestampEpoch)),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = NavyPrimary
                )
                Text(
                    text = "FV: ${PtBrFormat.dec(pt.pvPower, 1)} W",
                    fontSize = 12.sp,
                    color = Color(0xFF4D7C0F),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Bat: ${PtBrFormat.dec(pt.batteryPower, 1)} W",
                    fontSize = 12.sp,
                    color = SolaxTeal,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "SOC: ${PtBrFormat.intOrDash(pt.batterySoc)}%",
                    fontSize = 12.sp,
                    color = SocPurpleLine,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(Modifier.height(6.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("W", fontSize = 11.sp, color = TextMuted)
            Text("%", fontSize = 11.sp, color = TextMuted)
        }
        Spacer(Modifier.height(4.dp))

        Row(modifier = Modifier.fillMaxWidth().height(heightDp), verticalAlignment = Alignment.CenterVertically) {
            // Eixo Y esquerdo (Potência W)
            Column(
                modifier = Modifier.height(heightDp).padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(PtBrFormat.intOrDash(maxWattsRaw), fontSize = 10.sp, color = TextMuted)
                Text(PtBrFormat.intOrDash(maxWattsRaw * 0.66), fontSize = 10.sp, color = TextMuted)
                Text(PtBrFormat.intOrDash(maxWattsRaw * 0.33), fontSize = 10.sp, color = TextMuted)
                Text("0", fontSize = 10.sp, color = TextMuted)
            }

            // Área de plotagem Canvas
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(heightDp)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.isNotEmpty() && size.width > 0) {
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(points.indices)
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    // 4 linhas horizontais tracejadas suaves
                    for (i in 0..3) {
                        val y = h * (i / 3f)
                        drawLine(
                            color = DividerLight,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.2f,
                            pathEffect = dash
                        )
                    }

                    if (points.size >= 2) {
                        fun xOf(idx: Int) = (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * w
                        fun yWatts(v: Double) = (h - ((v / maxWattsRaw).coerceIn(0.0, 1.0).toFloat() * (h * 0.92f))).coerceIn(2f, h - 2f)
                        fun ySoc(v: Double) = (h - ((v / 100.0).coerceIn(0.0, 1.0).toFloat() * (h * 0.92f))).coerceIn(2f, h - 2f)

                        if (singleBatteryMode) {
                            // Estilo Imagem 3 ("Análise energética" da Bateria: linha turquesa limpa + área suave)
                            val linePath = Path()
                            val fillPath = Path()
                            points.forEachIndexed { i, p ->
                                val x = xOf(i)
                                val y = yWatts(max(p.batteryPower, p.pvPower))
                                if (i == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, h)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            fillPath.lineTo(xOf(points.lastIndex), h)
                            fillPath.close()
                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(SolaxTeal.copy(alpha = 0.24f), Color.Transparent)
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = SolaxTeal,
                                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        } else {
                            // Estilo Imagem 4 ("Gráfico de energia": Solar verde-limão/âmbar + Bateria turquesa + SOC roxo)
                            val pvPath = Path()
                            val pvFill = Path()
                            val batPath = Path()
                            val socPath = Path()

                            points.forEachIndexed { i, p ->
                                val x = xOf(i)
                                val yPv = yWatts(p.pvPower)
                                val yBat = yWatts(p.batteryPower)
                                val yS = ySoc(p.batterySoc)
                                if (i == 0) {
                                    pvPath.moveTo(x, yPv)
                                    pvFill.moveTo(x, h)
                                    pvFill.lineTo(x, yPv)
                                    batPath.moveTo(x, yBat)
                                    socPath.moveTo(x, yS)
                                } else {
                                    pvPath.lineTo(x, yPv)
                                    pvFill.lineTo(x, yPv)
                                    batPath.lineTo(x, yBat)
                                    socPath.lineTo(x, yS)
                                }
                            }
                            pvFill.lineTo(xOf(points.lastIndex), h)
                            pvFill.close()

                            drawPath(
                                path = pvFill,
                                brush = Brush.verticalGradient(
                                    colors = listOf(SolarLimeLine.copy(alpha = 0.26f), SolarAmberLine.copy(alpha = 0.05f), Color.Transparent)
                                )
                            )
                            drawPath(
                                path = batPath,
                                color = SolaxTeal,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                path = socPath,
                                color = SocPurpleLine.copy(alpha = 0.85f),
                                style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                            drawPath(
                                path = pvPath,
                                brush = Brush.verticalGradient(listOf(SolarAmberLine, SolarLimeLine)),
                                style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }

                        if (selectedIdx in points.indices) {
                            val sx = xOf(selectedIdx)
                            drawLine(
                                color = NavyPrimary.copy(alpha = 0.35f),
                                start = Offset(sx, 0f),
                                end = Offset(sx, h),
                                strokeWidth = 1.4f
                            )
                        }
                    }
                }

                if (points.size < 2) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Coletando amostras históricas...",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Eixo Y direito (SOC %)
            Column(
                modifier = Modifier.height(heightDp).padding(start = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start
            ) {
                Text("100", fontSize = 10.sp, color = TextMuted)
                Text("75", fontSize = 10.sp, color = TextMuted)
                Text("50", fontSize = 10.sp, color = TextMuted)
                Text("0", fontSize = 10.sp, color = TextMuted)
            }
        }

        if (!singleBatteryMode) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
            ) {
                ChartLegendDot(color = SolarLimeLine, text = "Solar FV (W)")
                ChartLegendDot(color = SolaxTeal, text = "Carga Bateria (W)")
                ChartLegendDot(color = SocPurpleLine, text = "SOC (%)")
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(text = text, fontSize = 11.sp, color = TextMuted)
    }
}

/**
 * Card "Benefícios ambientais" idêntico à Imagem 5 (com os 3 mini-cards pastel e ilustrações na base).
 */
@Composable
fun EnvironmentalBenefitsCard(energyTotalKwh: Double) {
    var showInfoDialog by remember { mutableStateOf(false) }
    val impact = remember(energyTotalKwh) { EnergyAnalytics.computeEnvironmentalImpact(energyTotalKwh) }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            title = { Text("Cálculo de Benefícios Ambientais", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Calculado a partir da geração fotovoltaica acumulada real da Amarok (${PtBrFormat.dec(impact.totalKwhBasis, 2)} kWh):\n\n" +
                        "• CO₂ economizado: 0,785 kg por kWh solar gerado.\n" +
                        "• Plantio equivalente: ~15,85 árvores por tonelada de CO₂ evitada.\n" +
                        "• Carvão equivalente: 0,400 kg de carvão mineral padrão poupado por kWh."
                )
            },
            confirmButton = {
                TextButton(onClick = { showInfoDialog = false }) {
                    Text("Entendi", color = SolaxTeal, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    SolaxCard {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "Benefícios ambientais",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Informações ambientais",
                    tint = TextMuted,
                    modifier = Modifier
                        .size(19.dp)
                        .clip(CircleShape)
                        .clickable { showInfoDialog = true }
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 1. CO2 economizado
                EnvMiniCard(
                    bgColor = EnvCo2Bg,
                    value = PtBrFormat.dec(impact.co2Value, 2),
                    unit = impact.co2Unit,
                    label = "CO₂ econo\nmizado",
                    kind = 0,
                    modifier = Modifier.weight(1f)
                )
                // 2. Plantio Equivalente
                EnvMiniCard(
                    bgColor = EnvTreesBg,
                    value = PtBrFormat.dec(impact.treesCount, 1),
                    unit = "Árvores",
                    label = "Plantio\nEquivalente",
                    kind = 1,
                    modifier = Modifier.weight(1f)
                )
                // 3. Carvão Equivalente
                EnvMiniCard(
                    bgColor = EnvCoalBg,
                    value = PtBrFormat.dec(impact.coalValue, 2),
                    unit = impact.coalUnit,
                    label = "Carvão\nEquivalente",
                    kind = 2,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun EnvMiniCard(
    bgColor: Color,
    value: String,
    unit: String,
    label: String,
    kind: Int,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(148.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
    ) {
        // Ilustração delicada na base de cada mini-card (idêntica à Imagem 5)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (kind) {
                0 -> {
                    // Esferas brancas suaves de CO2
                    drawCircle(Color.White.copy(alpha = 0.85f), radius = w * 0.28f, center = Offset(w * 0.42f, h * 0.86f))
                    drawCircle(Color.White.copy(alpha = 0.92f), radius = w * 0.22f, center = Offset(w * 0.72f, h * 0.90f))
                }
                1 -> {
                    // Pinheiros verdes suaves
                    fun tree(cx: Float, baseY: Float, tw: Float, th: Float, col: Color) {
                        val p = Path().apply {
                            moveTo(cx, baseY - th)
                            lineTo(cx - tw * 0.5f, baseY)
                            lineTo(cx + tw * 0.5f, baseY)
                            close()
                        }
                        drawPath(p, col)
                    }
                    tree(w * 0.56f, h * 0.98f, w * 0.46f, h * 0.36f, Color(0xFFB7EBD0))
                    tree(w * 0.78f, h * 0.99f, w * 0.38f, h * 0.28f, Color(0xFFCEEFE0))
                }
                2 -> {
                    // Monte claro + guindaste minimalista dourado
                    val mound = Path().apply {
                        moveTo(w * 0.20f, h)
                        lineTo(w * 0.48f, h * 0.76f)
                        lineTo(w * 0.78f, h * 0.78f)
                        lineTo(w * 0.96f, h)
                        close()
                    }
                    drawPath(mound, Color.White.copy(alpha = 0.88f))
                    drawLine(Color(0xFFE7C294), Offset(w * 0.66f, h * 0.64f), Offset(w * 0.98f, h * 0.64f), strokeWidth = 4f)
                    drawLine(Color(0xFFE7C294), Offset(w * 0.76f, h * 0.58f), Offset(w * 0.76f, h * 0.72f), strokeWidth = 4f)
                }
            }
        }

        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = NavyPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)) {
                        append(value)
                    }
                    withStyle(SpanStyle(color = TextMuted, fontWeight = FontWeight.Normal, fontSize = 11.sp)) {
                        append(" $unit")
                    }
                },
                maxLines = 1
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                color = TextMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

/**
 * Barra de navegação inferior limpa de 4 abas (idêntica às Imagens 1 e 4, SEM o botão flutuante de IA!).
 */
@Composable
fun SolaxBottomNavigationBar(
    selectedTab: BottomTab,
    onSelectTab: (BottomTab) -> Unit
) {
    Surface(
        color = CardWhite,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp)
                .border(width = 0.6.dp, color = DividerLight),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            BottomTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Canvas(modifier = Modifier.size(23.dp)) {
                        val w = size.width
                        val h = size.height
                        val col = if (selected) NavyPrimary else TextMuted
                        val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                        when (tab) {
                            BottomTab.OVERVIEW -> {
                                // Ícone pentágono de casa/visão geral igual à Imagem 1
                                val p = Path().apply {
                                    moveTo(w * 0.5f, h * 0.10f)
                                    lineTo(w * 0.88f, h * 0.40f)
                                    lineTo(w * 0.88f, h * 0.88f)
                                    lineTo(w * 0.12f, h * 0.88f)
                                    lineTo(w * 0.12f, h * 0.40f)
                                    close()
                                }
                                if (selected) {
                                    drawPath(p, col)
                                    drawLine(Color.White, Offset(w * 0.36f, h * 0.70f), Offset(w * 0.64f, h * 0.70f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                                } else {
                                    drawPath(p, col, style = stroke)
                                }
                            }
                            BottomTab.DEVICE -> {
                                // Ícone de módulos empilhados (Dispositivo) igual à Imagem 1
                                drawRoundRect(col, Offset(w * 0.14f, h * 0.16f), Size(w * 0.72f, h * 0.30f), androidx.compose.ui.geometry.CornerRadius(5f, 5f), style = if (selected) Stroke(width = 2.3.dp.toPx()) else stroke)
                                drawRoundRect(col, Offset(w * 0.14f, h * 0.54f), Size(w * 0.72f, h * 0.30f), androidx.compose.ui.geometry.CornerRadius(5f, 5f), style = if (selected) Stroke(width = 2.3.dp.toPx()) else stroke)
                                drawCircle(col, radius = 2.2f, center = Offset(w * 0.30f, h * 0.31f))
                                drawCircle(col, radius = 2.2f, center = Offset(w * 0.30f, h * 0.69f))
                            }
                            BottomTab.INTELLIGENCE -> {
                                // Ícone hexagonal com nó central (Inteligência) igual à Imagem 1
                                val hex = Path().apply {
                                    moveTo(w * 0.5f, h * 0.10f)
                                    lineTo(w * 0.86f, h * 0.30f)
                                    lineTo(w * 0.86f, h * 0.70f)
                                    lineTo(w * 0.5f, h * 0.90f)
                                    lineTo(w * 0.14f, h * 0.70f)
                                    lineTo(w * 0.14f, h * 0.30f)
                                    close()
                                }
                                drawPath(hex, col, style = if (selected) Stroke(width = 2.3.dp.toPx(), join = StrokeJoin.Round) else stroke)
                                drawLine(col, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.5f, h * 0.28f), strokeWidth = 1.7.dp.toPx())
                                drawLine(col, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.32f, h * 0.62f), strokeWidth = 1.7.dp.toPx())
                                drawLine(col, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.68f, h * 0.62f), strokeWidth = 1.7.dp.toPx())
                            }
                            BottomTab.ACCOUNT -> {
                                // Ícone marcador/cartão de conta (canto direito) igual à Imagem 1
                                val b = Path().apply {
                                    moveTo(w * 0.22f, h * 0.14f)
                                    lineTo(w * 0.78f, h * 0.14f)
                                    lineTo(w * 0.78f, h * 0.88f)
                                    lineTo(w * 0.50f, h * 0.72f)
                                    lineTo(w * 0.22f, h * 0.88f)
                                    close()
                                }
                                drawPath(b, col, style = if (selected) Stroke(width = 2.3.dp.toPx(), join = StrokeJoin.Round) else stroke)
                                drawLine(col, Offset(w * 0.36f, h * 0.36f), Offset(w * 0.64f, h * 0.36f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                            }
                        }
                    }
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.title,
                        fontSize = 11.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) NavyPrimary else TextMuted
                    )
                }
            }
        }
    }
}

