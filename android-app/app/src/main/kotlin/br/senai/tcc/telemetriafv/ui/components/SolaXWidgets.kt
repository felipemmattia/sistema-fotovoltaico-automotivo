package br.senai.tcc.telemetriafv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import br.senai.tcc.telemetriafv.data.ControllerAlert
import br.senai.tcc.telemetriafv.data.EnergyAnalytics
import br.senai.tcc.telemetriafv.data.HistoryPoint
import br.senai.tcc.telemetriafv.data.LocalWeather
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.data.WeatherCondition
import br.senai.tcc.telemetriafv.ui.BottomTab
import br.senai.tcc.telemetriafv.ui.theme.LocalSolaxPalette
import br.senai.tcc.telemetriafv.ui.theme.SolarAmberLine
import br.senai.tcc.telemetriafv.ui.theme.SolarLimeLine
import br.senai.tcc.telemetriafv.ui.theme.SolaxTeal
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Modificador de micro-interação física (mola elástica ao toque) para botões, pílulas, cards e abas.
 */
fun Modifier.pressableScale(
    pressedScale: Float = 0.95f,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed && enabled) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pressScale"
    )
    this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

/**
 * Botão circular animado para alternar Tema Claro / Tema Escuro diretamente no cabeçalho.
 */
@Composable
fun AnimatedThemeToggleButton(
    isDark: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSolaxPalette.current
    val iconRotation by animateFloatAsState(
        targetValue = if (isDark) 180f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow),
        label = "themeIconRotation"
    )
    val bgCol by animateColorAsState(
        targetValue = if (isDark) Color(0xFF1B2B42) else Color.White.copy(alpha = 0.72f),
        animationSpec = tween(260),
        label = "themeBtnBg"
    )
    val tintCol by animateColorAsState(
        targetValue = if (isDark) Color(0xFFFBBF24) else palette.textPrimary,
        animationSpec = tween(260),
        label = "themeBtnTint"
    )

    Box(
        modifier = modifier
            .size(31.dp)
            .clip(CircleShape)
            .background(bgCol)
            .border(1.3.dp, palette.borderSubtle, CircleShape)
            .pressableScale(pressedScale = 0.88f, onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = if (isDark) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
            contentDescription = if (isDark) "Alternar para tema claro" else "Alternar para tema escuro",
            tint = tintCol,
            modifier = Modifier
                .size(18.dp)
                .rotate(iconRotation)
        )
    }
}

/**
 * Botão circular com giro suave de 360° ao sincronizar/atualizar telemetria.
 */
@Composable
fun AnimatedSpinIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 34.dp
) {
    val palette = LocalSolaxPalette.current
    val scope = rememberCoroutineScope()
    val rotation = remember { Animatable(0f) }

    Box(
        modifier = modifier
            .size(sizeDp)
            .clip(CircleShape)
            .background(palette.cardSurface.copy(alpha = if (palette.isDark) 0.78f else 0.62f))
            .border(1.2.dp, palette.borderSubtle, CircleShape)
            .pressableScale(pressedScale = 0.90f) {
                scope.launch {
                    rotation.animateTo(
                        targetValue = rotation.value + 360f,
                        animationSpec = tween(620, easing = FastOutSlowInEasing)
                    )
                }
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = palette.textMuted,
            modifier = Modifier
                .size(19.dp)
                .rotate(rotation.value)
        )
    }
}

/**
 * Badge de status idêntico ao "Normal" da referência (e reativo a Offline / Alarmes Modbus 0x3200–0x3202).
 */
@Composable
fun StatusPillBadge(
    online: Boolean,
    alerts: List<ControllerAlert>,
    isSimulator: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val palette = LocalSolaxPalette.current
    val topAlert = alerts.firstOrNull { it.severity == "error" } ?: alerts.firstOrNull()
    val (targetBg, targetFg, text) = when {
        !online -> Triple(palette.offlineBadgeBg, palette.offlineBadgeText, "Offline")
        topAlert != null && topAlert.severity == "error" -> Triple(palette.alertErrorBg, palette.alertErrorText, topAlert.label)
        topAlert != null -> Triple(palette.alertWarnBg, palette.alertWarnText, topAlert.label)
        isSimulator -> Triple(palette.simBadgeBg, palette.simBadgeText, "Simulação")
        else -> Triple(palette.cardSurface.copy(alpha = 0.92f), palette.teal, "Normal")
    }
    val bg by animateColorAsState(targetBg, tween(250), label = "pillBg")
    val fg by animateColorAsState(targetFg, tween(250), label = "pillFg")

    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .then(if (palette.isDark) Modifier.border(0.8.dp, palette.divider, RoundedCornerShape(6.dp)) else Modifier)
            .then(if (onClick != null) Modifier.pressableScale(pressedScale = 0.94f, onClick = onClick) else Modifier)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        AnimatedContent(
            targetState = text,
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(160)) },
            label = "pillText"
        ) { labelText ->
            Text(
                text = labelText,
                color = fg,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

/**
 * Cartão translúcido flutuante sobre a cena da Amarok ("172 W Solar >" e "0 W Bateria > 99,0%").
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
    val palette = LocalSolaxPalette.current
    val brush = Brush.horizontalGradient(
        colors = listOf(
            palette.calloutGradientStart,
            palette.calloutGradientMid,
            palette.calloutGradientEnd
        )
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(brush)
            .then(
                if (attentionColor != null) {
                    Modifier.border(1.2.dp, attentionColor.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                } else if (palette.isDark) {
                    Modifier.border(0.8.dp, palette.weatherPillBorder.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                } else Modifier
            )
            .then(if (onClick != null) Modifier.pressableScale(pressedScale = 0.95f, onClick = onClick) else Modifier)
            .padding(start = 10.dp, end = 14.dp, top = 7.dp, bottom = 7.dp)
    ) {
        Text(
            text = buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = attentionColor ?: palette.textPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )
                ) {
                    append(valueText)
                }
                if (unitText.isNotBlank()) {
                    withStyle(SpanStyle(color = palette.textMuted, fontWeight = FontWeight.Normal, fontSize = 12.sp)) {
                        append(" $unitText")
                    }
                }
            }
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                color = attentionColor ?: palette.textMuted,
                fontSize = 12.sp,
                fontWeight = if (attentionColor != null) FontWeight.SemiBold else FontWeight.Normal
            )
            if (showChevron) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = label,
                    tint = attentionColor ?: palette.textMuted,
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
 * Pílula flutuante do Clima Local no canto inferior direito (perto da Amarok),
 * exibindo ícone vetorial animado, temperatura, condição climática e cidade.
 */
@Composable
fun LocalWeatherCornerBadge(
    weather: LocalWeather,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSolaxPalette.current
    val infinite = rememberInfiniteTransition(label = "weatherBadgeAnim")
    val animPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "weatherIconPhase"
    )

    val isStormyBadge = weather.condition == WeatherCondition.THUNDERSTORM ||
        weather.condition == WeatherCondition.HEAVY_RAIN ||
        weather.condition == WeatherCondition.RAIN
    val pillBg by animateColorAsState(
        targetValue = when {
            palette.isDark -> palette.weatherPillBg
            isStormyBadge -> Color(0xEE1E293B)
            else -> palette.weatherPillBg
        },
        animationSpec = tween(320),
        label = "weatherPillBg"
    )
    val primaryTextCol = if (!palette.isDark && isStormyBadge) Color(0xFFF8FAFC) else palette.textPrimary
    val secondaryTextCol = if (!palette.isDark && isStormyBadge) Color(0xFFCBD5E1) else palette.textMuted
    val borderCol = if (!palette.isDark && isStormyBadge) Color(0x6694A3B8) else palette.weatherPillBorder

    Row(
        modifier = modifier
            .shadow(elevation = 4.dp, shape = RoundedCornerShape(14.dp), ambientColor = Color(0x22000000), spotColor = Color(0x28000000))
            .clip(RoundedCornerShape(14.dp))
            .background(pillBg)
            .border(1.dp, borderCol, RoundedCornerShape(14.dp))
            .pressableScale(pressedScale = 0.94f, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        WeatherConditionCanvasIcon(
            condition = weather.condition,
            isDay = weather.isDay,
            phase = animPhase,
            modifier = Modifier.size(26.dp)
        )
        Spacer(Modifier.width(7.dp))
        Column {
            Text(
                text = "${PtBrFormat.intOrDash(weather.temperatureC)}°C · ${weather.condition.displayLabel(weather.isDay)}",
                color = primaryTextCol,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.LocationOn,
                    contentDescription = null,
                    tint = secondaryTextCol,
                    modifier = Modifier.size(11.dp)
                )
                Spacer(Modifier.width(2.dp))
                Text(
                    text = "${weather.shortLocationLabel} · ${weather.cloudCoverPercent}% nuvens",
                    color = secondaryTextCol,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun WeatherConditionCanvasIcon(
    condition: WeatherCondition,
    isDay: Boolean,
    phase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f
        val cy = h * 0.5f

        fun drawMiniCloud(offsetX: Float, offsetY: Float, scaleMul: Float, col: Color) {
            val r = w * 0.22f * scaleMul
            drawCircle(col, radius = r * 0.85f, center = Offset(offsetX - r * 0.68f, offsetY + r * 0.14f))
            drawCircle(col, radius = r * 1.05f, center = Offset(offsetX - r * 0.08f, offsetY - r * 0.12f))
            drawCircle(col, radius = r * 0.82f, center = Offset(offsetX + r * 0.62f, offsetY + r * 0.16f))
            drawRoundRect(
                color = col,
                topLeft = Offset(offsetX - r * 1.35f, offsetY + r * 0.02f),
                size = Size(r * 2.65f, r * 0.88f),
                cornerRadius = CornerRadius(r * 0.44f, r * 0.44f)
            )
        }

        when (condition) {
            WeatherCondition.CLEAR -> {
                if (isDay) {
                    val sunR = w * 0.24f
                    drawCircle(Color(0xFFF59E0B), radius = sunR, center = Offset(cx, cy))
                    for (i in 0 until 8) {
                        val ang = phase * 0.5f + i * (PI.toFloat() / 4f)
                        val r0 = sunR * 1.32f
                        val r1 = sunR * 1.72f
                        drawLine(
                            color = Color(0xFFFBBF24),
                            start = Offset(cx + cos(ang) * r0, cy + sin(ang) * r0),
                            end = Offset(cx + cos(ang) * r1, cy + sin(ang) * r1),
                            strokeWidth = 1.8.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }
                } else {
                    drawCircle(Color(0xFFFDE68A), radius = w * 0.28f, center = Offset(cx, cy))
                    drawCircle(Color(0xFF1E293B), radius = w * 0.24f, center = Offset(cx + w * 0.11f, cy - h * 0.08f))
                }
            }
            WeatherCondition.MOSTLY_CLEAR, WeatherCondition.PARTLY_CLOUDY -> {
                if (isDay) {
                    drawCircle(Color(0xFFFBBF24), radius = w * 0.20f, center = Offset(w * 0.36f, h * 0.36f))
                } else {
                    drawCircle(Color(0xFFFDE68A), radius = w * 0.17f, center = Offset(w * 0.36f, h * 0.36f))
                }
                val cldCol = if (condition == WeatherCondition.PARTLY_CLOUDY) Color(0xFF94A3B8) else Color(0xFFCBD5E1)
                drawMiniCloud(w * 0.56f, h * 0.56f, 0.92f, cldCol)
            }
            WeatherCondition.OVERCAST -> {
                drawMiniCloud(w * 0.44f, h * 0.42f, 0.82f, Color(0xFF64748B))
                drawMiniCloud(w * 0.54f, h * 0.55f, 0.96f, Color(0xFF94A3B8))
            }
            WeatherCondition.FOG -> {
                drawMiniCloud(w * 0.50f, h * 0.40f, 0.85f, Color(0xFF94A3B8))
                for (row in 0..1) {
                    val yy = h * (0.72f + row * 0.14f)
                    val dx = sin(phase + row * 1.4f) * (w * 0.06f)
                    drawLine(
                        color = Color(0xFFCBD5E1),
                        start = Offset(w * 0.18f + dx, yy),
                        end = Offset(w * 0.82f + dx, yy),
                        strokeWidth = 2.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            WeatherCondition.DRIZZLE, WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN -> {
                drawMiniCloud(w * 0.52f, h * 0.38f, 0.92f, Color(0xFF64748B))
                val dropCount = if (condition == WeatherCondition.DRIZZLE) 2 else 3
                for (i in 0 until dropCount) {
                    val frac = ((phase / (2f * PI.toFloat())) + i * 0.33f) % 1f
                    val x0 = w * (0.30f + i * 0.20f) - frac * (w * 0.06f)
                    val y0 = h * 0.60f + frac * (h * 0.22f)
                    drawLine(
                        color = Color(0xFF38BDF8),
                        start = Offset(x0, y0),
                        end = Offset(x0 - w * 0.05f, y0 + h * 0.14f),
                        strokeWidth = 1.9.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
            WeatherCondition.THUNDERSTORM -> {
                drawMiniCloud(w * 0.50f, h * 0.36f, 0.92f, Color(0xFF475569))
                val bolt = Path().apply {
                    moveTo(w * 0.54f, h * 0.50f)
                    lineTo(w * 0.40f, h * 0.72f)
                    lineTo(w * 0.52f, h * 0.72f)
                    lineTo(w * 0.44f, h * 0.94f)
                    lineTo(w * 0.64f, h * 0.67f)
                    lineTo(w * 0.52f, h * 0.67f)
                    close()
                }
                drawPath(bolt, Color(0xFFFACC15))
            }
            WeatherCondition.SNOW -> {
                drawMiniCloud(w * 0.50f, h * 0.38f, 0.90f, Color(0xFF94A3B8))
                drawCircle(Color(0xFFE0F2FE), radius = 2.2.dp.toPx(), center = Offset(w * 0.35f, h * 0.76f))
                drawCircle(Color(0xFFE0F2FE), radius = 2.2.dp.toPx(), center = Offset(w * 0.62f, h * 0.80f))
            }
        }
    }
}

/**
 * Diálogo detalhado de Clima Local + troca rápida opcional de cidade.
 */
@Composable
fun LocalWeatherDetailDialog(
    weather: LocalWeather,
    customCity: String,
    onSaveCustomCity: (String) -> Unit,
    onRefreshWeather: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSolaxPalette.current
    var cityInput by remember(customCity) { mutableStateOf(customCity) }
    val isDefaultAraraquara = customCity.isBlank() || customCity.trim().equals("Araraquara, SP", ignoreCase = true) ||
        customCity.trim().equals("Araraquara", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.cardSurface,
        titleContentColor = palette.textPrimary,
        textContentColor = palette.textPrimary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Clima no Local do Veículo", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(
                        text = weather.shortLocationLabel,
                        fontSize = 12.sp,
                        color = palette.teal,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Atualizar clima",
                    tint = palette.teal,
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .pressableScale(onClick = onRefreshWeather)
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "${PtBrFormat.dec(weather.temperatureC, 1)} °C · ${weather.condition.displayLabel(weather.isDay)}",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = palette.textPrimary
                )
                Text(
                    text = "Cobertura de nuvens: ${weather.cloudCoverPercent}% · Umidade: ${weather.humidityPercent}%\n" +
                        "Precipitação: ${PtBrFormat.dec(weather.precipitationMm, 1)} mm · Vento: ${PtBrFormat.dec(weather.windSpeedKmh, 1)} km/h",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = palette.textMuted
                )
                Spacer(Modifier.height(4.dp))
                OutlinedTextField(
                    value = cityInput,
                    onValueChange = { cityInput = it },
                    label = { Text("Cidade onde o veículo está") },
                    placeholder = { Text("Ex.: Araraquara, SP") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSaveCustomCity(cityInput)
                    onDismiss()
                }
            ) {
                Text("Salvar cidade", color = palette.teal, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            if (!isDefaultAraraquara) {
                TextButton(
                    onClick = {
                        onSaveCustomCity("Araraquara, SP")
                        onDismiss()
                    }
                ) {
                    Text("Padrão (Araraquara)", color = palette.textMuted)
                }
            } else {
                TextButton(onClick = onDismiss) {
                    Text("Fechar", color = palette.textMuted)
                }
            }
        }
    )
}

/**
 * Medidor em arco circular 245° verde-turquesa SolaX (com animação elástica suave e suporte a Dark Theme).
 */
@Composable
fun SocCircularArcGauge(
    online: Boolean,
    socPercent: Double?,
    subLabelKwh: String? = null,
    arcColor: Color = SolaxTeal,
    sizeDp: Dp = 112.dp
) {
    val palette = LocalSolaxPalette.current
    val targetSweep = if (online && socPercent != null && socPercent.isFinite()) {
        (socPercent.coerceIn(0.0, 100.0).toFloat() / 100f) * 245f
    } else 0f
    val animSweep by animateFloatAsState(
        targetValue = targetSweep,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessLow),
        label = "socArc"
    )
    val trackCol = palette.tealTrack

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(modifier = Modifier.size(sizeDp), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                val stroke = 8.5.dp.toPx()
                drawArc(
                    color = trackCol,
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
                    withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 23.sp)) {
                        append(mainVal)
                    }
                    if (online && socPercent != null) {
                        withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)) {
                            append("%")
                        }
                    }
                }
            )
        }
        if (!subLabelKwh.isNullOrBlank()) {
            Text(
                text = subLabelKwh,
                color = palette.textPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/**
 * Cartão SolaX adaptável a Tema Claro / Tema Escuro com micro-interação elástica quando clicável.
 */
@Composable
fun SolaxCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val palette = LocalSolaxPalette.current
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (palette.isDark) 6.dp else 3.dp,
                shape = shape,
                ambientColor = if (palette.isDark) Color(0x40000000) else Color(0x140F1D30),
                spotColor = if (palette.isDark) Color(0x55000000) else Color(0x180F1D30)
            )
            .clip(shape)
            .then(
                if (palette.isDark) Modifier.border(1.dp, palette.divider.copy(alpha = 0.85f), shape)
                else Modifier
            )
            .then(if (onClick != null) Modifier.pressableScale(pressedScale = 0.98f, onClick = onClick) else Modifier),
        color = palette.cardSurface,
        shape = shape
    ) {
        content()
    }
}

/**
 * Gráfico de energia multi-curva com animação progressiva de entrada, inspeção por toque/arrasto
 * e suporte integral a Tema Escuro.
 */
@Composable
fun SolaxEnergyChart(
    points: List<HistoryPoint>,
    singleBatteryMode: Boolean = false,
    heightDp: Dp = 215.dp
) {
    val palette = LocalSolaxPalette.current
    val animHeight by animateDpAsState(
        targetValue = heightDp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow),
        label = "chartHeight"
    )
    var selectedIdx by remember(points.size) { mutableIntStateOf(-1) }
    val reveal = remember { Animatable(0f) }

    LaunchedEffect(points.size, singleBatteryMode) {
        reveal.snapTo(0.08f)
        reveal.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing)
        )
    }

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

    val selectedFraction by animateFloatAsState(
        targetValue = if (selectedIdx in points.indices && points.size > 1) {
            selectedIdx.toFloat() / (points.size - 1).toFloat()
        } else -1f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "scrubberX"
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        AnimatedVisibility(
            visible = selectedIdx in points.indices,
            enter = expandVertically(tween(200)) + fadeIn(tween(200)),
            exit = shrinkVertically(tween(160)) + fadeOut(tween(160))
        ) {
            val safeIdx = selectedIdx.coerceIn(0, (points.size - 1).coerceAtLeast(0))
            val pt = points.getOrNull(safeIdx)
            if (pt != null) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.cardElevatedFill)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = timeFmt.format(Instant.ofEpochSecond(pt.timestampEpoch)),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "FV: ${PtBrFormat.dec(pt.pvPower, 1)} W",
                            fontSize = 12.sp,
                            color = if (palette.isDark) SolarLimeLine else Color(0xFF4D7C0F),
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Bat: ${PtBrFormat.dec(pt.batteryPower, 1)} W",
                            fontSize = 12.sp,
                            color = palette.teal,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "SOC: ${PtBrFormat.intOrDash(pt.batterySoc)}%",
                            fontSize = 12.sp,
                            color = palette.socPurple,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("W", fontSize = 11.sp, color = palette.textMuted)
            Text("%", fontSize = 11.sp, color = palette.textMuted)
        }
        Spacer(Modifier.height(4.dp))

        Row(modifier = Modifier.fillMaxWidth().height(animHeight), verticalAlignment = Alignment.CenterVertically) {
            Column(
                modifier = Modifier.height(animHeight).padding(end = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text(PtBrFormat.intOrDash(maxWattsRaw), fontSize = 10.sp, color = palette.textMuted)
                Text(PtBrFormat.intOrDash(maxWattsRaw * 0.66), fontSize = 10.sp, color = palette.textMuted)
                Text(PtBrFormat.intOrDash(maxWattsRaw * 0.33), fontSize = 10.sp, color = palette.textMuted)
                Text("0", fontSize = 10.sp, color = palette.textMuted)
            }

            val gridLineCol = palette.divider
            val tealCol = palette.teal
            val socCol = palette.socPurple
            val scrubCol = palette.textPrimary.copy(alpha = 0.42f)
            val dotCoreBg = palette.cardSurface

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(animHeight)
                    .pointerInput(points) {
                        detectTapGestures { offset ->
                            if (points.isNotEmpty() && size.width > 0) {
                                val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(points.indices)
                            }
                        }
                    }
                    .pointerInput(points) {
                        detectHorizontalDragGestures { change, _ ->
                            if (points.isNotEmpty() && size.width > 0) {
                                change.consume()
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                selectedIdx = (frac * (points.size - 1)).roundToInt().coerceIn(points.indices)
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                    for (i in 0..3) {
                        val y = h * (i / 3f)
                        drawLine(
                            color = gridLineCol,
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

                        clipRect(left = 0f, top = 0f, right = w * reveal.value.coerceIn(0f, 1f), bottom = h) {
                            if (singleBatteryMode) {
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
                                        colors = listOf(tealCol.copy(alpha = 0.28f), Color.Transparent)
                                    )
                                )
                                drawPath(
                                    path = linePath,
                                    color = tealCol,
                                    style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            } else {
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
                                    color = tealCol,
                                    style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                                drawPath(
                                    path = socPath,
                                    color = socCol.copy(alpha = 0.88f),
                                    style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                                drawPath(
                                    path = pvPath,
                                    brush = Brush.verticalGradient(listOf(SolarAmberLine, SolarLimeLine)),
                                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }

                        if (selectedIdx in points.indices && selectedFraction >= 0f) {
                            val sx = (selectedFraction * w).coerceIn(0f, w)
                            val selPt = points[selectedIdx]
                            drawLine(
                                color = scrubCol,
                                start = Offset(sx, 0f),
                                end = Offset(sx, h),
                                strokeWidth = 1.5f
                            )
                            val markerR = 4.5.dp.toPx()
                            if (singleBatteryMode) {
                                val py = yWatts(max(selPt.batteryPower, selPt.pvPower))
                                drawCircle(tealCol, radius = markerR, center = Offset(sx, py))
                                drawCircle(dotCoreBg, radius = markerR * 0.48f, center = Offset(sx, py))
                            } else {
                                val yPv = yWatts(selPt.pvPower)
                                val yBat = yWatts(selPt.batteryPower)
                                val yS = ySoc(selPt.batterySoc)
                                drawCircle(SolarLimeLine, radius = markerR, center = Offset(sx, yPv))
                                drawCircle(dotCoreBg, radius = markerR * 0.45f, center = Offset(sx, yPv))
                                drawCircle(tealCol, radius = markerR, center = Offset(sx, yBat))
                                drawCircle(dotCoreBg, radius = markerR * 0.45f, center = Offset(sx, yBat))
                                drawCircle(socCol, radius = markerR * 0.9f, center = Offset(sx, yS))
                            }
                        }
                    }
                }

                if (points.size < 2) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = "Coletando amostras históricas...",
                            color = palette.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Column(
                modifier = Modifier.height(animHeight).padding(start = 6.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start
            ) {
                Text("100", fontSize = 10.sp, color = palette.textMuted)
                Text("75", fontSize = 10.sp, color = palette.textMuted)
                Text("50", fontSize = 10.sp, color = palette.textMuted)
                Text("0", fontSize = 10.sp, color = palette.textMuted)
            }
        }

        if (!singleBatteryMode) {
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)
            ) {
                ChartLegendDot(color = SolarLimeLine, text = "Solar FV (W)")
                ChartLegendDot(color = palette.teal, text = "Carga Bateria (W)")
                ChartLegendDot(color = palette.socPurple, text = "SOC (%)")
            }
        }
    }
}

@Composable
private fun ChartLegendDot(color: Color, text: String) {
    val palette = LocalSolaxPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(5.dp))
        Text(text = text, fontSize = 11.sp, color = palette.textMuted)
    }
}

/**
 * Card "Benefícios ambientais" adaptável a Tema Claro / Tema Escuro.
 */
@Composable
fun EnvironmentalBenefitsCard(energyTotalKwh: Double) {
    val palette = LocalSolaxPalette.current
    var showInfoDialog by remember { mutableStateOf(false) }
    val impact = remember(energyTotalKwh) { EnergyAnalytics.computeEnvironmentalImpact(energyTotalKwh) }

    if (showInfoDialog) {
        AlertDialog(
            onDismissRequest = { showInfoDialog = false },
            containerColor = palette.cardSurface,
            titleContentColor = palette.textPrimary,
            textContentColor = palette.textSecondary,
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
                    Text("Entendi", color = palette.teal, fontWeight = FontWeight.Bold)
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
                    color = palette.textPrimary
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Informações ambientais",
                    tint = palette.textMuted,
                    modifier = Modifier
                        .size(19.dp)
                        .clip(CircleShape)
                        .pressableScale(pressedScale = 0.88f) { showInfoDialog = true }
                )
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                EnvMiniCard(
                    bgColor = palette.envCo2Bg,
                    value = PtBrFormat.dec(impact.co2Value, 2),
                    unit = impact.co2Unit,
                    label = "CO₂\neconomizado",
                    kind = 0,
                    isDark = palette.isDark,
                    modifier = Modifier.weight(1f)
                )
                EnvMiniCard(
                    bgColor = palette.envTreesBg,
                    value = PtBrFormat.dec(impact.treesCount, 1),
                    unit = "Árvores",
                    label = "Plantio\nequivalente",
                    kind = 1,
                    isDark = palette.isDark,
                    modifier = Modifier.weight(1f)
                )
                EnvMiniCard(
                    bgColor = palette.envCoalBg,
                    value = PtBrFormat.dec(impact.coalValue, 2),
                    unit = impact.coalUnit,
                    label = "Carvão\nequivalente",
                    kind = 2,
                    isDark = palette.isDark,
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
    isDark: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalSolaxPalette.current
    Box(
        modifier = modifier
            .height(148.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .then(
                if (isDark) Modifier.border(0.8.dp, palette.divider.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                else Modifier
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (kind) {
                0 -> {
                    val sphereCol = if (isDark) Color(0xFFF59E0B).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.85f)
                    drawCircle(sphereCol, radius = w * 0.28f, center = Offset(w * 0.42f, h * 0.86f))
                    drawCircle(sphereCol, radius = w * 0.22f, center = Offset(w * 0.72f, h * 0.90f))
                }
                1 -> {
                    fun tree(cx: Float, baseY: Float, tw: Float, th: Float, col: Color) {
                        val p = Path().apply {
                            moveTo(cx, baseY - th)
                            lineTo(cx - tw * 0.5f, baseY)
                            lineTo(cx + tw * 0.5f, baseY)
                            close()
                        }
                        drawPath(p, col)
                    }
                    val t1 = if (isDark) Color(0xFF10B981).copy(alpha = 0.24f) else Color(0xFFB7EBD0)
                    val t2 = if (isDark) Color(0xFF34D399).copy(alpha = 0.18f) else Color(0xFFCEEFE0)
                    tree(w * 0.56f, h * 0.98f, w * 0.46f, h * 0.36f, t1)
                    tree(w * 0.78f, h * 0.99f, w * 0.38f, h * 0.28f, t2)
                }
                2 -> {
                    val mound = Path().apply {
                        moveTo(w * 0.20f, h)
                        lineTo(w * 0.48f, h * 0.76f)
                        lineTo(w * 0.78f, h * 0.78f)
                        lineTo(w * 0.96f, h)
                        close()
                    }
                    val moundCol = if (isDark) Color(0xFF60A5FA).copy(alpha = 0.14f) else Color.White.copy(alpha = 0.88f)
                    val craneCol = if (isDark) Color(0xFFFBBF24).copy(alpha = 0.45f) else Color(0xFFE7C294)
                    drawPath(mound, moundCol)
                    drawLine(craneCol, Offset(w * 0.66f, h * 0.64f), Offset(w * 0.98f, h * 0.64f), strokeWidth = 4f)
                    drawLine(craneCol, Offset(w * 0.76f, h * 0.58f), Offset(w * 0.76f, h * 0.72f), strokeWidth = 4f)
                }
            }
        }

        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = buildAnnotatedString {
                    withStyle(SpanStyle(color = palette.textPrimary, fontWeight = FontWeight.Bold, fontSize = 17.sp)) {
                        append(value)
                    }
                    withStyle(SpanStyle(color = palette.textMuted, fontWeight = FontWeight.Normal, fontSize = 11.sp)) {
                        append(" $unit")
                    }
                },
                maxLines = 1
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                color = palette.textMuted,
                fontSize = 12.sp,
                lineHeight = 16.sp
            )
        }
    }
}

/**
 * Barra de navegação inferior limpa de 4 abas (SEM botão flutuante de IA),
 * com indicador deslizante animado, mola nos ícones e suporte a Tema Escuro.
 */
@Composable
fun SolaxBottomNavigationBar(
    selectedTab: BottomTab,
    onSelectTab: (BottomTab) -> Unit
) {
    val palette = LocalSolaxPalette.current
    val tabs = BottomTab.entries
    val selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0)

    Surface(
        color = palette.cardSurface,
        shadowElevation = 10.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(64.dp)
                .border(width = 0.6.dp, color = palette.divider)
        ) {
            val tabWidth = maxWidth / tabs.size
            val indicatorOffset by animateDpAsState(
                targetValue = tabWidth * selectedIndex + (tabWidth - 28.dp) * 0.5f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "navPillOffset"
            )

            Box(
                modifier = Modifier
                    .offset(x = indicatorOffset, y = 0.dp)
                    .width(28.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(bottomStart = 3.dp, bottomEnd = 3.dp))
                    .background(palette.teal)
            )

            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceAround,
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val selected = tab == selectedTab
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.12f else 1.0f,
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        ),
                        label = "tabScale_${tab.name}"
                    )
                    val itemColor by animateColorAsState(
                        targetValue = if (selected) {
                            if (palette.isDark) palette.teal else palette.textPrimary
                        } else palette.textMuted,
                        animationSpec = tween(220),
                        label = "tabColor_${tab.name}"
                    )
                    val cutoutLineCol = palette.cardSurface

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .pressableScale(pressedScale = 0.90f) { onSelectTab(tab) }
                            .padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Canvas(
                            modifier = Modifier
                                .size(23.dp)
                                .graphicsLayer {
                                    scaleX = iconScale
                                    scaleY = iconScale
                                }
                        ) {
                            val w = size.width
                            val h = size.height
                            val stroke = Stroke(width = 1.9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            when (tab) {
                                BottomTab.OVERVIEW -> {
                                    val p = Path().apply {
                                        moveTo(w * 0.5f, h * 0.10f)
                                        lineTo(w * 0.88f, h * 0.40f)
                                        lineTo(w * 0.88f, h * 0.88f)
                                        lineTo(w * 0.12f, h * 0.88f)
                                        lineTo(w * 0.12f, h * 0.40f)
                                        close()
                                    }
                                    if (selected) {
                                        drawPath(p, itemColor)
                                        drawLine(cutoutLineCol, Offset(w * 0.36f, h * 0.70f), Offset(w * 0.64f, h * 0.70f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                                    } else {
                                        drawPath(p, itemColor, style = stroke)
                                    }
                                }
                                BottomTab.DEVICE -> {
                                    drawRoundRect(itemColor, Offset(w * 0.14f, h * 0.16f), Size(w * 0.72f, h * 0.30f), CornerRadius(5f, 5f), style = if (selected) Stroke(width = 2.3.dp.toPx()) else stroke)
                                    drawRoundRect(itemColor, Offset(w * 0.14f, h * 0.54f), Size(w * 0.72f, h * 0.30f), CornerRadius(5f, 5f), style = if (selected) Stroke(width = 2.3.dp.toPx()) else stroke)
                                    drawCircle(itemColor, radius = 2.2f, center = Offset(w * 0.30f, h * 0.31f))
                                    drawCircle(itemColor, radius = 2.2f, center = Offset(w * 0.30f, h * 0.69f))
                                }
                                BottomTab.INTELLIGENCE -> {
                                    val hex = Path().apply {
                                        moveTo(w * 0.5f, h * 0.10f)
                                        lineTo(w * 0.86f, h * 0.30f)
                                        lineTo(w * 0.86f, h * 0.70f)
                                        lineTo(w * 0.5f, h * 0.90f)
                                        lineTo(w * 0.14f, h * 0.70f)
                                        lineTo(w * 0.14f, h * 0.30f)
                                        close()
                                    }
                                    drawPath(hex, itemColor, style = if (selected) Stroke(width = 2.3.dp.toPx(), join = StrokeJoin.Round) else stroke)
                                    drawLine(itemColor, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.5f, h * 0.28f), strokeWidth = 1.7.dp.toPx())
                                    drawLine(itemColor, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.32f, h * 0.62f), strokeWidth = 1.7.dp.toPx())
                                    drawLine(itemColor, Offset(w * 0.5f, h * 0.5f), Offset(w * 0.68f, h * 0.62f), strokeWidth = 1.7.dp.toPx())
                                }
                                BottomTab.ACCOUNT -> {
                                    val b = Path().apply {
                                        moveTo(w * 0.22f, h * 0.14f)
                                        lineTo(w * 0.78f, h * 0.14f)
                                        lineTo(w * 0.78f, h * 0.88f)
                                        lineTo(w * 0.50f, h * 0.72f)
                                        lineTo(w * 0.22f, h * 0.88f)
                                        close()
                                    }
                                    drawPath(b, itemColor, style = if (selected) Stroke(width = 2.3.dp.toPx(), join = StrokeJoin.Round) else stroke)
                                    drawLine(itemColor, Offset(w * 0.36f, h * 0.36f), Offset(w * 0.64f, h * 0.36f), strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
                                }
                            }
                        }
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = tab.title,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            color = itemColor
                        )
                    }
                }
            }
        }
    }
}
