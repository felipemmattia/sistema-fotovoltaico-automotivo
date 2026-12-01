package br.senai.tcc.telemetriafv.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import br.senai.tcc.telemetriafv.R
import br.senai.tcc.telemetriafv.data.AlertTone
import br.senai.tcc.telemetriafv.data.AmarokSceneLogic
import br.senai.tcc.telemetriafv.data.CableFlowMetrics
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.ui.theme.AlertErrorText
import br.senai.tcc.telemetriafv.ui.theme.AlertWarnText
import br.senai.tcc.telemetriafv.ui.theme.CableBlue
import br.senai.tcc.telemetriafv.ui.theme.CableGlowCyan
import br.senai.tcc.telemetriafv.ui.theme.NavyPrimary
import br.senai.tcc.telemetriafv.ui.theme.OfflineBadgeText
import br.senai.tcc.telemetriafv.ui.theme.SolaxTeal
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private const val REF_IMG_W = 571f
private const val REF_IMG_H = 490f
private const val REF_CROP_TOP_Y = 165f

private fun AlertTone.toAttentionColor(): Color? = when (this) {
    AlertTone.ERROR -> AlertErrorText
    AlertTone.WARN -> AlertWarnText
    AlertTone.NONE -> null
}

/**
 * Polilinha pré-processada com cantos suavizados, comprimentos acumulados e normais
 * no espaço de referência (571x1024) para amostragem rápida sem alocação por quadro.
 */
internal class PrecomputedCablePath(rawPoints: List<Offset>) {
    val points: List<Offset> = smoothCorners(rawPoints)
    private val cumLengths: FloatArray
    private val segNormals: Array<Offset>
    val totalLength: Float

    init {
        val n = points.size
        cumLengths = FloatArray(n)
        segNormals = Array((n - 1).coerceAtLeast(1)) { Offset(0f, -1f) }
        var acc = 0f
        for (i in 0 until n - 1) {
            val dx = points[i + 1].x - points[i].x
            val dy = points[i + 1].y - points[i].y
            val len = sqrt(dx * dx + dy * dy)
            acc += len
            cumLengths[i + 1] = acc
            segNormals[i] = if (len > 1e-4f) Offset(-dy / len, dx / len) else Offset(0f, -1f)
        }
        totalLength = acc.coerceAtLeast(1f)
    }

    fun sampleAtDistance(dist: Float): Pair<Offset, Offset> {
        if (points.isEmpty()) return Offset.Zero to Offset(0f, -1f)
        if (points.size == 1) return points[0] to Offset(0f, -1f)
        val clamped = dist.coerceIn(0f, totalLength)
        var lo = 0
        var hi = points.lastIndex - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (cumLengths[mid + 1] < clamped) lo = mid + 1 else hi = mid
        }
        val segStart = cumLengths[lo]
        val segLen = (cumLengths[lo + 1] - segStart).coerceAtLeast(1e-4f)
        val localT = ((clamped - segStart) / segLen).coerceIn(0f, 1f)
        val a = points[lo]
        val b = points[lo + 1]
        val pos = Offset(a.x + (b.x - a.x) * localT, a.y + (b.y - a.y) * localT)
        return pos to segNormals[lo]
    }

    companion object {
        private fun smoothCorners(pts: List<Offset>): List<Offset> {
            if (pts.size < 3) return pts
            val out = ArrayList<Offset>(pts.size * 3)
            out.add(pts.first())
            for (i in 1 until pts.lastIndex) {
                val prev = pts[i - 1]
                val cur = pts[i]
                val next = pts[i + 1]
                val v1 = prev - cur
                val v2 = next - cur
                val l1 = sqrt(v1.x * v1.x + v1.y * v1.y)
                val l2 = sqrt(v2.x * v2.x + v2.y * v2.y)
                val pull = min(7.0f, min(l1, l2) * 0.30f)
                if (pull > 0.8f && l1 > 1e-3f && l2 > 1e-3f) {
                    val pIn = cur + Offset(v1.x / l1 * pull, v1.y / l1 * pull)
                    val pOut = cur + Offset(v2.x / l2 * pull, v2.y / l2 * pull)
                    out.add(pIn)
                    out.add(Offset((pIn.x + 2f * cur.x + pOut.x) * 0.25f, (pIn.y + 2f * cur.y + pOut.y) * 0.25f))
                    out.add(pOut)
                } else {
                    out.add(cur)
                }
            }
            out.add(pts.last())
            return out
        }
    }
}

/**
 * Partícula individual de energia seguindo exatamente o modelo físico do `SocBarAnimator` do site:
 * velocidade individual (`0.72..1.40`), raio variável (`0.95..2.05`), oscilação senoidal transversal
 * e desvanecimento suave quando a corrente cessa.
 */
internal class CableParticle(
    var s: Float,
    val radiusRef: Float,
    val speedMul: Float,
    var alpha: Float,
    var phase: Float,
    val wobbleAmpRef: Float
)

internal class CableChannelAnimator(
    val path: PrecomputedCablePath,
    seed: Int
) {
    private val rng = Random(seed)
    val particles = ArrayList<CableParticle>(32)
    var sheenPos: Float = -0.25f

    private fun spawnParticle(randomAlongPath: Boolean): CableParticle {
        val r = 0.95f + rng.nextFloat() * 1.10f
        return CableParticle(
            s = if (randomAlongPath) rng.nextFloat() * path.totalLength else -r * 2.5f - rng.nextFloat() * 12f,
            radiusRef = r,
            speedMul = 0.72f + rng.nextFloat() * 0.68f,
            alpha = 0.48f + rng.nextFloat() * 0.48f,
            phase = rng.nextFloat() * (2f * PI.toFloat()),
            wobbleAmpRef = 0.30f + rng.nextFloat() * 0.65f
        )
    }

    fun seedInitial(flow: CableFlowMetrics, countScale: Float = 1f) {
        if (flow.hasCurrent && particles.isEmpty()) {
            val target = max(4, (flow.targetParticleCount * countScale).roundToInt())
            for (i in 0 until target) {
                val p = spawnParticle(randomAlongPath = false)
                p.s = ((i + 0.18f + rng.nextFloat() * 0.64f) / target) * path.totalLength
                particles.add(p)
            }
            sheenPos = 0.42f
        }
    }

    fun step(dtSec: Float, flow: CableFlowMetrics, countScale: Float = 1f) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        val targetCount = if (flow.hasCurrent) max(4, (flow.targetParticleCount * countScale).roundToInt()) else 0

        if (particles.size < targetCount) {
            val deficit = targetCount - particles.size
            val wasEmpty = particles.isEmpty()
            for (k in 0 until deficit) {
                // Equivalente exato a this.spawnParticle(true) do site: distribui ao longo do cabo sem aglomerar na origem!
                val p = spawnParticle(randomAlongPath = true)
                if (wasEmpty) {
                    p.s = ((k + 0.16f + rng.nextFloat() * 0.68f) / deficit) * path.totalLength
                }
                particles.add(p)
            }
        }

        if (flow.hasCurrent) {
            sheenPos += dt * flow.sheenSpeedPerSec * 0.55f
            if (sheenPos > 1.30f) sheenPos = -0.30f
        }

        val baseSpeed = if (flow.hasCurrent) flow.baseSpeedPxPerSec else 8f
        var i = particles.lastIndex
        while (i >= 0) {
            val p = particles[i]
            p.s += baseSpeed * p.speedMul * dt
            p.phase += dt * (2.2f + flow.powerNorm * 3.0f)

            if (!flow.hasCurrent) {
                p.alpha -= dt * 1.15f
                if (p.alpha <= 0.02f) {
                    particles.removeAt(i)
                }
            } else if (p.s - p.radiusRef * 3f > path.totalLength) {
                if (particles.size > targetCount) {
                    particles.removeAt(i)
                } else {
                    p.s = -p.radiusRef * 2.2f - rng.nextFloat() * 10f
                    p.alpha = 0.48f + rng.nextFloat() * 0.48f
                }
            }
            i--
        }
    }
}

private val CABLE_PV_INNER_RAW = listOf(
    Offset(370f, 323f),
    Offset(386f, 336f),
    Offset(395f, 353f),
    Offset(404f, 386f),
    Offset(410.5f, 418f),
    Offset(411f, 469f),
    Offset(406f, 481f),
    Offset(380f, 492f),
    Offset(376f, 489f),
    Offset(376f, 478f)
)

private val CABLE_PV_OUTER_RAW = listOf(
    Offset(376f, 320f),
    Offset(392f, 333f),
    Offset(401f, 350f),
    Offset(410f, 384f),
    Offset(416.5f, 416f),
    Offset(417f, 472f),
    Offset(411f, 485f),
    Offset(374f, 500f),
    Offset(370f, 497f),
    Offset(370f, 480f)
)

private val CABLE_MPPT_TO_BAT_RAW = listOf(
    Offset(364.5f, 481f),
    Offset(364.5f, 501f),
    Offset(357f, 507f),
    Offset(280f, 542f),
    Offset(273f, 538f),
    Offset(266f, 517f),
    Offset(258f, 497f),
    Offset(250f, 485f),
    Offset(237f, 474f),
    Offset(195f, 455.5f),
    Offset(145f, 433.5f),
    Offset(135f, 434f),
    Offset(122f, 440f)
)

/**
 * Cena interativa da Volkswagen Amarok baseada na imagem isométrica oficial em corte:
 * - Cabos seguem a lógica exata de partículas do site (`SocBarAnimator`), ficando translúcidos quando sem corrente;
 * - Bateria no cofre sobe/desce de nível em perspectiva 3D conforme a porcentagem atual (SOC%);
 * - Falhas/avisos mudam a cor do componente afetado para a mesma cor de atenção do aviso;
 * - Nuvens volumétricas surgem em baixa geração e a placa solar ganha reflexo especular conforme a potência gerada.
 */
@Composable
fun AmarokSolar3DScene(
    online: Boolean,
    reading: TelemetryReading?,
    installedSolarWatts: Float,
    onOpenSolar: () -> Unit = {},
    onOpenBattery: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    showCallouts: Boolean = true,
    modifier: Modifier = Modifier
) {
    val amarokBitmap = ImageBitmap.imageResource(id = R.drawable.amarok_solar_cutaway)
    val batteryReliefBitmap = ImageBitmap.imageResource(id = R.drawable.amarok_battery_relief)

    val metrics = remember(online, reading, installedSolarWatts) {
        AmarokSceneLogic.computeSceneMetrics(
            online = online,
            reading = reading,
            installedSolarWatts = installedSolarWatts.toDouble()
        )
    }

    val smoothReflection by animateFloatAsState(
        targetValue = metrics.solarReflectionIntensity,
        animationSpec = tween(650),
        label = "solarReflection"
    )
    val smoothCloudFactor by animateFloatAsState(
        targetValue = metrics.cloudFactor,
        animationSpec = tween(750),
        label = "cloudFactor"
    )
    val smoothSocFrac by animateFloatAsState(
        targetValue = metrics.batteryFillFraction,
        animationSpec = tween(700),
        label = "batteryFill"
    )

    val pvInnerAnim = remember {
        CableChannelAnimator(PrecomputedCablePath(CABLE_PV_INNER_RAW), seed = 101).apply {
            seedInitial(metrics.pvCableFlow, countScale = 0.52f)
        }
    }
    val pvOuterAnim = remember {
        CableChannelAnimator(PrecomputedCablePath(CABLE_PV_OUTER_RAW), seed = 202).apply {
            seedInitial(metrics.pvCableFlow, countScale = 0.52f)
        }
    }
    val batCableAnim = remember {
        CableChannelAnimator(PrecomputedCablePath(CABLE_MPPT_TO_BAT_RAW), seed = 303).apply {
            seedInitial(metrics.batteryCableFlow, countScale = 1.0f)
        }
    }

    val latestMetrics by rememberUpdatedState(metrics)
    var frameTick by remember { mutableLongStateOf(0L) }
    var elapsedSec by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(
        online,
        metrics.pvCableFlow.hasCurrent,
        metrics.batteryCableFlow.hasCurrent,
        metrics.attention
    ) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nowNanos
                elapsedSec = (elapsedSec + dt) % 3600f

                val cur = latestMetrics
                pvInnerAnim.step(dt, cur.pvCableFlow, countScale = 0.52f)
                pvOuterAnim.step(dt, cur.pvCableFlow, countScale = 0.52f)
                batCableAnim.step(dt, cur.batteryCableFlow, countScale = 1.0f)
                frameTick = nowNanos
            }
            val cur = latestMetrics
            val anyParticlesLeft = pvInnerAnim.particles.isNotEmpty() ||
                pvOuterAnim.particles.isNotEmpty() ||
                batCableAnim.particles.isNotEmpty()
            val hasAnyAlert = cur.attention.batteryTone != AlertTone.NONE ||
                cur.attention.solarTone != AlertTone.NONE ||
                cur.attention.controllerTone != AlertTone.NONE
            if (!cur.pvCableFlow.hasCurrent &&
                !cur.batteryCableFlow.hasCurrent &&
                !anyParticlesLeft &&
                !hasAnyAlert &&
                cur.solarReflectionIntensity <= 0.02f &&
                cur.cloudFactor <= 0.02f
            ) {
                break
            }
        }
    }

    val infinite = rememberInfiniteTransition(label = "amarokAmbient")
    val cloudDrift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing), RepeatMode.Restart),
        label = "cloudDrift"
    )
    val solarSweepRaw by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "solarGlintSweep"
    )
    // Inicia centralizado sobre a placa (0.48) para exibir reflexo natural já no frame inicial
    val solarSweep = -0.26f + ((solarSweepRaw + 0.46f) % 1f) * 1.52f
    val alertPulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing), RepeatMode.Reverse),
        label = "alertPulse"
    )

    val batteryAlertColor = metrics.attention.batteryTone.toAttentionColor()
    val solarAlertColor = metrics.attention.solarTone.toAttentionColor()
    val controllerAlertColor = metrics.attention.controllerTone.toAttentionColor()
    val pvCableAlertColor = metrics.attention.pvCableTone.toAttentionColor()
    val batCableAlertColor = metrics.attention.batteryCableTone.toAttentionColor()

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val boxW = maxWidth.value.coerceAtLeast(1f)
        val boxH = maxHeight.value.coerceAtLeast(1f)
        val scaleDp = min(boxW / REF_IMG_W, boxH / REF_IMG_H)
        val imgLeftDp = (boxW - REF_IMG_W * scaleDp) * 0.5f
        val imgTopDp = (boxH - REF_IMG_H * scaleDp) * 0.5f

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(online) {
                    detectTapGestures { tap ->
                        val s = min(size.width / REF_IMG_W, size.height / REF_IMG_H)
                        if (s <= 0f) return@detectTapGestures
                        val lx = (size.width - REF_IMG_W * s) * 0.5f
                        val ty = (size.height - REF_IMG_H * s) * 0.5f
                        val ox = (tap.x - lx) / s
                        val oy = (tap.y - ty) / s + REF_CROP_TOP_Y

                        when {
                            // Toque direto na Placa Solar do teto
                            ox in 220f..400f && oy in 280f..370f -> onOpenSolar()
                            // Toque direto na Bateria no cofre dianteiro
                            ox in 70f..142f && oy in 426f..494f -> onOpenBattery()
                            // Toque direto na Controladora MPPT na lateral em corte
                            ox in 344f..396f && oy in 440f..492f -> onOpenDevices()
                        }
                    }
                }
        ) {
            // Lê frameTick para redesenhar suavemente as partículas integradas por dt
            val tickRead = frameTick
            if (tickRead == Long.MIN_VALUE) return@Canvas

            val scale = min(size.width / REF_IMG_W, size.height / REF_IMG_H)
            val drawW = REF_IMG_W * scale
            val drawH = REF_IMG_H * scale
            val leftX = (size.width - drawW) * 0.5f
            val topY = (size.height - drawH) * 0.5f

            fun pt(origX: Float, origY: Float): Offset = Offset(
                x = leftX + origX * scale,
                y = topY + (origY - REF_CROP_TOP_Y) * scale
            )

            // 1. Imagem base em corte da Volkswagen Amarok (com céu transparente contínuo e sem brilhos estáticos)
            drawImage(
                image = amarokBitmap,
                dstOffset = IntOffset(leftX.roundToInt(), topY.roundToInt()),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.High
            )

            // 2. Claridade / Corona Solar e feixe atmosférico sobre o teto conforme a potência gerada
            if (smoothReflection > 0.04f) {
                drawStrongSunlightSkyGlow(::pt, scale, smoothReflection)
            }

            // Sombra atmosférica fria suave sobre o teto quando nublado
            if (smoothCloudFactor > 0.20f) {
                val roofCenter = pt(312f, 329f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF475569).copy(alpha = 0.11f * smoothCloudFactor),
                            Color.Transparent
                        ),
                        center = roofCenter,
                        radius = 140f * scale
                    ),
                    radius = 140f * scale,
                    center = roofCenter
                )
            }

            // 3. Reflexo Solar Dinâmico na Placa Fotovoltaica + Cor de Atenção se houver erro FV
            drawSolarPanelReflectionAndAlert(
                pt = ::pt,
                scale = scale,
                reflectionIntensity = smoothReflection,
                sweepPhase = solarSweep,
                alertColor = solarAlertColor,
                alertPulse = alertPulse
            )

            // 4. Controladora MPPT na cabine em corte (LED de status ou Cor de Atenção em falha)
            drawMpptControllerOverlay(
                pt = ::pt,
                scale = scale,
                online = online,
                isCharging = metrics.pvCableFlow.hasCurrent || metrics.batteryCableFlow.hasCurrent,
                alertColor = controllerAlertColor,
                alertPulse = alertPulse
            )

            // 5. Bateria 12V no cofre do motor subindo de nível (0%..100%) com relevo 3D real + Cor de Atenção em falha
            drawIsometricBatteryLevelAndAlert(
                pt = ::pt,
                scale = scale,
                online = online,
                socFraction = smoothSocFrac,
                batteryReliefBitmap = batteryReliefBitmap,
                alertColor = batteryAlertColor,
                alertPulse = alertPulse
            )

            // 6. Cabos Reativos (Partículas estilo SocBarAnimator do site OU translúcidos sem corrente + Cor de Atenção)
            drawReactiveCableChannel(
                pt = ::pt,
                scale = scale,
                animator = pvInnerAnim,
                flow = metrics.pvCableFlow,
                alertColor = pvCableAlertColor,
                strokeScale = 0.88f
            )
            drawReactiveCableChannel(
                pt = ::pt,
                scale = scale,
                animator = pvOuterAnim,
                flow = metrics.pvCableFlow,
                alertColor = pvCableAlertColor,
                strokeScale = 0.88f
            )
            drawReactiveCableChannel(
                pt = ::pt,
                scale = scale,
                animator = batCableAnim,
                flow = metrics.batteryCableFlow,
                alertColor = batCableAlertColor,
                strokeScale = 1.05f
            )

            // 7. Nuvens Volumétricas Atmosféricas no céu quando a geração cai
            if (smoothCloudFactor > 0.02f) {
                drawStudioVolumetricClouds(
                    pt = ::pt,
                    scale = scale,
                    cloudFactor = smoothCloudFactor,
                    driftPhase = cloudDrift
                )
            }

            // 8. Linhas guias dos indicadores flutuantes ("Bateria >" e "Solar >") fiéis à imagem anexada
            if (showCallouts) {
                drawCalloutPointerLines(
                    pt = ::pt,
                    scale = scale,
                    online = online,
                    batteryAlertColor = batteryAlertColor,
                    solarAlertColor = solarAlertColor
                )
            }
        }

        // Cartões flutuantes "Bateria >" (esquerda) e "Solar >" (topo-direita) posicionados sobre a imagem
        if (showCallouts) {
            FloatingSceneCallout(
                valueText = if (online && reading != null) PtBrFormat.intOrDash(reading.batteryPower) else "—",
                unitText = if (online && reading != null) "W" else "",
                label = "Bateria",
                highlightPercent = if (online && reading != null) "${PtBrFormat.dec(reading.batterySoc, 1)}%" else null,
                highlightColor = SolaxTeal,
                attentionColor = batteryAlertColor,
                showChevron = true,
                onClick = onOpenBattery,
                modifier = Modifier.offset(
                    x = (imgLeftDp + 48f * scaleDp).dp,
                    y = (imgTopDp + (248f - REF_CROP_TOP_Y) * scaleDp).dp
                )
            )

            FloatingSceneCallout(
                valueText = if (online && reading != null) PtBrFormat.intOrDash(reading.pvPower) else "—",
                unitText = if (online && reading != null) "W" else "",
                label = "Solar",
                attentionColor = solarAlertColor,
                showChevron = true,
                onClick = onOpenSolar,
                modifier = Modifier.offset(
                    x = (imgLeftDp + 354f * scaleDp).dp,
                    y = (imgTopDp + (190f - REF_CROP_TOP_Y) * scaleDp).dp
                )
            )
        }
    }
}

private fun DrawScope.drawStrongSunlightSkyGlow(
    pt: (Float, Float) -> Offset,
    scale: Float,
    reflectionIntensity: Float
) {
    // Corona solar dourada/marfim suave no céu superior direito (desenhada acima da imagem para nunca ser ocultada)
    val sunCenter = pt(462f, 232f)
    val radius = 86f * scale * (0.78f + 0.24f * reflectionIntensity)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFFFFDF5).copy(alpha = 0.62f * reflectionIntensity),
                Color(0xFFFFEAAD).copy(alpha = 0.28f * reflectionIntensity),
                Color(0xFFFFF7D6).copy(alpha = 0.08f * reflectionIntensity),
                Color.Transparent
            ),
            center = sunCenter,
            radius = radius
        ),
        radius = radius,
        center = sunCenter
    )

    if (reflectionIntensity > 0.18f) {
        val beamAlpha = ((reflectionIntensity - 0.18f) / 0.82f) * 0.22f
        val beamPath = Path().apply {
            val s1 = pt(412f, 214f)
            val s2 = pt(492f, 244f)
            val t2 = pt(396f, 320f)
            val t1 = pt(252f, 328f)
            moveTo(s1.x, s1.y)
            lineTo(s2.x, s2.y)
            lineTo(t2.x, t2.y)
            lineTo(t1.x, t1.y)
            close()
        }
        drawPath(
            path = beamPath,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color.Transparent,
                    Color(0xFFFFFBEB).copy(alpha = beamAlpha),
                    Color(0xFFFFF4C2).copy(alpha = beamAlpha * 0.68f),
                    Color.Transparent
                ),
                start = pt(466f, 222f),
                end = pt(302f, 348f)
            )
        )
    }
}

private fun DrawScope.drawSolarPanelReflectionAndAlert(
    pt: (Float, Float) -> Offset,
    scale: Float,
    reflectionIntensity: Float,
    sweepPhase: Float,
    alertColor: Color?,
    alertPulse: Float
) {
    // Vértices sub-pixel exatos da placa fotovoltaica do teto na imagem 571x1024
    val pLeft = pt(224.5f, 332.5f)
    val pTop = pt(327.5f, 286.5f)
    val pRight = pt(395.5f, 317.5f)
    val pBottom = pt(291.5f, 366.0f)

    val panelPath = Path().apply {
        moveTo(pLeft.x, pLeft.y)
        lineTo(pTop.x, pTop.y)
        lineTo(pRight.x, pRight.y)
        lineTo(pBottom.x, pBottom.y)
        close()
    }

    if (reflectionIntensity > 0.02f) {
        clipPath(panelPath) {
            // 1. Reflexo diagonal natural de vidro temperado voltado para o sol (fiel ao ângulo da placa na Amarok)
            drawPath(
                path = panelPath,
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFFFFBEB).copy(alpha = 0.56f * reflectionIntensity),
                        Color.White.copy(alpha = 0.44f * reflectionIntensity),
                        Color(0xFFBAE6FD).copy(alpha = 0.22f * reflectionIntensity),
                        Color(0xFF93C5FD).copy(alpha = 0.06f * reflectionIntensity),
                        Color.Transparent
                    ),
                    start = pt(372f, 299f),
                    end = pt(258f, 352f)
                )
            )

            // 2. Brilho especular radial quente do sol incidindo sobre as células superiores direitas
            val hotspot = pt(334f, 314f)
            val glowRad = 94f * scale * (0.72f + 0.36f * reflectionIntensity)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFFEF7).copy(alpha = 0.58f * reflectionIntensity),
                        Color(0xFFFFF3C4).copy(alpha = 0.28f * reflectionIntensity),
                        Color(0xFFE0F2FE).copy(alpha = 0.12f * reflectionIntensity),
                        Color.Transparent
                    ),
                    center = hotspot,
                    radius = glowRad
                ),
                radius = glowRad,
                center = hotspot
            )

            // 3. Faixa especular de vidro deslizando suavemente de ponta a ponta (sem corte interno na placa)
            val cx = pLeft.x + (pRight.x - pLeft.x) * sweepPhase
            val cy = pLeft.y + (pRight.y - pLeft.y) * sweepPhase
            val bandHalfW = 24f * scale
            val perp = Offset(0.55f * bandHalfW, -0.83f * bandHalfW)

            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFFFFBEB).copy(alpha = 0.28f * reflectionIntensity),
                        Color.White.copy(alpha = 0.48f * reflectionIntensity),
                        Color(0xFFE0F2FE).copy(alpha = 0.22f * reflectionIntensity),
                        Color.Transparent
                    ),
                    start = Offset(cx - perp.x * 1.9f, cy - perp.y * 1.9f),
                    end = Offset(cx + perp.x * 1.9f, cy + perp.y * 1.9f)
                ),
                start = Offset(cx - 135f * scale, cy - 118f * scale),
                end = Offset(cx + 135f * scale, cy + 118f * scale),
                strokeWidth = 34f * scale,
                cap = StrokeCap.Round
            )

            val cx2 = cx + 20f * scale
            val cy2 = cy + 9f * scale
            drawLine(
                color = Color.White.copy(alpha = 0.28f * reflectionIntensity),
                start = Offset(cx2 - 125f * scale, cy2 - 110f * scale),
                end = Offset(cx2 + 125f * scale, cy2 + 110f * scale),
                strokeWidth = 5.2f * scale,
                cap = StrokeCap.Round
            )

            // 4. Glint óptico de sol forte alinhado aos eixos isométricos das células solares (em média/alta potência)
            if (reflectionIntensity > 0.25f) {
                val starStrength = ((reflectionIntensity - 0.25f) / 0.75f).coerceIn(0f, 1f)
                val glintCenter = pt(334f, 314f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.88f * starStrength),
                            Color(0xFFFFEFA8).copy(alpha = 0.42f * starStrength),
                            Color.Transparent
                        ),
                        center = glintCenter,
                        radius = 20f * scale * (0.72f + 0.45f * starStrength)
                    ),
                    radius = 20f * scale * (0.72f + 0.45f * starStrength),
                    center = glintCenter
                )

                // Eixos isométricos exatos da grade de células do painel
                val uVec = pBottom - pLeft
                val uLen = sqrt(uVec.x * uVec.x + uVec.y * uVec.y).coerceAtLeast(1f)
                val uDir = Offset(uVec.x / uLen, uVec.y / uLen)

                val vVec = pTop - pLeft
                val vLen = sqrt(vVec.x * vVec.x + vVec.y * vVec.y).coerceAtLeast(1f)
                val vDir = Offset(vVec.x / vLen, vVec.y / vLen)

                val r1 = 22f * scale * starStrength
                val r2 = 16f * scale * starStrength
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.80f * starStrength), Color.Transparent),
                        start = glintCenter - vDir * r1,
                        end = glintCenter + vDir * r1
                    ),
                    start = glintCenter - vDir * r1,
                    end = glintCenter + vDir * r1,
                    strokeWidth = 1.6f * scale,
                    cap = StrokeCap.Round
                )
                drawLine(
                    brush = Brush.linearGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.72f * starStrength), Color.Transparent),
                        start = glintCenter - uDir * r2,
                        end = glintCenter + uDir * r2
                    ),
                    start = glintCenter - uDir * r2,
                    end = glintCenter + uDir * r2,
                    strokeWidth = 1.4f * scale,
                    cap = StrokeCap.Round
                )
            }

            // Brilho sutil de bisel nas bordas voltadas ao sol (dentro do clipPath para zero vazamento no teto!)
            drawLine(
                color = Color(0xFFFFFBEB).copy(alpha = 0.55f * reflectionIntensity),
                start = pLeft,
                end = pTop,
                strokeWidth = 1.5f * scale,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFFFFBEB).copy(alpha = 0.65f * reflectionIntensity),
                start = pTop,
                end = pRight,
                strokeWidth = 1.6f * scale,
                cap = StrokeCap.Round
            )
        }
    }

    if (alertColor != null) {
        clipPath(panelPath) {
            drawRect(color = alertColor.copy(alpha = 0.26f + 0.20f * alertPulse))
        }
        drawPath(
            path = panelPath,
            color = alertColor.copy(alpha = 0.78f + 0.22f * alertPulse),
            style = Stroke(width = 2.4f * scale, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawMpptControllerOverlay(
    pt: (Float, Float) -> Offset,
    scale: Float,
    online: Boolean,
    isCharging: Boolean,
    alertColor: Color?,
    alertPulse: Float
) {
    val mpptFace = Path().apply {
        val tl = pt(354f, 461f)
        val tr = pt(385f, 446f)
        val br = pt(385f, 470f)
        val bl = pt(354f, 485f)
        moveTo(tl.x, tl.y)
        lineTo(tr.x, tr.y)
        lineTo(br.x, br.y)
        lineTo(bl.x, bl.y)
        close()
    }

    val lcdPath = Path().apply {
        val tl = pt(365f, 462f)
        val tr = pt(376f, 456.5f)
        val br = pt(376f, 463.5f)
        val bl = pt(365f, 469f)
        moveTo(tl.x, tl.y)
        lineTo(tr.x, tr.y)
        lineTo(br.x, br.y)
        lineTo(bl.x, bl.y)
        close()
    }

    if (alertColor != null) {
        val center = pt(370f, 465f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(alertColor.copy(alpha = 0.42f * alertPulse), Color.Transparent),
                center = center,
                radius = 30f * scale
            ),
            radius = 30f * scale,
            center = center
        )
        drawPath(mpptFace, color = alertColor.copy(alpha = 0.28f + 0.18f * alertPulse))
        drawPath(
            mpptFace,
            color = alertColor.copy(alpha = 0.82f + 0.18f * alertPulse),
            style = Stroke(width = 2.1f * scale, join = StrokeJoin.Round)
        )
        drawPath(lcdPath, color = alertColor.copy(alpha = 0.92f))
    } else if (online) {
        val statusCol = if (isCharging) CableGlowCyan else SolaxTeal
        drawPath(lcdPath, color = statusCol.copy(alpha = if (isCharging) 0.62f else 0.36f))
    }
}

private fun DrawScope.drawIsometricBatteryLevelAndAlert(
    pt: (Float, Float) -> Offset,
    scale: Float,
    online: Boolean,
    socFraction: Float,
    batteryReliefBitmap: ImageBitmap,
    alertColor: Color?,
    alertPulse: Float
) {
    // Silhueta visível sub-pixel da bateria 12V no cofre (recortada atrás do coletor do motor V6 à direita)
    val silhouette = Path().apply {
        val p0 = pt(77.5f, 448.5f)
        val p1 = pt(110f, 432f)
        val p2 = pt(134f, 446f)
        val p3 = pt(134f, 461.5f)
        val p4 = pt(125f, 468.5f)
        val p5 = pt(116f, 474.5f)
        val p6 = pt(107f, 482f)
        val p7 = pt(98.5f, 485.5f)
        val p8 = pt(77.5f, 472.5f)
        moveTo(p0.x, p0.y)
        lineTo(p1.x, p1.y)
        lineTo(p2.x, p2.y)
        lineTo(p3.x, p3.y)
        lineTo(p4.x, p4.y)
        lineTo(p5.x, p5.y)
        lineTo(p6.x, p6.y)
        lineTo(p7.x, p7.y)
        lineTo(p8.x, p8.y)
        close()
    }

    // Vértices da base (0%) e do topo (100%) da caixa isométrica da bateria
    val bLeft = pt(77.5f, 472.5f)
    val bFront = pt(98.5f, 485.5f)
    val bRight = pt(134f, 466f)
    val bBack = pt(110f, 453f)

    val tLeft = pt(77.5f, 448.5f)
    val tFront = pt(98.5f, 462.5f)
    val tRight = pt(134f, 446f)
    val tBack = pt(110f, 432f)

    fun lerpPt(a: Offset, b: Offset, f: Float) = Offset(
        x = a.x + (b.x - a.x) * f,
        y = a.y + (b.y - a.y) * f
    )

    val mainFill = alertColor ?: SolaxTeal
    val brightFill = if (alertColor != null) lerp(alertColor, Color.White, 0.34f) else CableGlowCyan
    val deepFill = if (alertColor != null) lerp(alertColor, Color.Black, 0.22f) else Color(0xFF0E937B)

    // Halo externo de atenção caso haja erro/aviso na bateria (ex.: sobrecarga / subtensão / temperatura)
    if (alertColor != null) {
        val batCenter = pt(104f, 459f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(alertColor.copy(alpha = 0.38f * alertPulse), Color.Transparent),
                center = batCenter,
                radius = 42f * scale
            ),
            radius = 42f * scale,
            center = batCenter
        )
    }

    val effectiveFill = when {
        !online -> 0f
        alertColor != null && socFraction < 0.16f -> 0.16f // Garante visibilidade da cor de erro mesmo em 0% LVD
        else -> socFraction.coerceIn(0f, 1f)
    }

    if (effectiveFill > 0.008f) {
        val lCur = lerpPt(bLeft, tLeft, effectiveFill)
        val fCur = lerpPt(bFront, tFront, effectiveFill)
        val rCur = lerpPt(bRight, tRight, effectiveFill)
        val bkCur = lerpPt(bBack, tBack, effectiveFill)

        clipPath(silhouette) {
            // Face lateral esquerda 3D preenchida até o nível SOC%
            val leftWall = Path().apply {
                moveTo(bLeft.x, bLeft.y)
                lineTo(bFront.x, bFront.y)
                lineTo(fCur.x, fCur.y)
                lineTo(lCur.x, lCur.y)
                close()
            }
            drawPath(
                path = leftWall,
                brush = Brush.verticalGradient(
                    colors = listOf(mainFill.copy(alpha = 0.72f), deepFill.copy(alpha = 0.80f)),
                    startY = lCur.y,
                    endY = bFront.y
                )
            )

            // Face lateral direita 3D preenchida até o nível SOC%
            val rightWall = Path().apply {
                moveTo(bFront.x, bFront.y)
                lineTo(bRight.x, bRight.y)
                lineTo(rCur.x, rCur.y)
                lineTo(fCur.x, fCur.y)
                close()
            }
            drawPath(
                path = rightWall,
                brush = Brush.verticalGradient(
                    colors = listOf(brightFill.copy(alpha = 0.72f), mainFill.copy(alpha = 0.76f)),
                    startY = rCur.y,
                    endY = bFront.y
                )
            )

            // Superfície interna horizontal 3D do nível da carga subindo dentro do casco translúcido
            val topLevelPlane = Path().apply {
                moveTo(lCur.x, lCur.y)
                lineTo(bkCur.x, bkCur.y)
                lineTo(rCur.x, rCur.y)
                lineTo(fCur.x, fCur.y)
                close()
            }
            drawPath(
                path = topLevelPlane,
                color = brightFill.copy(alpha = 0.52f + 0.24f * effectiveFill)
            )

            // Linha luminosa de menisco demarcando a altura exata da carga quando parcialmente carregada
            if (effectiveFill < 0.97f) {
                val meniscus = Path().apply {
                    moveTo(lCur.x, lCur.y)
                    lineTo(fCur.x, fCur.y)
                    lineTo(rCur.x, rCur.y)
                }
                drawPath(
                    path = meniscus,
                    color = Color.White.copy(alpha = 0.82f),
                    style = Stroke(width = 1.35f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        // Relevo fotográfico 3D real da bateria (tampa moldada, bornes +/-, sulcos e chanfros) sobre o nível colorido!
        val reliefOrigin = pt(68f, 424f)
        drawImage(
            image = batteryReliefBitmap,
            dstOffset = IntOffset(reliefOrigin.x.roundToInt(), reliefOrigin.y.roundToInt()),
            dstSize = IntSize((80f * scale).roundToInt().coerceAtLeast(1), (72f * scale).roundToInt().coerceAtLeast(1)),
            alpha = (0.62f + 0.34f * effectiveFill).coerceIn(0f, 1f),
            filterQuality = FilterQuality.High
        )
    }

    // Contorno pulsante de atenção em caso de alerta (mesma cor do banner no topo)
    if (alertColor != null) {
        drawPath(
            path = silhouette,
            color = alertColor.copy(alpha = 0.78f + 0.22f * alertPulse),
            style = Stroke(width = 1.8f * scale, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawReactiveCableChannel(
    pt: (Float, Float) -> Offset,
    scale: Float,
    animator: CableChannelAnimator,
    flow: CableFlowMetrics,
    alertColor: Color?,
    strokeScale: Float
) {
    val refPts = animator.path.points
    if (refPts.size < 2) return

    val screenPath = Path().apply {
        val first = pt(refPts[0].x, refPts[0].y)
        moveTo(first.x, first.y)
        for (i in 1 until refPts.size) {
            val p = pt(refPts[i].x, refPts[i].y)
            lineTo(p.x, p.y)
        }
    }

    if (flow.isTranslucent) {
        // Sem corrente passando: cabos translúcidos tipo conduíte de vidro (claramente visíveis e sem partículas!)
        val idleTint = alertColor ?: CableBlue
        drawPath(
            path = screenPath,
            color = Color.White.copy(alpha = 0.36f),
            style = Stroke(width = 4.6f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = screenPath,
            color = idleTint.copy(alpha = if (alertColor != null) 0.62f else flow.conduitAlpha),
            style = Stroke(width = 2.6f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    } else {
        // Com corrente passando: cabos energizados + onda de brilho + partículas com velocidade proporcional à carga!
        val activeCore = alertColor ?: Color(0xFF1F93C8)
        val activeGlow = if (alertColor != null) lerp(alertColor, Color.White, 0.25f) else CableGlowCyan

        drawPath(
            path = screenPath,
            color = activeGlow.copy(alpha = 0.26f + 0.24f * flow.powerNorm),
            style = Stroke(width = 7.8f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = screenPath,
            color = Color.White.copy(alpha = 0.56f),
            style = Stroke(width = 4.2f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = screenPath,
            color = activeCore.copy(alpha = flow.conduitAlpha),
            style = Stroke(width = 2.8f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Onda luminosa deslizante (equivalente ao sheenX do SocBarAnimator no site)
        val sheenCenterDist = animator.sheenPos * animator.path.totalLength
        if (sheenCenterDist in 0f..animator.path.totalLength) {
            val s0 = (sheenCenterDist - 22f).coerceAtLeast(0f)
            val s1 = (sheenCenterDist + 22f).coerceAtMost(animator.path.totalLength)
            if (s1 - s0 > 3f) {
                val (pStart, _) = animator.path.sampleAtDistance(s0)
                val (pEnd, _) = animator.path.sampleAtDistance(s1)
                drawLine(
                    color = Color.White.copy(alpha = 0.24f + 0.18f * flow.powerNorm),
                    start = pt(pStart.x, pStart.y),
                    end = pt(pEnd.x, pEnd.y),
                    strokeWidth = 3.4f * scale * strokeScale,
                    cap = StrokeCap.Round
                )
            }
        }
    }

    // Desenho das partículas estilo SocBarAnimator (inclusive durante o fade-out suave ao parar a carga)
    if (animator.particles.isNotEmpty()) {
        val particleTint = if (alertColor != null) lerp(alertColor, Color.White, 0.55f) else Color(0xFFE6FFFA)
        val haloTint = alertColor ?: CableGlowCyan
        for (p in animator.particles) {
            if (p.s < 0f || p.s > animator.path.totalLength || p.alpha <= 0.02f) continue
            val (refPos, refNorm) = animator.path.sampleAtDistance(p.s)
            val wobble = sin(p.phase) * p.wobbleAmpRef * strokeScale
            val center = pt(refPos.x + refNorm.x * wobble, refPos.y + refNorm.y * wobble)
            val glowR = (p.radiusRef * 2.35f * scale * strokeScale).coerceAtLeast(2.4f)
            val a = p.alpha.coerceIn(0f, 1f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = a),
                        particleTint.copy(alpha = a * 0.68f),
                        haloTint.copy(alpha = a * 0.24f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = glowR
                ),
                radius = glowR,
                center = center
            )
        }
    }
}

private fun DrawScope.drawStudioVolumetricClouds(
    pt: (Float, Float) -> Offset,
    scale: Float,
    cloudFactor: Float,
    driftPhase: Float
) {
    val driftPx = sin(driftPhase) * 11f
    val driftPy = cos(driftPhase * 0.7f) * 2.2f

    // Posicionadas no céu livre acima do teto e à direita/abaixo dos cartões flutuantes, sem sobrepor texto!
    val formations = listOf(
        Triple(Offset(260f + driftPx, 222f + driftPy), 1.08f, (cloudFactor / 0.58f).coerceIn(0f, 1f)),
        Triple(Offset(196f - driftPx * 0.65f, 236f - driftPy * 0.4f), 0.86f, ((cloudFactor - 0.22f) / 0.52f).coerceIn(0f, 1f)),
        Triple(Offset(488f + driftPx * 0.55f, 246f + driftPy * 0.5f), 0.90f, ((cloudFactor - 0.42f) / 0.48f).coerceIn(0f, 1f))
    )

    // Cores atmosféricas limpas padrão SolaX Cloud (branco-gelo iluminado no topo + base azul-ardósia suave, sem cinza escuro sujo!)
    val overcast = cloudFactor.coerceIn(0f, 1f)
    val cloudHighlight = Color(0xFFFFFFFF)
    val cloudBody = lerp(Color(0xFFEAF2FA), Color(0xFFD2DFEE), overcast)
    val cloudUnder = lerp(Color(0xFFC4D5E8), Color(0xFF9EB3CC), overcast)

    val lobes = listOf(
        Triple(-0.98f, 0.16f, 0.80f),
        Triple(-0.44f, -0.16f, 1.06f),
        Triple(0.22f, -0.22f, 1.15f),
        Triple(0.90f, 0.14f, 0.84f),
        Triple(-0.10f, 0.18f, 0.96f),
        Triple(0.46f, 0.18f, 0.90f)
    )

    for ((anchorRef, mul, vis) in formations) {
        if (vis <= 0.02f) continue
        val c = pt(anchorRef.x, anchorRef.y)
        val r = 27f * scale * mul * (0.86f + 0.14f * vis)
        val alpha = (vis * 0.90f).coerceIn(0f, 0.92f)

        // 1. Sombra inferior horizontal macia (base plana de cumulus)
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    cloudUnder.copy(alpha = alpha * 0.55f),
                    cloudUnder.copy(alpha = alpha * 0.22f),
                    Color.Transparent
                ),
                center = Offset(c.x, c.y + r * 0.34f),
                radius = r * 1.95f
            ),
            topLeft = Offset(c.x - r * 1.95f, c.y - r * 0.12f),
            size = Size(r * 3.90f, r * 0.95f)
        )

        // 2. Corpo intermediário macio azul-gelo da nuvem
        for ((ox, oy, rr) in lobes) {
            val lobeCenter = Offset(c.x + ox * r, c.y + oy * r)
            val rad = r * rr * 1.06f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cloudBody.copy(alpha = alpha * 0.78f),
                        cloudBody.copy(alpha = alpha * 0.38f),
                        Color.Transparent
                    ),
                    center = lobeCenter,
                    radius = rad
                ),
                radius = rad,
                center = lobeCenter
            )
        }

        // 3. Cúpulas superiores brancas iluminadas dando volume 3D limpo
        for ((ox, oy, rr) in lobes.take(4)) {
            val topCenter = Offset(c.x + ox * r * 0.90f, c.y + (oy - 0.15f) * r)
            val rad = r * rr * 0.92f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        cloudHighlight.copy(alpha = alpha * 0.88f),
                        cloudHighlight.copy(alpha = alpha * 0.42f),
                        Color.Transparent
                    ),
                    center = topCenter,
                    radius = rad
                ),
                radius = rad,
                center = topCenter
            )
        }
    }
}

private fun DrawScope.drawCalloutPointerLines(
    pt: (Float, Float) -> Offset,
    scale: Float,
    online: Boolean,
    batteryAlertColor: Color?,
    solarAlertColor: Color?
) {
    val batLineCol = when {
        batteryAlertColor != null -> batteryAlertColor
        online -> SolaxTeal
        else -> OfflineBadgeText
    }
    val batStart = pt(105f, 336f)
    val batEnd = pt(105f, 438f)
    drawLine(
        color = batLineCol.copy(alpha = 0.85f),
        start = batStart,
        end = batEnd,
        strokeWidth = 1.6f * scale,
        cap = StrokeCap.Round
    )
    drawCircle(color = Color.White, radius = 4.2f * scale, center = batEnd)
    drawCircle(color = batLineCol, radius = 2.5f * scale, center = batEnd)

    val solarLineCol = when {
        solarAlertColor != null -> solarAlertColor
        online -> CableBlue
        else -> OfflineBadgeText
    }
    val solStart = pt(386f, 258f)
    val solEnd = pt(352f, 303f)
    drawLine(
        color = solarLineCol.copy(alpha = 0.85f),
        start = solStart,
        end = solEnd,
        strokeWidth = 1.6f * scale,
        cap = StrokeCap.Round
    )
    drawCircle(color = Color.White, radius = 4.2f * scale, center = solEnd)
    drawCircle(color = solarLineCol, radius = 2.5f * scale, center = solEnd)
}

@Composable
fun SolarPanels3DHero(
    online: Boolean,
    pvPowerWatts: Float,
    installedSolarWatts: Float,
    alertTone: AlertTone = AlertTone.NONE,
    modifier: Modifier = Modifier
) {
    val genRatio by animateFloatAsState(
        targetValue = if (!online) 0f else (pvPowerWatts / installedSolarWatts.coerceAtLeast(50f)).coerceIn(0f, 1f),
        animationSpec = tween(700),
        label = "solarHeroRatio"
    )
    val infinite = rememberInfiniteTransition(label = "solarHeroShimmer")
    val shimmer by infinite.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerSweep"
    )
    val alertColor = alertTone.toAttentionColor()

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        val horizonY = h * 0.48f
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Transparent, Color(0xFFDCEBFA).copy(alpha = 0.72f), Color(0xFFEAF3FC)),
                startY = horizonY,
                endY = h
            ),
            topLeft = Offset(0f, horizonY),
            size = Size(w, h - horizonY)
        )
        val gridCol = Color.White.copy(alpha = 0.65f)
        for (i in -4..6) {
            val topX = w * 0.5f + i * (w * 0.11f)
            val botX = w * 0.5f + i * (w * 0.28f)
            drawLine(gridCol, Offset(topX, horizonY), Offset(botX, h), strokeWidth = 1.6f)
        }
        for (j in 1..4) {
            val t = j / 4.5f
            val y = horizonY + (h - horizonY) * (t * t)
            drawLine(gridCol, Offset(0f, y), Offset(w, y), strokeWidth = 1.5f)
        }

        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF64748B).copy(alpha = 0.28f), Color.Transparent),
                center = Offset(w * 0.53f, h * 0.74f),
                radius = w * 0.22f
            ),
            topLeft = Offset(w * 0.34f, h * 0.68f),
            size = Size(w * 0.38f, h * 0.11f)
        )

        drawStandingSolarModule(
            left = w * 0.45f,
            top = h * 0.16f,
            panelW = w * 0.165f,
            panelH = h * 0.53f,
            skewY = h * 0.02f,
            genRatio = genRatio * 0.85f,
            shimmerPos = shimmer,
            alertColor = alertColor
        )

        drawStandingSolarModule(
            left = w * 0.355f,
            top = h * 0.13f,
            panelW = w * 0.185f,
            panelH = h * 0.58f,
            skewY = -h * 0.025f,
            genRatio = genRatio,
            shimmerPos = shimmer,
            alertColor = alertColor
        )
    }
}

private fun DrawScope.drawStandingSolarModule(
    left: Float,
    top: Float,
    panelW: Float,
    panelH: Float,
    skewY: Float,
    genRatio: Float,
    shimmerPos: Float,
    alertColor: Color?
) {
    val right = left + panelW
    val topRightY = top + skewY
    val botLeftY = top + panelH
    val botRightY = topRightY + panelH
    val depth = panelW * 0.055f

    val sideFrame = Path().apply {
        moveTo(right, topRightY)
        lineTo(right + depth, topRightY + depth * 0.35f)
        lineTo(right + depth, botRightY + depth * 0.35f)
        lineTo(right, botRightY)
        close()
    }
    drawPath(sideFrame, Color(0xFFB8C4D4))

    val frontFrame = Path().apply {
        moveTo(left, top)
        lineTo(right, topRightY)
        lineTo(right, botRightY)
        lineTo(left, botLeftY)
        close()
    }
    drawPath(frontFrame, Color(0xFFE2E8F0))
    drawPath(frontFrame, alertColor ?: Color(0xFF94A3B8), style = Stroke(width = if (alertColor != null) 2.2f else 1.5f))

    val pad = panelW * 0.045f
    val l2 = left + pad
    val r2 = right - pad
    val tlY = top + pad
    val trY = topRightY + pad
    val blY = botLeftY - pad
    val brY = botRightY - pad

    val cellsPath = Path().apply {
        moveTo(l2, tlY)
        lineTo(r2, trY)
        lineTo(r2, brY)
        lineTo(l2, blY)
        close()
    }
    val cellBlueTop = alertColor?.copy(alpha = 0.85f) ?: Color(
        red = 0.22f + 0.08f * genRatio,
        green = 0.36f + 0.14f * genRatio,
        blue = 0.62f + 0.18f * genRatio
    )
    val cellBlueBot = if (alertColor != null) lerp(alertColor, Color.Black, 0.35f) else Color(0.16f, 0.27f, 0.48f)

    clipPath(cellsPath) {
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(cellBlueTop, cellBlueBot),
                start = Offset(l2, tlY),
                end = Offset(r2, brY)
            ),
            topLeft = Offset(left, min(top, topRightY)),
            size = Size(panelW, panelH + abs(skewY) + 10f)
        )

        val cols = 6
        val rows = 10
        val gridColor = Color.White.copy(alpha = 0.42f)
        for (c in 1 until cols) {
            val fx = c.toFloat() / cols
            val x = l2 + (r2 - l2) * fx
            val y0 = tlY + (trY - tlY) * fx
            val y1 = blY + (brY - blY) * fx
            drawLine(gridColor, Offset(x, y0), Offset(x, y1), strokeWidth = 1.0f)
        }
        for (r in 1 until rows) {
            val fy = r.toFloat() / rows
            val yL = tlY + (blY - tlY) * fy
            val yR = trY + (brY - trY) * fy
            drawLine(gridColor, Offset(l2, yL), Offset(r2, yR), strokeWidth = 1.0f)
        }

        if (genRatio > 0.05f) {
            val sx = l2 + (r2 - l2) * shimmerPos
            drawLine(
                color = Color.White.copy(alpha = 0.30f * genRatio),
                start = Offset(sx - panelW * 0.2f, tlY),
                end = Offset(sx + panelW * 0.2f, brY),
                strokeWidth = panelW * 0.24f
            )
        }
    }
}

@Composable
fun BatteryPack3DHero(
    online: Boolean,
    socPercent: Float,
    tempCelsius: Float,
    alertTone: AlertTone = AlertTone.NONE,
    modifier: Modifier = Modifier
) {
    val animSoc by animateFloatAsState(
        targetValue = if (online) socPercent.coerceIn(0f, 100f) else 0f,
        animationSpec = tween(700),
        label = "batHeroSoc"
    )
    val animTemp by animateFloatAsState(
        targetValue = if (online) tempCelsius.coerceIn(0f, 60f) else 20f,
        animationSpec = tween(700),
        label = "batHeroTemp"
    )
    val alertColor = alertTone.toAttentionColor()
    val accentCol = alertColor ?: SolaxTeal

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        val shadowPath = Path().apply {
            moveTo(w * 0.72f, h * 0.88f)
            lineTo(w * 0.98f, h * 0.68f)
            lineTo(w * 0.98f, h * 0.88f)
            close()
        }
        drawPath(
            path = shadowPath,
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFF94A3B8).copy(alpha = 0.24f), Color.Transparent),
                startX = w * 0.72f,
                endX = w * 0.98f
            )
        )

        val boxLeft = w * 0.12f
        val boxTop = h * 0.07f
        val boxW = w * 0.64f
        val boxH = h * 0.82f

        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color(0xFFE6ECF4), Color(0xFFF9FBFD), Color.White, Color(0xFFE9EFF7)),
                startX = boxLeft,
                endX = boxLeft + boxW
            ),
            topLeft = Offset(boxLeft, boxTop),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(10f, 10f)
        )
        drawRoundRect(
            color = alertColor ?: Color(0xFFD5DFEC),
            topLeft = Offset(boxLeft, boxTop),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(10f, 10f),
            style = Stroke(width = if (alertColor != null) 2.2f else 1.5f)
        )

        val grooveY = boxTop + boxH * 0.085f
        drawLine(Color(0xFFCBD5E1), Offset(boxLeft + 3f, grooveY), Offset(boxLeft + boxW - 3f, grooveY), strokeWidth = 2.0f)

        val ledLeft = boxLeft + boxW - 10f
        val ledTop = grooveY + 14f
        val ledH = boxH * 0.76f
        drawRoundRect(Color(0xFFE2E8F0), Offset(ledLeft, ledTop), Size(4f, ledH), CornerRadius(2f, 2f))
        if (online && (animSoc > 0f || alertColor != null)) {
            val fh = ledH * (animSoc / 100f).coerceAtLeast(if (alertColor != null) 0.15f else 0f)
            drawRoundRect(accentCol, Offset(ledLeft, ledTop + ledH - fh), Size(4f, fh), CornerRadius(2f, 2f))
        }

        val cx = boxLeft + boxW * 0.5f
        val cy = boxTop + boxH * 0.48f
        val bw = boxW * 0.16f
        val bh = boxH * 0.22f
        val boltPath = Path().apply {
            moveTo(cx + bw * 0.15f, cy - bh * 0.5f)
            lineTo(cx - bw * 0.45f, cy + bh * 0.06f)
            lineTo(cx - bw * 0.04f, cy + bh * 0.06f)
            lineTo(cx - bw * 0.20f, cy + bh * 0.5f)
            lineTo(cx + bw * 0.45f, cy - bh * 0.06f)
            lineTo(cx + bw * 0.04f, cy - bh * 0.06f)
            close()
        }
        drawPath(boltPath, color = (alertColor ?: NavyPrimary).copy(alpha = 0.85f))
        if (online && animSoc > 1f) {
            clipPath(boltPath) {
                val fillTop = (cy + bh * 0.5f) - bh * (animSoc / 100f)
                drawRect(accentCol, Offset(cx - bw, fillTop), Size(bw * 2f, bh))
            }
        }

        val thX = boxLeft + boxW + w * 0.11f
        val thTop = boxTop + boxH * 0.22f
        val thH = boxH * 0.52f
        drawRoundRect(Color(0xFFE2E8F0), Offset(thX - 5f, thTop), Size(10f, thH), CornerRadius(5f, 5f))
        val tempNorm = ((animTemp - 10f) / 40f).coerceIn(0.12f, 1f)
        val tempColor = when {
            animTemp >= 44f -> AlertErrorText
            animTemp >= 34f -> AlertWarnText
            else -> accentCol
        }
        val mercuryH = thH * tempNorm
        drawRoundRect(if (online) tempColor else Color(0xFF94A3B8), Offset(thX - 3.5f, thTop + thH - mercuryH), Size(7f, mercuryH), CornerRadius(3.5f, 3.5f))
        drawCircle(if (online) tempColor else Color(0xFF94A3B8), radius = 8.5f, center = Offset(thX, thTop + thH + 3f))
    }
}
