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
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import br.senai.tcc.telemetriafv.R
import br.senai.tcc.telemetriafv.data.AlertTone
import br.senai.tcc.telemetriafv.data.AmarokSceneLogic
import br.senai.tcc.telemetriafv.data.CableFlowMetrics
import br.senai.tcc.telemetriafv.data.LocalWeather
import br.senai.tcc.telemetriafv.data.PtBrFormat
import br.senai.tcc.telemetriafv.data.TelemetryReading
import br.senai.tcc.telemetriafv.ui.theme.CableBlue
import br.senai.tcc.telemetriafv.ui.theme.CableGlowCyan
import br.senai.tcc.telemetriafv.ui.theme.LocalSolaxPalette
import br.senai.tcc.telemetriafv.ui.theme.OfflineBadgeText
import br.senai.tcc.telemetriafv.ui.theme.SolaxPalette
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

private fun AlertTone.toAttentionColor(palette: SolaxPalette): Color? = when (this) {
    AlertTone.ERROR -> palette.alertErrorText
    AlertTone.WARN -> palette.alertWarnText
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

/**
 * Pool sem alocação por frame para gotas de chuva, flocos e ondas de respingo sobre a Amarok e solo.
 */
private class WeatherParticleEngine(seed: Int = 707) {
    private val rng = Random(seed)

    class Drop(
        var xNorm: Float,
        var yNorm: Float,
        val speedMul: Float,
        val lengthFactor: Float,
        val depthLayer: Int, // 0 = fundo, 1 = frente
        val phase: Float
    )

    class Ripple(
        val refX: Float,
        val refY: Float,
        var progress: Float,
        val speed: Float,
        val maxRadiusRef: Float
    )

    val drops: Array<Drop> = Array(86) { idx ->
        Drop(
            xNorm = ((idx * 0.618034f) % 1f),
            yNorm = ((idx * 0.381966f + rng.nextFloat() * 0.12f) % 1f),
            speedMul = 0.78f + rng.nextFloat() * 0.52f,
            lengthFactor = 0.72f + rng.nextFloat() * 0.64f,
            depthLayer = if (idx % 3 == 0) 0 else 1,
            phase = rng.nextFloat() * 6.28f
        )
    }

    // Ondas de impacto de gotas na placa solar, capô e solo molhado ao redor da Amarok
    private val rippleAnchors = arrayOf(
        Offset(308f, 326f), // Placa solar centro
        Offset(348f, 314f), // Placa solar direita
        Offset(266f, 338f), // Placa solar esquerda
        Offset(162f, 444f), // Capô dianteiro
        Offset(92f, 594f),  // Piso molhado dianteiro esquerdo
        Offset(172f, 622f), // Piso molhado dianteiro
        Offset(298f, 578f), // Piso lateral
        Offset(396f, 536f), // Piso traseiro lateral
        Offset(466f, 526f), // Piso roda traseira
        Offset(338f, 608f)  // Piso inferior central
    )

    val ripples: Array<Ripple> = Array(rippleAnchors.size) { idx ->
        val anchor = rippleAnchors[idx]
        Ripple(
            refX = anchor.x,
            refY = anchor.y,
            progress = (idx * 0.23f) % 1f,
            speed = 0.95f + rng.nextFloat() * 0.65f,
            maxRadiusRef = if (idx < 4) 6.5f else 13.5f
        )
    }

    fun step(dtSec: Float, rainIntensity: Float, isSnow: Boolean, windFactor: Float) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        val fallSpeed = when {
            isSnow -> 0.24f
            else -> 0.95f + 0.95f * rainIntensity
        }
        val driftX = if (isSnow) 0.05f else -(0.12f + 0.22f * windFactor)

        for (d in drops) {
            d.yNorm += fallSpeed * d.speedMul * dt
            d.xNorm += driftX * d.speedMul * dt
            if (d.yNorm > 1.08f) {
                d.yNorm -= 1.16f
                d.xNorm = rng.nextFloat()
            }
            if (d.xNorm < -0.10f) d.xNorm += 1.20f
            if (d.xNorm > 1.10f) d.xNorm -= 1.20f
        }

        if (rainIntensity > 0.05f) {
            for (r in ripples) {
                r.progress += dt * r.speed * (0.7f + 0.6f * rainIntensity)
                if (r.progress >= 1f) {
                    r.progress -= 1f
                }
            }
        }
    }
}

// Par duplo de cabos da Placa Solar -> Controladora MPPT (terminais direitos 376 e 370)
internal val CABLE_PV_INNER_RAW = listOf(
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

internal val CABLE_PV_OUTER_RAW = listOf(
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

// Par duplo coerente de cabos da Controladora MPPT -> Bateria 12V (terminais esquerdos 364.5 e 358.5 -> bornes + e -)
internal val CABLE_BAT_INNER_RAW = listOf(
    Offset(364.5f, 480.5f),
    Offset(364.5f, 498.5f),
    Offset(357.5f, 504.5f),
    Offset(281.5f, 539.0f),
    Offset(274.5f, 535.5f),
    Offset(267.5f, 515.0f),
    Offset(259.5f, 495.0f),
    Offset(251.5f, 483.0f),
    Offset(238.5f, 472.0f),
    Offset(196.5f, 453.5f),
    Offset(146.5f, 431.5f),
    Offset(135.5f, 432.0f),
    Offset(125.0f, 437.5f)
)

internal val CABLE_BAT_OUTER_RAW = listOf(
    Offset(358.5f, 483.5f),
    Offset(358.5f, 504.5f),
    Offset(351.5f, 510.5f),
    Offset(278.5f, 545.0f),
    Offset(270.0f, 540.5f),
    Offset(262.0f, 519.5f),
    Offset(254.0f, 499.5f),
    Offset(246.0f, 487.5f),
    Offset(233.0f, 476.5f),
    Offset(191.5f, 458.5f),
    Offset(142.5f, 437.0f),
    Offset(131.5f, 437.5f),
    Offset(118.5f, 443.0f)
)

/**
 * Cena interativa da Volkswagen Amarok baseada na imagem isométrica oficial em corte:
 * - Par duplo de cabos tanto do Painel -> MPPT quanto do MPPT -> Bateria, seguindo a curva do `SocBarAnimator`;
 * - Ambiente atmosférico reativo ao clima local real (chuva, chuva forte, trovoada com raios, neblina, noite, sol);
 * - Nuvens volumétricas que escurecem fortemente em locais 100% cobertos ou clima nublado/tempestade;
 * - Indicador do clima atual no canto inferior direito (perto da Amarok).
 */
@Composable
fun AmarokSolar3DScene(
    online: Boolean,
    reading: TelemetryReading?,
    installedSolarWatts: Float,
    weather: LocalWeather = LocalWeather(),
    onOpenSolar: () -> Unit = {},
    onOpenBattery: () -> Unit = {},
    onOpenDevices: () -> Unit = {},
    onWeatherClick: () -> Unit = {},
    showCallouts: Boolean = true,
    showWeatherBadge: Boolean = true,
    modifier: Modifier = Modifier
) {
    val palette = LocalSolaxPalette.current
    val amarokBitmap = ImageBitmap.imageResource(id = R.drawable.amarok_solar_cutaway)
    val batteryReliefBitmap = ImageBitmap.imageResource(id = R.drawable.amarok_battery_relief)

    val metrics = remember(online, reading, installedSolarWatts, weather) {
        AmarokSceneLogic.computeSceneMetrics(
            online = online,
            reading = reading,
            installedSolarWatts = installedSolarWatts.toDouble(),
            weather = weather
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
    val smoothCloudDarkness by animateFloatAsState(
        targetValue = metrics.cloudDarkness,
        animationSpec = tween(750),
        label = "cloudDarkness"
    )
    val smoothRainIntensity by animateFloatAsState(
        targetValue = metrics.rainIntensity,
        animationSpec = tween(650),
        label = "rainIntensity"
    )
    val smoothWetness by animateFloatAsState(
        targetValue = metrics.wetSurfaceIntensity,
        animationSpec = tween(700),
        label = "wetSurface"
    )
    val smoothFog by animateFloatAsState(
        targetValue = if (metrics.isFoggy) 1f else 0f,
        animationSpec = tween(700),
        label = "fogFactor"
    )
    val smoothNight by animateFloatAsState(
        targetValue = if (metrics.isNight) 1f else 0f,
        animationSpec = tween(700),
        label = "nightFactor"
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
    val batInnerAnim = remember {
        CableChannelAnimator(PrecomputedCablePath(CABLE_BAT_INNER_RAW), seed = 303).apply {
            seedInitial(metrics.batteryCableFlow, countScale = 0.54f)
        }
    }
    val batOuterAnim = remember {
        CableChannelAnimator(PrecomputedCablePath(CABLE_BAT_OUTER_RAW), seed = 404).apply {
            seedInitial(metrics.batteryCableFlow, countScale = 0.54f)
        }
    }
    val weatherEngine = remember { WeatherParticleEngine(seed = 707) }

    val latestMetrics by rememberUpdatedState(metrics)
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(
        online,
        metrics.pvCableFlow.hasCurrent,
        metrics.batteryCableFlow.hasCurrent,
        metrics.rainIntensity,
        metrics.isThunderstorm,
        metrics.isSnowy,
        metrics.isFoggy,
        metrics.attention
    ) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nowNanos

                val cur = latestMetrics
                pvInnerAnim.step(dt, cur.pvCableFlow, countScale = 0.52f)
                pvOuterAnim.step(dt, cur.pvCableFlow, countScale = 0.52f)
                batInnerAnim.step(dt, cur.batteryCableFlow, countScale = 0.54f)
                batOuterAnim.step(dt, cur.batteryCableFlow, countScale = 0.54f)
                if (cur.rainIntensity > 0.01f || cur.isSnowy) {
                    weatherEngine.step(dt, cur.rainIntensity, cur.isSnowy, cur.windFactor)
                }
                frameTick = nowNanos
            }
            val cur = latestMetrics
            val anyParticlesLeft = pvInnerAnim.particles.isNotEmpty() ||
                pvOuterAnim.particles.isNotEmpty() ||
                batInnerAnim.particles.isNotEmpty() ||
                batOuterAnim.particles.isNotEmpty()
            val hasAnyAlert = cur.attention.batteryTone != AlertTone.NONE ||
                cur.attention.solarTone != AlertTone.NONE ||
                cur.attention.controllerTone != AlertTone.NONE
            val hasActiveWeatherMotion = cur.rainIntensity > 0.01f ||
                cur.isThunderstorm ||
                cur.isSnowy ||
                cur.isFoggy
            if (!cur.pvCableFlow.hasCurrent &&
                !cur.batteryCableFlow.hasCurrent &&
                !anyParticlesLeft &&
                !hasAnyAlert &&
                !hasActiveWeatherMotion &&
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
        animationSpec = infiniteRepeatable(tween(9800, easing = LinearEasing), RepeatMode.Restart),
        label = "cloudDrift"
    )
    val solarSweepRaw by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "solarGlintSweep"
    )
    val solarSweep = -0.26f + ((solarSweepRaw + 0.46f) % 1f) * 1.52f
    val alertPulse by infinite.animateFloat(
        initialValue = 0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing), RepeatMode.Reverse),
        label = "alertPulse"
    )

    val batteryAlertColor = metrics.attention.batteryTone.toAttentionColor(palette)
    val solarAlertColor = metrics.attention.solarTone.toAttentionColor(palette)
    val controllerAlertColor = metrics.attention.controllerTone.toAttentionColor(palette)
    val pvCableAlertColor = metrics.attention.pvCableTone.toAttentionColor(palette)
    val batCableAlertColor = metrics.attention.batteryCableTone.toAttentionColor(palette)

    val thunderCycle by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(3400, easing = LinearEasing), RepeatMode.Restart),
        label = "thunderCycle"
    )

    val isInspection = LocalInspectionMode.current
    // Envelope realista de relâmpago em rajadas durante a tempestade (e visível em Previews estáticos)
    val lightningFlash = when {
        !metrics.isThunderstorm -> 0f
        isInspection -> 0.94f
        thunderCycle in 0f..0.11f -> {
            val t = thunderCycle / 0.11f
            (0.96f * cos(t * (PI.toFloat() * 0.5f))).coerceIn(0f, 1f)
        }
        thunderCycle in 0.15f..0.24f -> {
            val t = (thunderCycle - 0.15f) / 0.09f
            (0.80f * sin(t * PI.toFloat())).coerceIn(0f, 1f)
        }
        thunderCycle in 0.58f..0.68f -> {
            val t = (thunderCycle - 0.58f) / 0.10f
            (0.75f * sin(t * PI.toFloat())).coerceIn(0f, 1f)
        }
        else -> 0f
    }
    val secondaryBoltActive = metrics.isThunderstorm && thunderCycle in 0.62f..0.72f

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val boxW = maxWidth.value.coerceAtLeast(1f)
        val boxH = maxHeight.value.coerceAtLeast(1f)
        val scaleDp = min(boxW / REF_IMG_W, boxH / REF_IMG_H)
        val imgLeftDp = (boxW - REF_IMG_W * scaleDp) * 0.5f
        val imgTopDp = (boxH - REF_IMG_H * scaleDp) * 0.5f

        val isDarkTheme = palette.isDark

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
                            ox in 220f..400f && oy in 280f..370f -> onOpenSolar()
                            ox in 70f..142f && oy in 426f..494f -> onOpenBattery()
                            ox in 344f..396f && oy in 440f..492f -> onOpenDevices()
                        }
                    }
                }
        ) {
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

            // 0. Atmosfera climática de fundo + asfalto molhado + estrelas/lua + relâmpagos ao fundo
            drawWeatherEnvironmentBackdrop(
                pt = ::pt,
                scale = scale,
                isDarkTheme = isDarkTheme,
                cloudFactor = smoothCloudFactor,
                cloudDarkness = smoothCloudDarkness,
                wetSurface = smoothWetness,
                nightFactor = smoothNight,
                lightningFlash = lightningFlash,
                secondaryBolt = secondaryBoltActive
            )

            // Chuva de fundo (camada distante atrás da Amarok)
            if (smoothRainIntensity > 0.02f || metrics.isSnowy) {
                drawPrecipitationLayer(
                    engine = weatherEngine,
                    scale = scale,
                    layerFilter = 0,
                    rainIntensity = smoothRainIntensity,
                    isSnow = metrics.isSnowy,
                    windFactor = metrics.windFactor,
                    isDarkTheme = isDarkTheme
                )
            }

            // 1. Imagem base em corte da Volkswagen Amarok (com recorte sub-pixel sem halo branco)
            drawImage(
                image = amarokBitmap,
                dstOffset = IntOffset(leftX.roundToInt(), topY.roundToInt()),
                dstSize = IntSize(drawW.roundToInt().coerceAtLeast(1), drawH.roundToInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.High
            )

            // 2. Iluminação ambiental sobre a carroceria (Sol OU sombra nublada/tempestade + faróis LED em chuva/noite)
            if (smoothReflection > 0.04f && smoothRainIntensity < 0.5f && smoothNight < 0.5f) {
                drawStrongSunlightSkyGlow(::pt, scale, smoothReflection)
            }

            if (smoothCloudFactor > 0.18f) {
                val shadowStrength = (0.10f + 0.18f * smoothCloudDarkness) * smoothCloudFactor
                val roofCenter = pt(302f, 355f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF1E293B).copy(alpha = shadowStrength),
                            Color.Transparent
                        ),
                        center = roofCenter,
                        radius = 195f * scale
                    ),
                    radius = 195f * scale,
                    center = roofCenter
                )
            }

            // Clarão azul-elétrico instantâneo na carroceria/vidros durante trovoada
            if (lightningFlash > 0.05f) {
                val hoodGlint = pt(265f, 355f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFE0F2FE).copy(alpha = 0.28f * lightningFlash),
                            Color(0xFF93C5FD).copy(alpha = 0.12f * lightningFlash),
                            Color.Transparent
                        ),
                        center = hoodGlint,
                        radius = 190f * scale
                    ),
                    radius = 190f * scale,
                    center = hoodGlint
                )
            }

            // Faróis DRL/LED e lanterna traseira acesos em noite, chuva forte, trovoada ou neblina
            val headlightsFactor = max(
                smoothNight,
                max(if (metrics.isThunderstorm) 0.92f else 0f, max((smoothRainIntensity - 0.30f) * 1.2f, smoothFog * 0.8f))
            ).coerceIn(0f, 1f)
            if (headlightsFactor > 0.05f) {
                drawVehicleLights(::pt, scale, headlightsFactor)
            }

            // 3. Reflexo Solar Dinâmico na Placa Fotovoltaica + Cor de Atenção se houver erro FV
            drawSolarPanelReflectionAndAlert(
                pt = ::pt,
                scale = scale,
                reflectionIntensity = smoothReflection,
                sweepPhase = solarSweep,
                lightningFlash = lightningFlash,
                alertColor = solarAlertColor,
                alertPulse = alertPulse
            )

            // 4. Controladora MPPT na cabine em corte
            drawMpptControllerOverlay(
                pt = ::pt,
                scale = scale,
                online = online,
                isCharging = metrics.pvCableFlow.hasCurrent || metrics.batteryCableFlow.hasCurrent,
                alertColor = controllerAlertColor,
                alertPulse = alertPulse
            )

            // 5. Bateria 12V no cofre do motor subindo de nível (0%..100%) com relevo 3D real
            drawIsometricBatteryLevelAndAlert(
                pt = ::pt,
                scale = scale,
                online = online,
                socFraction = smoothSocFrac,
                batteryReliefBitmap = batteryReliefBitmap,
                alertColor = batteryAlertColor,
                alertPulse = alertPulse
            )

            // 6. Quatro Cabos Reativos Coerentes (2 Painel -> MPPT e 2 MPPT -> Bateria)
            drawReactiveCableChannel(
                pt = ::pt,
                scale = scale,
                animator = pvInnerAnim,
                flow = metrics.pvCableFlow,
                alertColor = pvCableAlertColor,
                strokeScale = 0.88f,
                isDarkTheme = isDarkTheme
            )
            drawReactiveCableChannel(
                pt = ::pt,
                scale = scale,
                animator = pvOuterAnim,
                flow = metrics.pvCableFlow,
                alertColor = pvCableAlertColor,
                strokeScale = 0.88f,
                isDarkTheme = isDarkTheme
            )
            drawReactiveCableChannel(
                pt = ::pt,
                scale = scale,
                animator = batInnerAnim,
                flow = metrics.batteryCableFlow,
                alertColor = batCableAlertColor,
                strokeScale = 0.88f,
                isDarkTheme = isDarkTheme
            )
            drawReactiveCableChannel(
                pt = ::pt,
                scale = scale,
                animator = batOuterAnim,
                flow = metrics.batteryCableFlow,
                alertColor = batCableAlertColor,
                strokeScale = 0.88f,
                isDarkTheme = isDarkTheme
            )

            // Ondas de impacto das gotas de chuva na placa solar, capô e solo molhado
            if (smoothRainIntensity > 0.08f) {
                drawRainRipples(
                    pt = ::pt,
                    scale = scale,
                    engine = weatherEngine,
                    rainIntensity = smoothRainIntensity,
                    isDarkTheme = isDarkTheme
                )
            }

            // 7. Nuvens Volumétricas de Alto Contraste que escurecem conforme cobertura/clima!
            if (smoothCloudFactor > 0.02f) {
                drawWeatherReactiveClouds(
                    pt = ::pt,
                    scale = scale,
                    cloudFactor = smoothCloudFactor,
                    cloudDarkness = smoothCloudDarkness,
                    driftPhase = cloudDrift,
                    lightningFlash = lightningFlash,
                    isDarkTheme = isDarkTheme
                )
            }

            // Raios ramificados descendo das nuvens de tempestade em primeiro plano atmosférico
            if (lightningFlash > 0.03f) {
                drawThunderstormBolts(
                    pt = ::pt,
                    scale = scale,
                    lightningFlash = lightningFlash,
                    secondaryBolt = secondaryBoltActive
                )
            }

            // 8. Camada frontal de Chuva / Granizo / Neblina envolvendo o veículo
            if (smoothRainIntensity > 0.02f || metrics.isSnowy) {
                drawPrecipitationLayer(
                    engine = weatherEngine,
                    scale = scale,
                    layerFilter = 1,
                    rainIntensity = smoothRainIntensity,
                    isSnow = metrics.isSnowy,
                    windFactor = metrics.windFactor,
                    isDarkTheme = isDarkTheme
                )
            }
            if (smoothFog > 0.04f) {
                drawAtmosphericFogLayers(
                    pt = ::pt,
                    scale = scale,
                    fogStrength = smoothFog,
                    driftPhase = cloudDrift,
                    isDarkTheme = isDarkTheme
                )
            }

            // 9. Linhas guias dos indicadores flutuantes ("Bateria >" e "Solar >")
            if (showCallouts) {
                drawCalloutPointerLines(
                    pt = ::pt,
                    scale = scale,
                    online = online,
                    batteryAlertColor = batteryAlertColor,
                    solarAlertColor = solarAlertColor,
                    isDarkTheme = isDarkTheme
                )
            }
        }

        // Cartões flutuantes "Bateria >" (esquerda) e "Solar >" (topo-direita)
        if (showCallouts) {
            FloatingSceneCallout(
                valueText = if (online && reading != null) PtBrFormat.intOrDash(reading.batteryPower) else "—",
                unitText = if (online && reading != null) "W" else "",
                label = "Bateria",
                highlightPercent = if (online && reading != null) "${PtBrFormat.dec(reading.batterySoc, 1)}%" else null,
                highlightColor = palette.teal,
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

        // Pílula do Clima Local no canto inferior direito (perto da Amarok)
        if (showWeatherBadge) {
            LocalWeatherCornerBadge(
                weather = weather,
                onClick = onWeatherClick,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 14.dp, bottom = 6.dp)
            )
        }
    }
}

private fun DrawScope.drawWeatherEnvironmentBackdrop(
    pt: (Float, Float) -> Offset,
    scale: Float,
    isDarkTheme: Boolean,
    cloudFactor: Float,
    cloudDarkness: Float,
    wetSurface: Float,
    nightFactor: Float,
    lightningFlash: Float,
    secondaryBolt: Boolean
) {
    val w = size.width
    val h = size.height

    // Escurecimento atmosférico superior conforme clima nublado/chuvoso/noturno
    val stormMood = (cloudFactor * cloudDarkness).coerceIn(0f, 1f)
    if (stormMood > 0.15f || nightFactor > 0.05f) {
        val topSkyTint = when {
            nightFactor > 0.5f -> Color(0xFF071120).copy(alpha = if (isDarkTheme) 0.58f else 0.72f * nightFactor)
            isDarkTheme -> Color(0xFF0B1524).copy(alpha = 0.50f * stormMood)
            else -> Color(0xFF334155).copy(alpha = 0.34f * stormMood)
        }
        val midSkyTint = when {
            nightFactor > 0.5f -> Color(0xFF0F213A).copy(alpha = if (isDarkTheme) 0.25f else 0.36f * nightFactor)
            isDarkTheme -> Color(0xFF162438).copy(alpha = 0.22f * stormMood)
            else -> Color(0xFF64748B).copy(alpha = 0.16f * stormMood)
        }
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.26f to topSkyTint.copy(alpha = topSkyTint.alpha * 0.82f),
                0.54f to midSkyTint,
                1.00f to Color.Transparent,
                startY = 0f,
                endY = h * 0.80f
            ),
            topLeft = Offset.Zero,
            size = Size(w, h * 0.80f)
        )
    }

    // Lua crescente e estrelas sutis no céu noturno limpo/parcialmente nublado
    if (nightFactor > 0.25f && cloudFactor < 0.85f) {
        val moonVis = nightFactor * (1f - cloudFactor * 0.8f).coerceIn(0f, 1f)
        val moonCenter = pt(474f, 224f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFEF08A).copy(alpha = 0.30f * moonVis), Color.Transparent),
                center = moonCenter,
                radius = 38f * scale
            ),
            radius = 38f * scale,
            center = moonCenter
        )
        drawCircle(Color(0xFFFEF9C3).copy(alpha = 0.88f * moonVis), radius = 11f * scale, center = moonCenter)
        drawCircle(
            color = if (isDarkTheme) Color(0xFF0C1829) else Color(0xFF283A52),
            radius = 9.5f * scale,
            center = Offset(moonCenter.x + 4.5f * scale, moonCenter.y - 3f * scale)
        )

        val starPositions = listOf(
            Offset(132f, 194f),
            Offset(186f, 212f),
            Offset(248f, 186f),
            Offset(312f, 202f),
            Offset(434f, 192f),
            Offset(518f, 218f)
        )
        for (sp in starPositions) {
            drawCircle(
                color = Color.White.copy(alpha = 0.65f * moonVis),
                radius = 1.4f * scale,
                center = pt(sp.x, sp.y)
            )
        }
    }

    // Asfalto/piso molhado refletivo sob a Amarok quando chovendo ou tempestade
    if (wetSurface > 0.04f) {
        val puddleCenter = pt(278f, 548f)
        val puddleCol = if (isDarkTheme) {
            Color(0xFF38BDF8).copy(alpha = 0.13f * wetSurface)
        } else {
            Color(0xFF475569).copy(alpha = 0.16f * wetSurface)
        }
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    puddleCol,
                    Color(0xFF64748B).copy(alpha = 0.08f * wetSurface),
                    Color.Transparent
                ),
                center = puddleCenter,
                radius = 250f * scale
            ),
            topLeft = pt(24f, 445f),
            size = Size(520f * scale, 195f * scale)
        )
        // Reflexo especular horizontal de pista molhada
        for (i in 0..2) {
            val sheenStart = pt(82f + i * 115f, 598f - i * 32f)
            val sheenEnd = pt(168f + i * 122f, 560f - i * 32f)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color(0xFFBAE6FD).copy(alpha = (if (isDarkTheme) 0.22f else 0.34f) * wetSurface),
                        Color.Transparent
                    ),
                    start = sheenStart,
                    end = sheenEnd
                ),
                start = sheenStart,
                end = sheenEnd,
                strokeWidth = 2.6f * scale,
                cap = StrokeCap.Round
            )
        }
    }

    // Clarão atmosférico de céu durante trovoada (os raios ramificados são desenhados emergindo da base das nuvens)
    if (lightningFlash > 0.03f) {
        drawRect(
            brush = Brush.verticalGradient(
                0.00f to Color.Transparent,
                0.20f to Color(0xFFE0F2FE).copy(alpha = 0.28f * lightningFlash),
                0.55f to Color(0xFFBAE6FD).copy(alpha = 0.12f * lightningFlash),
                1.00f to Color.Transparent,
                startY = 0f,
                endY = h * 0.74f
            ),
            topLeft = Offset.Zero,
            size = Size(w, h * 0.74f)
        )
    }
}

private fun DrawScope.drawThunderstormBolts(
    pt: (Float, Float) -> Offset,
    scale: Float,
    lightningFlash: Float,
    secondaryBolt: Boolean
) {
    val mainBoltPts = if (!secondaryBolt) {
        listOf(
            Offset(266f, 224f),
            Offset(253f, 244f),
            Offset(265f, 256f),
            Offset(246f, 282f),
            Offset(256f, 293f),
            Offset(239f, 320f)
        )
    } else {
        listOf(
            Offset(502f, 248f),
            Offset(489f, 269f),
            Offset(498f, 283f),
            Offset(480f, 308f),
            Offset(488f, 322f),
            Offset(472f, 346f)
        )
    }

    val branchPts = if (!secondaryBolt) {
        listOf(Offset(253f, 244f), Offset(234f, 263f), Offset(224f, 280f))
    } else {
        listOf(Offset(489f, 269f), Offset(510f, 288f), Offset(519f, 304f))
    }

    fun strokeBolt(pts: List<Offset>, coreWidth: Float) {
        val path = Path().apply {
            val p0 = pt(pts[0].x, pts[0].y)
            moveTo(p0.x, p0.y)
            for (i in 1 until pts.size) {
                val p = pt(pts[i].x, pts[i].y)
                lineTo(p.x, p.y)
            }
        }
        drawPath(
            path = path,
            color = Color(0xFF38BDF8).copy(alpha = 0.52f * lightningFlash),
            style = Stroke(width = coreWidth * 4.0f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = path,
            color = Color(0xFFFACC15).copy(alpha = 0.92f * lightningFlash),
            style = Stroke(width = coreWidth * 1.9f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.99f * lightningFlash),
            style = Stroke(width = coreWidth * 0.95f * scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    strokeBolt(mainBoltPts, coreWidth = 2.1f)
    strokeBolt(branchPts, coreWidth = 1.25f)

    // Fulgor elétrico na saída do raio na base da nuvem
    val origin = pt(mainBoltPts[0].x, mainBoltPts[0].y)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.85f * lightningFlash),
                Color(0xFFFEF08A).copy(alpha = 0.45f * lightningFlash),
                Color.Transparent
            ),
            center = origin,
            radius = 22f * scale
        ),
        radius = 22f * scale,
        center = origin
    )
}

private fun DrawScope.drawVehicleLights(
    pt: (Float, Float) -> Offset,
    scale: Float,
    intensity: Float
) {
    val leftHeadlight = pt(49f, 482f)
    val rightHeadlight = pt(151f, 531f)
    val tailLight = pt(555f, 388f)

    // Feixes dos faróis dianteiros projetados no piso à frente da Amarok
    for ((hl, beamEnd) in listOf(
        leftHeadlight to pt(8f, 522f),
        rightHeadlight to pt(86f, 594f)
    )) {
        val cone = Path().apply {
            moveTo(hl.x, hl.y)
            lineTo(beamEnd.x - 18f * scale, beamEnd.y - 8f * scale)
            lineTo(beamEnd.x + 22f * scale, beamEnd.y + 14f * scale)
            close()
        }
        drawPath(
            path = cone,
            brush = Brush.linearGradient(
                colors = listOf(
                    Color(0xFFFEF9C3).copy(alpha = 0.34f * intensity),
                    Color(0xFFBAE6FD).copy(alpha = 0.12f * intensity),
                    Color.Transparent
                ),
                start = hl,
                end = beamEnd
            )
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.90f * intensity),
                    Color(0xFFBAE6FD).copy(alpha = 0.45f * intensity),
                    Color.Transparent
                ),
                center = hl,
                radius = 16f * scale
            ),
            radius = 16f * scale,
            center = hl
        )
    }

    // Brilho rubi sutil da lanterna traseira
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                Color(0xFFEF4444).copy(alpha = 0.58f * intensity),
                Color.Transparent
            ),
            center = tailLight,
            radius = 15f * scale
        ),
        radius = 15f * scale,
        center = tailLight
    )
}

private fun DrawScope.drawPrecipitationLayer(
    engine: WeatherParticleEngine,
    scale: Float,
    layerFilter: Int,
    rainIntensity: Float,
    isSnow: Boolean,
    windFactor: Float,
    isDarkTheme: Boolean
) {
    val w = size.width
    val h = size.height
    val activeLimit = if (isSnow) 54 else (32 + (rainIntensity * 54f).roundToInt()).coerceIn(28, engine.drops.size)

    for (idx in 0 until activeLimit) {
        val d = engine.drops[idx]
        if (d.depthLayer != layerFilter) continue

        val x = d.xNorm * w
        val y = d.yNorm * h

        if (isSnow) {
            val sway = sin(d.phase + d.yNorm * 7f) * 5f * scale
            val r = (if (layerFilter == 1) 2.2f else 1.5f) * d.lengthFactor * scale
            drawCircle(
                color = Color(0xFFE0F2FE).copy(alpha = if (layerFilter == 1) 0.85f else 0.50f),
                radius = r,
                center = Offset(x + sway, y)
            )
        } else {
            val len = (if (layerFilter == 1) 17f else 11.5f) * scale * d.lengthFactor * (0.78f + 0.48f * rainIntensity)
            val dx = -len * (0.18f + 0.24f * windFactor)
            val dy = len
            val dropColor = if (isDarkTheme) {
                Color(0xFFBAE6FD).copy(alpha = (if (layerFilter == 1) 0.58f else 0.34f) * (0.55f + 0.45f * rainIntensity))
            } else {
                Color(0xFF2B5B8C).copy(alpha = (if (layerFilter == 1) 0.52f else 0.30f) * (0.55f + 0.45f * rainIntensity))
            }
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(Color.Transparent, dropColor),
                    start = Offset(x, y),
                    end = Offset(x + dx, y + dy)
                ),
                start = Offset(x, y),
                end = Offset(x + dx, y + dy),
                strokeWidth = (if (layerFilter == 1) 1.25f else 0.85f) * scale,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun DrawScope.drawRainRipples(
    pt: (Float, Float) -> Offset,
    scale: Float,
    engine: WeatherParticleEngine,
    rainIntensity: Float,
    isDarkTheme: Boolean
) {
    val baseCol = if (isDarkTheme) Color(0xFFBAE6FD) else Color(0xFF475569)
    for (r in engine.ripples) {
        val c = pt(r.refX, r.refY)
        val rx = (2.2f + r.progress * r.maxRadiusRef) * scale
        val ry = rx * 0.46f
        val alpha = (1f - r.progress) * 0.48f * rainIntensity
        if (alpha > 0.02f) {
            drawOval(
                color = baseCol.copy(alpha = alpha),
                topLeft = Offset(c.x - rx, c.y - ry),
                size = Size(rx * 2f, ry * 2f),
                style = Stroke(width = 1.15f * scale)
            )
        }
    }
}

private fun DrawScope.drawAtmosphericFogLayers(
    pt: (Float, Float) -> Offset,
    scale: Float,
    fogStrength: Float,
    driftPhase: Float,
    isDarkTheme: Boolean
) {
    val fogTint = if (isDarkTheme) Color(0xFF94A3B8) else Color(0xFFE2E8F0)
    val drift = sin(driftPhase) * 22f
    val bands = listOf(
        Triple(Offset(265f + drift, 515f), Size(540f, 110f), 0.36f),
        Triple(Offset(310f - drift * 0.8f, 425f), Size(490f, 95f), 0.26f)
    )
    for ((centerRef, szRef, baseAlpha) in bands) {
        val c = pt(centerRef.x, centerRef.y)
        val rw = szRef.width * scale
        val rh = szRef.height * scale
        drawOval(
            brush = Brush.radialGradient(
                colors = listOf(
                    fogTint.copy(alpha = baseAlpha * fogStrength),
                    fogTint.copy(alpha = baseAlpha * 0.45f * fogStrength),
                    Color.Transparent
                ),
                center = c,
                radius = rw * 0.5f
            ),
            topLeft = Offset(c.x - rw * 0.5f, c.y - rh * 0.5f),
            size = Size(rw, rh)
        )
    }
}

private fun DrawScope.drawStrongSunlightSkyGlow(
    pt: (Float, Float) -> Offset,
    scale: Float,
    reflectionIntensity: Float
) {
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
    lightningFlash: Float,
    alertColor: Color?,
    alertPulse: Float
) {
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

    if (lightningFlash > 0.05f) {
        clipPath(panelPath) {
            drawRect(color = Color(0xFFBAE6FD).copy(alpha = 0.35f * lightningFlash))
        }
    }

    if (reflectionIntensity > 0.02f) {
        clipPath(panelPath) {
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
        alertColor != null && socFraction < 0.16f -> 0.16f
        else -> socFraction.coerceIn(0f, 1f)
    }

    if (effectiveFill > 0.008f) {
        val lCur = lerpPt(bLeft, tLeft, effectiveFill)
        val fCur = lerpPt(bFront, tFront, effectiveFill)
        val rCur = lerpPt(bRight, tRight, effectiveFill)
        val bkCur = lerpPt(bBack, tBack, effectiveFill)

        clipPath(silhouette) {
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

        val reliefOrigin = pt(68f, 424f)
        drawImage(
            image = batteryReliefBitmap,
            dstOffset = IntOffset(reliefOrigin.x.roundToInt(), reliefOrigin.y.roundToInt()),
            dstSize = IntSize((80f * scale).roundToInt().coerceAtLeast(1), (72f * scale).roundToInt().coerceAtLeast(1)),
            alpha = (0.62f + 0.34f * effectiveFill).coerceIn(0f, 1f),
            filterQuality = FilterQuality.High
        )
    }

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
    strokeScale: Float,
    isDarkTheme: Boolean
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
        val idleTint = alertColor ?: if (isDarkTheme) Color(0xFF5CA8D6) else CableBlue
        drawPath(
            path = screenPath,
            color = Color.White.copy(alpha = if (isDarkTheme) 0.22f else 0.36f),
            style = Stroke(width = 4.4f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = screenPath,
            color = idleTint.copy(alpha = if (alertColor != null) 0.65f else flow.conduitAlpha + (if (isDarkTheme) 0.10f else 0f)),
            style = Stroke(width = 2.5f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    } else {
        val activeCore = alertColor ?: Color(0xFF1F93C8)
        val activeGlow = if (alertColor != null) lerp(alertColor, Color.White, 0.25f) else CableGlowCyan

        drawPath(
            path = screenPath,
            color = activeGlow.copy(alpha = 0.26f + 0.24f * flow.powerNorm),
            style = Stroke(width = 7.4f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = screenPath,
            color = Color.White.copy(alpha = 0.56f),
            style = Stroke(width = 4.0f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = screenPath,
            color = activeCore.copy(alpha = flow.conduitAlpha),
            style = Stroke(width = 2.6f * scale * strokeScale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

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
                    strokeWidth = 3.2f * scale * strokeScale,
                    cap = StrokeCap.Round
                )
            }
        }
    }

    if (animator.particles.isNotEmpty()) {
        val particleTint = if (alertColor != null) lerp(alertColor, Color.White, 0.55f) else Color(0xFFE6FFFA)
        val haloTint = alertColor ?: CableGlowCyan
        for (p in animator.particles) {
            if (p.s < 0f || p.s > animator.path.totalLength || p.alpha <= 0.02f) continue
            val (refPos, refNorm) = animator.path.sampleAtDistance(p.s)
            val wobble = sin(p.phase) * p.wobbleAmpRef * strokeScale
            val center = pt(refPos.x + refNorm.x * wobble, refPos.y + refNorm.y * wobble)
            val glowR = (p.radiusRef * 2.30f * scale * strokeScale).coerceAtLeast(2.3f)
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

/**
 * Nuvens volumétricas estratificadas e largas com bordas atmosféricas suaves (sem recortes duros)
 * e escurecimento progressivo conforme a cobertura (ex.: veículo em local coberto / 0 W ou 100% nublado)
 * e severidade climática (chuva/trovoada), posicionadas sem colidir com os cards flutuantes.
 */
private fun DrawScope.drawWeatherReactiveClouds(
    pt: (Float, Float) -> Offset,
    scale: Float,
    cloudFactor: Float,
    cloudDarkness: Float,
    driftPhase: Float,
    lightningFlash: Float,
    isDarkTheme: Boolean
) {
    val driftPx = sin(driftPhase) * 7.5f
    val driftPy = cos(driftPhase * 0.7f) * 1.6f
    val dark = cloudDarkness.coerceIn(0f, 1f)
    val cover = cloudFactor.coerceIn(0f, 1f)

    // Paleta atmosférica progressiva: prata-azulado definido (poucas nuvens) -> chumbo/antracite profundo (coberto/tempestade)
    val cloudCrest = if (isDarkTheme) {
        lerp(Color(0xFFE2E8F0), Color(0xFF62768F), dark)
    } else {
        lerp(Color(0xFFF8FAFC), Color(0xFF6B7D93), dark)
    }
    val cloudBody = if (isDarkTheme) {
        lerp(Color(0xFF94A3B8), Color(0xFF33455C), dark)
    } else {
        lerp(Color(0xFFCBD5E1), Color(0xFF3F5066), dark)
    }
    val cloudUnderside = if (isDarkTheme) {
        lerp(Color(0xFF475569), Color(0xFF131F31), dark)
    } else {
        lerp(Color(0xFF8395AA), Color(0xFF1D2B3E), dark)
    }
    val cloudDeepShadow = if (isDarkTheme) {
        lerp(Color(0xFF1E293B), Color(0xFF070E1A), dark)
    } else {
        lerp(Color(0xFF5A6D84), Color(0xFF101B2B), dark)
    }

    fun drawEllipticalBillow(
        center: Offset,
        radiusY: Float,
        stretchX: Float,
        color: Color,
        peakAlpha: Float,
        coreHold: Float = 0.62f
    ) {
        if (peakAlpha <= 0.01f || radiusY <= 1f) return
        val a = peakAlpha.coerceIn(0f, 0.98f)
        val midStop = (coreHold + (1f - coreHold) * 0.45f).coerceIn(0.55f, 0.86f)
        val edgeStop = (coreHold + (1f - coreHold) * 0.78f).coerceIn(0.75f, 0.95f)
        withTransform({
            scale(scaleX = stretchX, scaleY = 1f, pivot = center)
        }) {
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to color.copy(alpha = a),
                    coreHold to color.copy(alpha = a * 0.93f),
                    midStop to color.copy(alpha = a * 0.66f),
                    edgeStop to color.copy(alpha = a * 0.25f),
                    1.00f to Color.Transparent,
                    center = center,
                    radius = radiusY
                ),
                radius = radiusY,
                center = center
            )
        }
    }

    data class CloudBillowSpec(
        val refX: Float,
        val refY: Float,
        val ryRef: Float,
        val stretchX: Float,
        val threshold: Float,
        val span: Float,
        val hasCrest: Boolean = true
    )

    // Formação principal esquerda-central (cúpulas cumulus esculpidas sobre base larga, acima de "Bateria >" e antes de "Solar >")
    // + formação secundária estratocúmulo à direita do card "Solar >" (x >= 460)
    val billows = listOf(
        // Pontes horizontais largas da base unificada (garantem continuidade larga sem bolas soltas)
        CloudBillowSpec(158f - driftPx * 0.45f, 211f - driftPy * 0.30f, 15.5f, 3.10f, 0.14f, 0.44f, hasCrest = false),
        CloudBillowSpec(246f + driftPx * 0.70f, 214f + driftPy * 0.50f, 16.5f, 3.15f, 0.00f, 0.40f, hasCrest = false),
        // Cúpulas cumulus arredondadas de alturas variadas (perfil natural de nuvem)
        CloudBillowSpec(106f + driftPx * 0.45f, 208f - driftPy * 0.30f, 16.5f, 1.28f, 0.28f, 0.44f, hasCrest = true),
        CloudBillowSpec(140f - driftPx * 0.55f, 200f - driftPy * 0.40f, 23.0f, 1.22f, 0.16f, 0.44f, hasCrest = true),
        CloudBillowSpec(179f - driftPx * 0.40f, 203f + driftPy * 0.35f, 21.5f, 1.26f, 0.10f, 0.42f, hasCrest = true),
        CloudBillowSpec(220f + driftPx * 0.80f, 193f + driftPy * 0.65f, 27.5f, 1.18f, 0.00f, 0.38f, hasCrest = true),
        CloudBillowSpec(262f + driftPx * 0.90f, 198f + driftPy * 0.75f, 25.5f, 1.22f, 0.04f, 0.40f, hasCrest = true),
        CloudBillowSpec(296f + driftPx * 0.60f, 207f + driftPy * 0.45f, 18.5f, 1.25f, 0.18f, 0.44f, hasCrest = true),
        CloudBillowSpec(320f + driftPx * 0.45f, 213f + driftPy * 0.35f, 13.5f, 1.28f, 0.24f, 0.44f, hasCrest = false),
        // Formação secundária à direita do card "Solar >"
        CloudBillowSpec(508f + driftPx * 0.50f, 247f + driftPy * 0.35f, 12.5f, 2.55f, 0.30f, 0.44f, hasCrest = false),
        CloudBillowSpec(484f + driftPx * 0.55f, 243f + driftPy * 0.40f, 15.0f, 1.26f, 0.34f, 0.44f, hasCrest = true),
        CloudBillowSpec(509f + driftPx * 0.50f, 236f + driftPy * 0.45f, 20.5f, 1.20f, 0.30f, 0.44f, hasCrest = true),
        CloudBillowSpec(534f - driftPx * 0.40f, 244f - driftPy * 0.30f, 15.0f, 1.25f, 0.42f, 0.42f, hasCrest = true)
    )

    val densityBoost = 0.85f + 0.13f * dark

    // Passo 1: Sombra atmosférica difusa sob a base plana das nuvens
    val mainVis = (cover / 0.40f).coerceIn(0f, 1f)
    if (mainVis > 0.02f) {
        drawEllipticalBillow(
            center = pt(214f + driftPx * 0.45f, 223f + driftPy * 0.4f),
            radiusY = 18f * scale * (0.85f + 0.15f * mainVis),
            stretchX = 5.4f,
            color = cloudDeepShadow,
            peakAlpha = mainVis * (if (isDarkTheme) 0.48f else 0.36f) * (0.55f + 0.45f * dark),
            coreHold = 0.32f
        )
    }
    val rightVis = ((cover - 0.30f) / 0.44f).coerceIn(0f, 1f)
    if (rightVis > 0.02f) {
        drawEllipticalBillow(
            center = pt(510f + driftPx * 0.4f, 255f + driftPy * 0.35f),
            radiusY = 13f * scale * (0.85f + 0.15f * rightVis),
            stretchX = 3.1f,
            color = cloudDeepShadow,
            peakAlpha = rightVis * (if (isDarkTheme) 0.46f else 0.34f) * (0.55f + 0.45f * dark),
            coreHold = 0.32f
        )
    }

    // Passo 2: Massa volumétrica unificada de cúpulas cumulus + base estratiforme (sem costuras internas!)
    for (b in billows) {
        val vis = ((cover - b.threshold) / b.span).coerceIn(0f, 1f)
        if (vis <= 0.02f) continue
        val c = pt(b.refX, b.refY)
        val ry = b.ryRef * scale * (0.86f + 0.14f * vis)
        drawEllipticalBillow(
            center = c,
            radiusY = ry,
            stretchX = b.stretchX,
            color = cloudBody,
            peakAlpha = vis * 0.92f * densityBoost,
            coreHold = 0.64f
        )
    }

    // Passo 3: Base inferior escura e pesada (contraste nítido em local coberto / 100% nublado / tempestade)
    val bellyBands = listOf(
        Triple(Offset(156f - driftPx * 0.35f, 214f), Offset(14.5f, 3.65f), ((cover - 0.14f) / 0.44f).coerceIn(0f, 1f)),
        Triple(Offset(250f + driftPx * 0.65f, 217f), Offset(16.0f, 3.55f), (cover / 0.40f).coerceIn(0f, 1f)),
        Triple(Offset(509f + driftPx * 0.45f, 250f), Offset(12.0f, 2.95f), rightVis)
    )
    for ((refPos, dims, vis) in bellyBands) {
        if (vis <= 0.02f) continue
        val c = pt(refPos.x, refPos.y)
        drawEllipticalBillow(
            center = c,
            radiusY = dims.x * scale * (0.86f + 0.14f * vis),
            stretchX = dims.y,
            color = cloudUnderside,
            peakAlpha = vis * (0.82f + 0.16f * dark),
            coreHold = 0.50f
        )
        if (dark > 0.32f) {
            drawEllipticalBillow(
                center = Offset(c.x, c.y + 3.8f * scale),
                radiusY = dims.x * 0.72f * scale,
                stretchX = dims.y * 1.04f,
                color = cloudDeepShadow,
                peakAlpha = vis * ((dark - 0.18f) / 0.82f).coerceIn(0f, 1f) * 0.76f,
                coreHold = 0.42f
            )
        }
    }

    // Passo 4: Cristas superiores esculpidas com transição difusa contínua (relevo 3D sem pontos marcados)
    for (b in billows) {
        if (!b.hasCrest) continue
        val vis = ((cover - b.threshold) / b.span).coerceIn(0f, 1f)
        if (vis <= 0.02f) continue
        val crestCenter = pt(b.refX - 2.5f, b.refY - b.ryRef * 0.32f)
        val crestRy = b.ryRef * 0.74f * scale * (0.86f + 0.14f * vis)
        val crestAlpha = vis * (if (isDarkTheme) 0.44f else 0.50f) * (1f - dark * 0.26f)
        drawEllipticalBillow(
            center = crestCenter,
            radiusY = crestRy,
            stretchX = b.stretchX * 1.12f,
            color = cloudCrest,
            peakAlpha = crestAlpha,
            coreHold = 0.14f
        )
    }

    // Passo 5: Iluminação elétrica interna difusa no ventre das nuvens durante trovoadas!
    if (lightningFlash > 0.05f && mainVis > 0.1f) {
        val mainGlowCenter = pt(264f + driftPx * 0.7f, 216f + driftPy * 0.6f)
        withTransform({
            scale(scaleX = 1.95f, scaleY = 1f, pivot = mainGlowCenter)
        }) {
            val glowR = 32f * scale
            drawCircle(
                brush = Brush.radialGradient(
                    0.00f to Color(0xFFFEF9C3).copy(alpha = 0.68f * lightningFlash * mainVis),
                    0.42f to Color(0xFFFDE047).copy(alpha = 0.42f * lightningFlash * mainVis),
                    0.75f to Color(0xFF7DD3FC).copy(alpha = 0.24f * lightningFlash * mainVis),
                    1.00f to Color.Transparent,
                    center = mainGlowCenter,
                    radius = glowR
                ),
                radius = glowR,
                center = mainGlowCenter
            )
        }
        if (rightVis > 0.1f) {
            val rightGlowCenter = pt(504f + driftPx * 0.5f, 246f + driftPy * 0.4f)
            withTransform({
                scale(scaleX = 1.75f, scaleY = 1f, pivot = rightGlowCenter)
            }) {
                val glowR = 22f * scale
                drawCircle(
                    brush = Brush.radialGradient(
                        0.00f to Color(0xFFFEF08A).copy(alpha = 0.48f * lightningFlash * rightVis),
                        0.55f to Color(0xFF93C5FD).copy(alpha = 0.25f * lightningFlash * rightVis),
                        1.00f to Color.Transparent,
                        center = rightGlowCenter,
                        radius = glowR
                    ),
                    radius = glowR,
                    center = rightGlowCenter
                )
            }
        }
    }
}

private fun DrawScope.drawCalloutPointerLines(
    pt: (Float, Float) -> Offset,
    scale: Float,
    online: Boolean,
    batteryAlertColor: Color?,
    solarAlertColor: Color?,
    isDarkTheme: Boolean
) {
    val ringCol = if (isDarkTheme) Color(0xFF131E2F) else Color.White
    val batLineCol = when {
        batteryAlertColor != null -> batteryAlertColor
        online -> SolaxTeal
        else -> OfflineBadgeText
    }
    val batStart = pt(105f, 336f)
    val batEnd = pt(105f, 438f)
    drawLine(
        color = batLineCol.copy(alpha = 0.88f),
        start = batStart,
        end = batEnd,
        strokeWidth = 1.6f * scale,
        cap = StrokeCap.Round
    )
    drawCircle(color = ringCol, radius = 4.2f * scale, center = batEnd)
    drawCircle(color = batLineCol, radius = 2.5f * scale, center = batEnd)

    val solarLineCol = when {
        solarAlertColor != null -> solarAlertColor
        online -> if (isDarkTheme) Color(0xFF5CA8D6) else CableBlue
        else -> OfflineBadgeText
    }
    val solStart = pt(386f, 258f)
    val solEnd = pt(352f, 303f)
    drawLine(
        color = solarLineCol.copy(alpha = 0.88f),
        start = solStart,
        end = solEnd,
        strokeWidth = 1.6f * scale,
        cap = StrokeCap.Round
    )
    drawCircle(color = ringCol, radius = 4.2f * scale, center = solEnd)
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
    val palette = LocalSolaxPalette.current
    val isDark = palette.isDark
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
    val alertColor = alertTone.toAttentionColor(palette)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        val horizonY = h * 0.48f
        val floorColors = if (isDark) {
            listOf(Color.Transparent, Color(0xFF13253D).copy(alpha = 0.72f), Color(0xFF0D192B))
        } else {
            listOf(Color.Transparent, Color(0xFFDCEBFA).copy(alpha = 0.72f), Color(0xFFEAF3FC))
        }
        drawRect(
            brush = Brush.verticalGradient(
                colors = floorColors,
                startY = horizonY,
                endY = h
            ),
            topLeft = Offset(0f, horizonY),
            size = Size(w, h - horizonY)
        )
        val gridCol = if (isDark) Color(0xFF2E476B).copy(alpha = 0.55f) else Color.White.copy(alpha = 0.65f)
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
                colors = listOf(Color(0xFF0F172A).copy(alpha = if (isDark) 0.52f else 0.24f), Color.Transparent),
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
            alertColor = alertColor,
            isDark = isDark
        )

        drawStandingSolarModule(
            left = w * 0.355f,
            top = h * 0.13f,
            panelW = w * 0.185f,
            panelH = h * 0.58f,
            skewY = -h * 0.025f,
            genRatio = genRatio,
            shimmerPos = shimmer,
            alertColor = alertColor,
            isDark = isDark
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
    alertColor: Color?,
    isDark: Boolean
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
    drawPath(sideFrame, if (isDark) Color(0xFF475569) else Color(0xFFB8C4D4))

    val frontFrame = Path().apply {
        moveTo(left, top)
        lineTo(right, topRightY)
        lineTo(right, botRightY)
        lineTo(left, botLeftY)
        close()
    }
    drawPath(frontFrame, if (isDark) Color(0xFF64748B) else Color(0xFFE2E8F0))
    drawPath(frontFrame, alertColor ?: if (isDark) Color(0xFF94A3B8) else Color(0xFF94A3B8), style = Stroke(width = if (alertColor != null) 2.2f else 1.5f))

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
        red = 0.20f + 0.10f * genRatio,
        green = 0.35f + 0.16f * genRatio,
        blue = 0.62f + 0.20f * genRatio
    )
    val cellBlueBot = if (alertColor != null) lerp(alertColor, Color.Black, 0.35f) else Color(0.14f, 0.25f, 0.46f)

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
        val gridColor = Color.White.copy(alpha = 0.40f)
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
                color = Color.White.copy(alpha = 0.32f * genRatio),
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
    val palette = LocalSolaxPalette.current
    val isDark = palette.isDark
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
    val alertColor = alertTone.toAttentionColor(palette)
    val accentCol = alertColor ?: palette.teal
    val errCol = palette.alertErrorText
    val warnCol = palette.alertWarnText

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
                colors = listOf(Color(0xFF0F172A).copy(alpha = if (isDark) 0.45f else 0.20f), Color.Transparent),
                startX = w * 0.72f,
                endX = w * 0.98f
            )
        )

        val boxLeft = w * 0.12f
        val boxTop = h * 0.07f
        val boxW = w * 0.64f
        val boxH = h * 0.82f

        val casingColors = if (isDark) {
            listOf(Color(0xFF1E2D42), Color(0xFF273952), Color(0xFF2D415E), Color(0xFF1B283B))
        } else {
            listOf(Color(0xFFE6ECF4), Color(0xFFF9FBFD), Color.White, Color(0xFFE9EFF7))
        }

        drawRoundRect(
            brush = Brush.horizontalGradient(
                colors = casingColors,
                startX = boxLeft,
                endX = boxLeft + boxW
            ),
            topLeft = Offset(boxLeft, boxTop),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(10f, 10f)
        )
        drawRoundRect(
            color = alertColor ?: if (isDark) Color(0xFF3B5273) else Color(0xFFD5DFEC),
            topLeft = Offset(boxLeft, boxTop),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(10f, 10f),
            style = Stroke(width = if (alertColor != null) 2.2f else 1.5f)
        )

        val grooveY = boxTop + boxH * 0.085f
        drawLine(
            color = if (isDark) Color(0xFF3B5273) else Color(0xFFCBD5E1),
            start = Offset(boxLeft + 3f, grooveY),
            end = Offset(boxLeft + boxW - 3f, grooveY),
            strokeWidth = 2.0f
        )

        val ledLeft = boxLeft + boxW - 10f
        val ledTop = grooveY + 14f
        val ledH = boxH * 0.76f
        val trackCol = if (isDark) Color(0xFF142030) else Color(0xFFE2E8F0)
        drawRoundRect(trackCol, Offset(ledLeft, ledTop), Size(4f, ledH), CornerRadius(2f, 2f))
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
        val emptyBoltCol = alertColor ?: if (isDark) Color(0xFF475569) else Color(0xFF101D30).copy(alpha = 0.85f)
        drawPath(boltPath, color = emptyBoltCol)
        if (online && animSoc > 1f) {
            clipPath(boltPath) {
                val fillTop = (cy + bh * 0.5f) - bh * (animSoc / 100f)
                drawRect(accentCol, Offset(cx - bw, fillTop), Size(bw * 2f, bh))
            }
        }

        val thX = boxLeft + boxW + w * 0.11f
        val thTop = boxTop + boxH * 0.22f
        val thH = boxH * 0.52f
        drawRoundRect(trackCol, Offset(thX - 5f, thTop), Size(10f, thH), CornerRadius(5f, 5f))
        val tempNorm = ((animTemp - 10f) / 40f).coerceIn(0.12f, 1f)
        val tempColor = when {
            animTemp >= 44f -> errCol
            animTemp >= 34f -> warnCol
            else -> accentCol
        }
        val mercuryH = thH * tempNorm
        drawRoundRect(if (online) tempColor else Color(0xFF64748B), Offset(thX - 3.5f, thTop + thH - mercuryH), Size(7f, mercuryH), CornerRadius(3.5f, 3.5f))
        drawCircle(if (online) tempColor else Color(0xFF64748B), radius = 8.5f, center = Offset(thX, thTop + thH + 3f))
    }
}
