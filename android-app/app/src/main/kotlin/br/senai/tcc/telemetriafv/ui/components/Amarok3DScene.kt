package br.senai.tcc.telemetriafv.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import br.senai.tcc.telemetriafv.ui.theme.CableBlue
import br.senai.tcc.telemetriafv.ui.theme.CableGlowCyan
import br.senai.tcc.telemetriafv.ui.theme.NavyPrimary
import br.senai.tcc.telemetriafv.ui.theme.SolaxTeal
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

private data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
}

private fun cross(a: Vec3, b: Vec3): Vec3 = Vec3(
    a.y * b.z - a.z * b.y,
    a.z * b.x - a.x * b.z,
    a.x * b.y - a.y * b.x
)

private fun dot(a: Vec3, b: Vec3): Float = a.x * b.x + a.y * b.y + a.z * b.z

private fun normalize(v: Vec3): Vec3 {
    val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
    return if (len > 1e-5f) Vec3(v.x / len, v.y / len, v.z / len) else Vec3(0f, 1f, 0f)
}

private data class Quad3D(
    val verts: List<Vec3>,
    val baseColor: Color,
    val alpha: Float = 1f,
    val strokeColor: Color? = null,
    val strokeWidth: Float = 1.15f,
    val specularBoost: Float = 0.16f,
    val layerBias: Float = 0f
)

private class Camera3D(
    val yawRad: Float,
    val pitchRad: Float,
    val scale: Float,
    val centerX: Float,
    val centerY: Float
) {
    private val cy = cos(yawRad)
    private val sy = sin(yawRad)
    private val cp = cos(pitchRad)
    private val sp = sin(pitchRad)

    fun toView(p: Vec3): Vec3 {
        val rx = p.x * cy + p.z * sy
        val rz = -p.x * sy + p.z * cy
        val ry = p.y * cp - rz * sp
        val rz2 = p.y * sp + rz * cp
        return Vec3(rx, ry, rz2)
    }

    fun project(p: Vec3): Offset {
        val v = toView(p)
        val persp = 1f / (1f - v.z * 0.08f).coerceAtLeast(0.55f)
        return Offset(
            x = centerX + v.x * scale * persp,
            y = centerY - v.y * scale * persp
        )
    }

    fun depth(verts: List<Vec3>, bias: Float = 0f): Float {
        var sum = 0f
        for (v in verts) sum += toView(v).z
        return (sum / verts.size.coerceAtLeast(1)) + bias
    }
}

private fun shadeArchitecturalColor(
    base: Color,
    normalWorld: Vec3,
    sunFactor: Float,
    specularBoost: Float
): Color {
    val lightDir = normalize(Vec3(-0.45f, 0.80f, 0.40f))
    val viewDir = normalize(Vec3(0.24f, 0.40f, 0.88f))
    val halfVec = normalize(lightDir + viewDir)

    val ndotl = max(0f, dot(normalWorld, lightDir))
    val spec = max(0f, dot(normalWorld, halfVec)).let { it * it * it * it } * specularBoost * (0.4f + 0.6f * sunFactor)

    val ambient = 0.70f + 0.09f * sunFactor
    val diffuse = (0.19f + 0.17f * sunFactor) * ndotl
    val lum = (ambient + diffuse).coerceIn(0.48f, 1.12f)

    val coolTint = (1f - sunFactor) * 0.035f
    val r = (base.red * (lum - coolTint) + spec).coerceIn(0f, 1f)
    val g = (base.green * lum + spec).coerceIn(0f, 1f)
    val b = (base.blue * (lum + coolTint * 0.8f) + spec).coerceIn(0f, 1f)
    return Color(r, g, b, base.alpha)
}

private fun addBox3D(
    out: MutableList<Quad3D>,
    minP: Vec3,
    maxP: Vec3,
    color: Color,
    alpha: Float = 1f,
    stroke: Color? = Color(0x2894A3B8),
    specular: Float = 0.16f,
    bias: Float = 0f
) {
    val x0 = minP.x; val y0 = minP.y; val z0 = minP.z
    val x1 = maxP.x; val y1 = maxP.y; val z1 = maxP.z

    out.add(Quad3D(listOf(Vec3(x0, y0, z1), Vec3(x1, y0, z1), Vec3(x1, y1, z1), Vec3(x0, y1, z1)), color, alpha, stroke, specularBoost = specular, layerBias = bias))
    out.add(Quad3D(listOf(Vec3(x1, y0, z0), Vec3(x0, y0, z0), Vec3(x0, y1, z0), Vec3(x1, y1, z0)), color, alpha, stroke, specularBoost = specular, layerBias = bias))
    out.add(Quad3D(listOf(Vec3(x1, y0, z1), Vec3(x1, y0, z0), Vec3(x1, y1, z0), Vec3(x1, y1, z1)), color, alpha, stroke, specularBoost = specular, layerBias = bias))
    out.add(Quad3D(listOf(Vec3(x0, y0, z0), Vec3(x0, y0, z1), Vec3(x0, y1, z1), Vec3(x0, y1, z0)), color, alpha, stroke, specularBoost = specular, layerBias = bias))
    out.add(Quad3D(listOf(Vec3(x0, y1, z1), Vec3(x1, y1, z1), Vec3(x1, y1, z0), Vec3(x0, y1, z0)), color, alpha, stroke, specularBoost = specular, layerBias = bias))
    out.add(Quad3D(listOf(Vec3(x0, y0, z0), Vec3(x1, y0, z0), Vec3(x1, y0, z1), Vec3(x0, y0, z1)), color, alpha, stroke, specularBoost = specular, layerBias = bias))
}

@Composable
fun AmarokSolar3DScene(
    online: Boolean,
    pvPowerWatts: Float,
    installedSolarWatts: Float,
    batterySocPercent: Float,
    resetTrigger: Int = 0,
    modifier: Modifier = Modifier
) {
    var userYawOffset by remember(resetTrigger) { mutableFloatStateOf(0f) }
    var userPitchOffset by remember(resetTrigger) { mutableFloatStateOf(0f) }

    val targetGenRatio = if (!online) 0f else (pvPowerWatts / installedSolarWatts.coerceAtLeast(50f)).coerceIn(0f, 1f)
    val smoothGenRatio by animateFloatAsState(targetValue = targetGenRatio, animationSpec = tween(700), label = "genRatio")
    val smoothSoc by animateFloatAsState(
        targetValue = if (online) batterySocPercent.coerceIn(0f, 100f) else 0f,
        animationSpec = tween(700),
        label = "socAnim"
    )

    // Acima de 75% de geração: céu 100% limpo e ensolarado (cloudFactor = 0).
    // Abaixo de 75%: nuvens cinzas surgem e aumentam gradativamente até 100% em 0 W.
    val cloudFactor = if (!online) {
        0.88f
    } else {
        ((0.75f - smoothGenRatio) / 0.75f).coerceIn(0f, 1f)
    }
    val sunFactor = (1f - cloudFactor * 0.85f).coerceIn(0.15f, 1f)

    val infinite = rememberInfiniteTransition(label = "amarok3d_loop")
    val flowPhase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2100, easing = LinearEasing), RepeatMode.Restart),
        label = "cableFlow"
    )
    val cloudDrift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(9500, easing = LinearEasing), RepeatMode.Restart),
        label = "cloudDrift"
    )

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(resetTrigger) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    userYawOffset = (userYawOffset + dragAmount.x * 0.0045f).coerceIn(-0.65f, 0.65f)
                    userPitchOffset = (userPitchOffset + dragAmount.y * 0.0025f).coerceIn(-0.18f, 0.22f)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val baseScale = min(w, h) * 0.26f

        val cam = Camera3D(
            yawRad = -0.63f + userYawOffset,
            pitchRad = 0.36f + userPitchOffset,
            scale = baseScale,
            centerX = w * 0.47f,
            centerY = h * 0.60f
        )

        // 1. Sol radiante no céu quando a geração está boa
        if (cloudFactor < 0.75f) {
            val sunVis = (1f - cloudFactor / 0.75f).coerceIn(0f, 1f)
            val sunScreen = Offset(w * 0.68f, h * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFFF3B8).copy(alpha = 0.65f * sunVis),
                        Color(0xFFFFE082).copy(alpha = 0.24f * sunVis),
                        Color.Transparent
                    ),
                    center = sunScreen,
                    radius = min(w, h) * 0.32f
                ),
                radius = min(w, h) * 0.32f,
                center = sunScreen
            )
            drawCircle(
                color = Color(0xFFFFFBEB).copy(alpha = 0.90f * sunVis),
                radius = min(w, h) * 0.038f,
                center = sunScreen
            )
        }

        // 2. Plataforma arquitetônica branca sutil e sombra sob a Amarok
        drawStudioGroundShadow(cam, cloudFactor)

        // 3. Construção e renderização 3D da Volkswagen Amarok Cabine Dupla Prata
        val quads = ArrayList<Quad3D>(210)
        buildAmarok3DMesh(quads, smoothSoc, online, sunFactor)
        quads.sortBy { q -> cam.depth(q.verts, q.layerBias) }

        val polyPath = Path()
        for (q in quads) {
            if (q.verts.size < 3) continue
            val n = normalize(cross(q.verts[1] - q.verts[0], q.verts[2] - q.verts[0]))
            val shaded = shadeArchitecturalColor(q.baseColor, n, sunFactor, q.specularBoost)

            polyPath.reset()
            val p0 = cam.project(q.verts[0])
            polyPath.moveTo(p0.x, p0.y)
            for (i in 1 until q.verts.size) {
                val pi = cam.project(q.verts[i])
                polyPath.lineTo(pi.x, pi.y)
            }
            polyPath.close()

            drawPath(path = polyPath, color = shaded.copy(alpha = q.alpha))
            if (q.strokeColor != null) {
                drawPath(
                    path = polyPath,
                    color = q.strokeColor,
                    style = Stroke(width = q.strokeWidth, join = StrokeJoin.Round)
                )
            }
        }

        // 4. Células detalhadas da Placa Solar 200Wp no teto
        drawRoofSolarPanelGrid(cam, sunFactor)

        // 5. Fiação 3D (de baixo da placa solar -> coluna A -> MPPT Epever -> Bateria no cofre do motor)
        drawEnergyWiringAndPulses(
            cam = cam,
            online = online,
            pvPowerWatts = pvPowerWatts,
            genRatio = smoothGenRatio,
            flowPhase = flowPhase
        )

        // 6. Nuvens 3D cinzas volumétricas contínuas (sem marcas de círculos sobrepostos!)
        if (cloudFactor > 0.02f) {
            drawReactive3DGrayClouds(
                cam = cam,
                cloudFactor = cloudFactor,
                driftPhase = cloudDrift
            )
        }
    }
}

private fun DrawScope.drawStudioGroundShadow(cam: Camera3D, cloudFactor: Float) {
    val padCorners = listOf(
        Vec3(-1.82f, -0.36f, -0.92f),
        Vec3(1.82f, -0.36f, -0.92f),
        Vec3(1.82f, -0.36f, 0.92f),
        Vec3(-1.82f, -0.36f, 0.92f)
    )
    val padPath = Path().apply {
        val c0 = cam.project(padCorners[0])
        moveTo(c0.x, c0.y)
        for (i in 1..3) {
            val ci = cam.project(padCorners[i])
            lineTo(ci.x, ci.y)
        }
        close()
    }
    drawPath(padPath, Color(0xFFE6F0FA).copy(alpha = 0.65f))
    drawPath(padPath, Color(0xFFCEDCEB), style = Stroke(width = 1.5f))

    val shadowCorners = listOf(
        Vec3(-1.54f, -0.355f, -0.64f),
        Vec3(1.56f, -0.355f, -0.64f),
        Vec3(1.56f, -0.355f, 0.64f),
        Vec3(-1.54f, -0.355f, 0.64f)
    )
    val shPath = Path().apply {
        val s0 = cam.project(shadowCorners[0])
        moveTo(s0.x, s0.y)
        for (i in 1..3) {
            val si = cam.project(shadowCorners[i])
            lineTo(si.x, si.y)
        }
        close()
    }
    drawPath(shPath, Color(0xFF8CA2BA).copy(alpha = 0.16f + 0.05f * (1f - cloudFactor)))
}

private fun buildAmarok3DMesh(
    quads: MutableList<Quad3D>,
    socPercent: Float,
    online: Boolean,
    sunFactor: Float
) {
    val silverBody = Color(0xFFF0F4FA)       // Prata automotivo claro SolaX
    val silverSide = Color(0xFFE3EAF4)       // Prata acetinado nos paralamas
    val darkTrim = Color(0xFF2D3A4B)         // Acabamentos grafite
    val bedInterior = Color(0xFFCFD9E6)      // Interior da caçamba
    val engineBayFloor = Color(0xFFD5E0EE)   // Cofre do motor interno
    val engineBlockCol = Color(0xFF94A3B8)   // Bloco do motor TDI
    val glassTint = Color(0xFF8AB8E6)        // Vidros automotivos azul-gelo
    val edgeStroke = Color(0x3694A3B8)

    // 1. Subchassi recuado com layerBias negativo para NUNCA sobrepor os paralamas prateados!
    addBox3D(quads, Vec3(-1.25f, -0.05f, -0.40f), Vec3(1.25f, 0.03f, 0.40f), darkTrim, stroke = null, bias = -0.55f)

    // 2. 4 Rodas 3D da Amarok (bias levemente recuado para encaixar sob as caixas de roda)
    addWheel3D(quads, centerX = -0.96f, centerY = -0.10f, sideZ = 0.52f, isRightSide = true, bias = -0.12f)
    addWheel3D(quads, centerX = 0.94f, centerY = -0.10f, sideZ = 0.52f, isRightSide = true, bias = -0.12f)
    addWheel3D(quads, centerX = -0.96f, centerY = -0.10f, sideZ = -0.52f, isRightSide = false, bias = -0.18f)
    addWheel3D(quads, centerX = 0.94f, centerY = -0.10f, sideZ = -0.52f, isRightSide = false, bias = -0.18f)

    // 3. COFRE DO MOTOR (Engine Bay: -1.48 .. -0.56) com paralamas esculpidos prateados!
    addBox3D(quads, Vec3(-1.44f, 0.04f, -0.48f), Vec3(-0.56f, 0.11f, 0.48f), engineBayFloor, stroke = edgeStroke, bias = -0.08f)

    // Paralamas dianteiros prateados (direito +Z e esquerdo -Z) em foco limpo!
    addBox3D(quads, Vec3(-1.48f, 0.05f, 0.47f), Vec3(-0.56f, 0.34f, 0.59f), silverBody, stroke = edgeStroke, specular = 0.28f, bias = 0.08f)
    addBox3D(quads, Vec3(-1.48f, 0.05f, -0.59f), Vec3(-0.56f, 0.34f, -0.47f), silverBody, stroke = edgeStroke, specular = 0.28f, bias = -0.02f)
    // Moldura de caixa de roda dianteira musculosa da Amarok
    addBox3D(quads, Vec3(-1.18f, 0.03f, 0.58f), Vec3(-0.74f, 0.16f, 0.615f), silverSide, stroke = edgeStroke, bias = 0.10f)

    // Para-choque dianteiro + Grade frontal dupla VW + Faróis LED
    addBox3D(quads, Vec3(-1.55f, -0.02f, -0.58f), Vec3(-1.44f, 0.28f, 0.58f), silverSide, stroke = edgeStroke, bias = 0.06f)
    addBox3D(quads, Vec3(-1.565f, 0.11f, -0.36f), Vec3(-1.54f, 0.25f, 0.36f), darkTrim, stroke = null, bias = 0.08f)
    addBox3D(quads, Vec3(-1.572f, 0.20f, -0.35f), Vec3(-1.55f, 0.22f, 0.35f), Color.White, stroke = null, bias = 0.09f)
    addBox3D(quads, Vec3(-1.572f, 0.15f, -0.35f), Vec3(-1.55f, 0.17f, 0.35f), Color.White, stroke = null, bias = 0.09f)
    addBox3D(quads, Vec3(-1.568f, 0.16f, 0.37f), Vec3(-1.53f, 0.26f, 0.56f), Color(0xFFE0F2FE), stroke = Color(0x7738BDF8), specular = 0.45f, bias = 0.09f)
    addBox3D(quads, Vec3(-1.568f, 0.16f, -0.56f), Vec3(-1.53f, 0.26f, -0.37f), Color(0xFFE0F2FE), stroke = Color(0x7738BDF8), specular = 0.45f, bias = 0.04f)

    // 3a. Bloco do motor V6/TDI no centro-esquerda do cofre
    addBox3D(quads, Vec3(-1.24f, 0.11f, -0.32f), Vec3(-0.78f, 0.28f, 0.02f), engineBlockCol, stroke = edgeStroke, bias = 0.01f)

    // 3b. Controladora MPPT Epever XTRA 2210N junto ao corta-fogo
    addBox3D(quads, Vec3(-0.76f, 0.14f, 0.08f), Vec3(-0.60f, 0.31f, 0.32f), Color.White, stroke = Color(0x773E7FA5), bias = 0.09f)
    addBox3D(quads, Vec3(-0.77f, 0.21f, 0.13f), Vec3(-0.75f, 0.27f, 0.27f), if (online) SolaxTeal else Color(0xFF94A3B8), stroke = null, bias = 0.10f)

    // 3c. BATERIA AUTOMOTIVA 12V 80Ah EM DESTAQUE NO COFRE DO MOTOR!
    val batShell = if (online) Color(0xFFDFFBF4) else Color(0xFFE2E8F0)
    addBox3D(quads, Vec3(-1.30f, 0.11f, 0.11f), Vec3(-0.90f, 0.32f, 0.44f), batShell, stroke = Color(0xAA15B89A), specular = 0.35f, bias = 0.11f)
    if (online) {
        val fillFrac = (socPercent / 100f).coerceIn(0.12f, 1f)
        addBox3D(
            quads,
            Vec3(-1.29f, 0.115f, 0.12f),
            Vec3(-0.91f, 0.12f + 0.19f * fillFrac, 0.43f),
            SolaxTeal,
            alpha = 0.90f,
            stroke = null,
            bias = 0.12f
        )
    }
    // Bornes (+) vermelho e (-) azul-marinho no topo da bateria
    addBox3D(quads, Vec3(-1.01f, 0.32f, 0.18f), Vec3(-0.95f, 0.355f, 0.24f), Color(0xFFEF4444), stroke = null, bias = 0.13f)
    addBox3D(quads, Vec3(-1.01f, 0.32f, 0.34f), Vec3(-0.95f, 0.355f, 0.40f), NavyPrimary, stroke = null, bias = 0.13f)

    // 4. Corpo Inferior da Cabine Dupla (-0.56 .. +0.62) — dividido por lados para ordenação Z perfeita
    addBox3D(quads, Vec3(-0.56f, 0.03f, -0.59f), Vec3(0.62f, 0.37f, 0.59f), silverBody, stroke = edgeStroke, specular = 0.26f, bias = 0.02f)
    // Estribo lateral prateado/grafite
    addBox3D(quads, Vec3(-0.50f, -0.02f, 0.58f), Vec3(0.56f, 0.02f, 0.63f), darkTrim, stroke = null, bias = 0.07f)

    // 5. Caçamba Traseira da Amarok (+0.62 .. +1.54) + Santantônio Esportivo (Sportbar)!
    addBox3D(quads, Vec3(0.62f, 0.04f, -0.55f), Vec3(1.50f, 0.16f, 0.55f), bedInterior, stroke = null, bias = -0.02f)
    addBox3D(quads, Vec3(0.62f, 0.04f, -0.59f), Vec3(1.54f, 0.38f, -0.49f), silverBody, stroke = edgeStroke, specular = 0.24f, bias = -0.01f)
    addBox3D(quads, Vec3(0.62f, 0.04f, 0.49f), Vec3(1.54f, 0.38f, 0.59f), silverBody, stroke = edgeStroke, specular = 0.24f, bias = 0.06f)
    addBox3D(quads, Vec3(0.72f, 0.03f, 0.58f), Vec3(1.16f, 0.16f, 0.615f), silverSide, stroke = edgeStroke, bias = 0.08f)
    addBox3D(quads, Vec3(1.44f, 0.04f, -0.58f), Vec3(1.54f, 0.37f, 0.58f), silverSide, stroke = edgeStroke, bias = 0.03f)
    // Lanternas traseiras
    addBox3D(quads, Vec3(1.52f, 0.19f, 0.48f), Vec3(1.555f, 0.35f, 0.58f), Color(0xFFEF4444), stroke = null, bias = 0.07f)

    // Santantônio aerodinâmico prateado (marca registrada da Amarok Highline/Extreme atrás da cabine!)
    quads.add(
        Quad3D(
            verts = listOf(
                Vec3(0.58f, 0.38f, 0.56f),
                Vec3(0.96f, 0.38f, 0.56f),
                Vec3(0.66f, 0.63f, 0.50f),
                Vec3(0.56f, 0.64f, 0.50f)
            ),
            baseColor = silverSide,
            strokeColor = edgeStroke,
            layerBias = 0.07f
        )
    )
    quads.add(
        Quad3D(
            verts = listOf(
                Vec3(0.96f, 0.38f, -0.56f),
                Vec3(0.58f, 0.38f, -0.56f),
                Vec3(0.56f, 0.64f, -0.50f),
                Vec3(0.66f, 0.63f, -0.50f)
            ),
            baseColor = silverSide,
            strokeColor = edgeStroke,
            layerBias = -0.01f
        )
    )

    // 6. Cabine Superior (Para-brisa + Janelas 4 Portas + Teto)
    val roofMinX = -0.24f
    val roofMaxX = 0.58f
    val roofY = 0.68f
    addBox3D(quads, Vec3(roofMinX, 0.63f, -0.50f), Vec3(roofMaxX, roofY, 0.50f), silverBody, stroke = edgeStroke, specular = 0.30f, bias = 0.06f)

    // Para-brisa dianteiro
    quads.add(
        Quad3D(
            verts = listOf(
                Vec3(-0.55f, 0.37f, 0.53f),
                Vec3(-0.55f, 0.37f, -0.53f),
                Vec3(roofMinX, 0.65f, -0.48f),
                Vec3(roofMinX, 0.65f, 0.48f)
            ),
            baseColor = glassTint,
            alpha = 0.48f,
            strokeColor = Color(0x88FFFFFF),
            specularBoost = 0.45f,
            layerBias = 0.05f
        )
    )
    // Janela lateral direita (+Z) com divisória central das portas
    quads.add(
        Quad3D(
            verts = listOf(
                Vec3(-0.52f, 0.37f, 0.56f),
                Vec3(0.58f, 0.37f, 0.56f),
                Vec3(0.56f, 0.64f, 0.49f),
                Vec3(-0.22f, 0.64f, 0.49f)
            ),
            baseColor = Color(0xFF5B7696),
            alpha = 0.54f,
            strokeColor = Color(0x99E2E8F0),
            specularBoost = 0.38f,
            layerBias = 0.07f
        )
    )
    addBox3D(quads, Vec3(0.13f, 0.37f, 0.50f), Vec3(0.19f, 0.64f, 0.57f), silverBody, stroke = null, bias = 0.08f)
    // Retrovisor lateral direito
    addBox3D(quads, Vec3(-0.44f, 0.39f, 0.57f), Vec3(-0.34f, 0.46f, 0.68f), silverBody, stroke = edgeStroke, bias = 0.10f)

    // 7. CAPÔ EM CORTE TRANSLÚCIDO (Cutaway Hood) revelando a bateria e a fiação no cofre!
    quads.add(
        Quad3D(
            verts = listOf(
                Vec3(-1.46f, 0.34f, 0.52f),
                Vec3(-0.56f, 0.37f, 0.52f),
                Vec3(-0.56f, 0.37f, -0.52f),
                Vec3(-1.46f, 0.34f, -0.52f)
            ),
            baseColor = Color.White,
            alpha = 0.22f,
            strokeColor = Color(0x8894A3B8),
            strokeWidth = 1.4f,
            specularBoost = 0.35f,
            layerBias = 0.22f
        )
    )

    // 8. PLACA SOLAR FOTOVOLTAICA 200 Wp NO TETO DA AMAROK!
    addBox3D(quads, Vec3(-0.20f, 0.68f, -0.42f), Vec3(-0.14f, 0.725f, -0.36f), darkTrim, stroke = null, bias = 0.09f)
    addBox3D(quads, Vec3(-0.20f, 0.68f, 0.36f), Vec3(-0.14f, 0.725f, 0.42f), darkTrim, stroke = null, bias = 0.09f)
    addBox3D(quads, Vec3(0.48f, 0.68f, -0.42f), Vec3(0.54f, 0.725f, -0.36f), darkTrim, stroke = null, bias = 0.09f)
    addBox3D(quads, Vec3(0.48f, 0.68f, 0.36f), Vec3(0.54f, 0.725f, 0.42f), darkTrim, stroke = null, bias = 0.09f)

    addBox3D(
        quads,
        Vec3(-0.23f, 0.725f, -0.46f),
        Vec3(0.57f, 0.758f, 0.46f),
        Color(0xFFE2E8F0),
        stroke = Color(0xFF94A3B8),
        specular = 0.40f,
        bias = 0.12f
    )
    val pvCellColor = Color(
        red = 0.15f + 0.05f * sunFactor,
        green = 0.27f + 0.09f * sunFactor,
        blue = 0.48f + 0.13f * sunFactor
    )
    quads.add(
        Quad3D(
            verts = listOf(
                Vec3(-0.20f, 0.761f, 0.43f),
                Vec3(0.54f, 0.761f, 0.43f),
                Vec3(0.54f, 0.761f, -0.43f),
                Vec3(-0.20f, 0.761f, -0.43f)
            ),
            baseColor = pvCellColor,
            strokeColor = Color(0xAACBD5E1),
            specularBoost = 0.55f,
            layerBias = 0.14f
        )
    )
}

private fun addWheel3D(
    quads: MutableList<Quad3D>,
    centerX: Float,
    centerY: Float,
    sideZ: Float,
    isRightSide: Boolean,
    bias: Float
) {
    val r = 0.245f
    val halfW = 0.095f
    val zInner = if (isRightSide) sideZ - halfW else sideZ + halfW
    val zOuter = if (isRightSide) sideZ + halfW else sideZ - halfW
    val segs = 14
    val tireColor = Color(0xFF1E293B)
    val rimColor = Color(0xFFE8EEF6)

    val outerPts = ArrayList<Vec3>(segs)
    val rimPts = ArrayList<Vec3>(segs)
    for (i in 0 until segs) {
        val ang = (2.0 * PI * i / segs).toFloat()
        val dx = cos(ang) * r
        val dy = sin(ang) * r
        outerPts.add(Vec3(centerX + dx, centerY + dy, zOuter))
        rimPts.add(Vec3(centerX + dx * 0.62f, centerY + dy * 0.62f, zOuter + (if (isRightSide) 0.006f else -0.006f)))

        val nextAng = (2.0 * PI * ((i + 1) % segs) / segs).toFloat()
        val ndx = cos(nextAng) * r
        val ndy = sin(nextAng) * r
        quads.add(
            Quad3D(
                verts = listOf(
                    Vec3(centerX + dx, centerY + dy, zOuter),
                    Vec3(centerX + ndx, centerY + ndy, zOuter),
                    Vec3(centerX + ndx, centerY + ndy, zInner),
                    Vec3(centerX + dx, centerY + dy, zInner)
                ),
                baseColor = tireColor,
                strokeColor = null,
                layerBias = bias
            )
        )
    }
    val orderedOuter = if (isRightSide) outerPts else outerPts.reversed()
    val orderedRim = if (isRightSide) rimPts else rimPts.reversed()
    quads.add(Quad3D(orderedOuter, tireColor, strokeColor = Color(0x440F172A), layerBias = bias + 0.01f))
    quads.add(Quad3D(orderedRim, rimColor, strokeColor = Color(0x6664748B), specularBoost = 0.35f, layerBias = bias + 0.02f))
}

private fun DrawScope.drawRoofSolarPanelGrid(cam: Camera3D, sunFactor: Float) {
    val xStart = -0.20f
    val xEnd = 0.54f
    val zStart = -0.43f
    val zEnd = 0.43f
    val y = 0.764f
    val lineCol = Color(0xBBDCEBFA).copy(alpha = 0.45f + 0.25f * sunFactor)

    for (i in 1..5) {
        val t = i / 6f
        val x = xStart + (xEnd - xStart) * t
        drawLine(lineCol, cam.project(Vec3(x, y, zStart)), cam.project(Vec3(x, y, zEnd)), strokeWidth = 1.1f)
    }
    for (j in 1..3) {
        val t = j / 4f
        val z = zStart + (zEnd - zStart) * t
        drawLine(lineCol, cam.project(Vec3(xStart, y, z)), cam.project(Vec3(xEnd, y, z)), strokeWidth = 1.1f)
    }
}

private fun DrawScope.drawEnergyWiringAndPulses(
    cam: Camera3D,
    online: Boolean,
    pvPowerWatts: Float,
    genRatio: Float,
    flowPhase: Float
) {
    val pvToBatteryWaypoints3D = listOf(
        Vec3(0.14f, 0.705f, 0.20f),   // Embaixo da placa solar no teto
        Vec3(-0.22f, 0.675f, 0.36f),  // Borda dianteira sob a placa
        Vec3(-0.54f, 0.38f, 0.42f),   // Coluna A até o cofre
        Vec3(-0.68f, 0.26f, 0.22f),   // Controladora MPPT Epever
        Vec3(-0.84f, 0.25f, 0.22f),   // Saída regulada 12V
        Vec3(-0.98f, 0.34f, 0.21f)    // Borne (+) da Bateria no cofre do motor
    )

    val mpptToCabinWaypoints3D = listOf(
        Vec3(-0.68f, 0.22f, 0.18f),
        Vec3(-0.42f, 0.20f, -0.06f),
        Vec3(-0.06f, 0.20f, -0.22f)
    )

    val main2D = pvToBatteryWaypoints3D.map { cam.project(it) }
    val branch2D = mpptToCabinWaypoints3D.map { cam.project(it) }

    drawPolylineSmooth(main2D, Color.White.copy(alpha = 0.78f), strokeWidth = 6.5f)
    drawPolylineSmooth(main2D, CableBlue, strokeWidth = 3.4f)

    drawPolylineSmooth(branch2D, Color.White.copy(alpha = 0.58f), strokeWidth = 4.8f)
    drawPolylineSmooth(branch2D, CableBlue.copy(alpha = 0.78f), strokeWidth = 2.5f)

    drawCircle(Color.White, radius = 5.2f, center = main2D.first())
    drawCircle(CableBlue, radius = 3.2f, center = main2D.first())
    drawCircle(Color.White, radius = 5.2f, center = main2D[3])
    drawCircle(SolaxTeal, radius = 3.2f, center = main2D[3])
    drawCircle(Color.White, radius = 5.6f, center = main2D.last())
    drawCircle(SolaxTeal, radius = 3.6f, center = main2D.last())

    if (online && pvPowerWatts >= 0.5f) {
        val pulseCount = when {
            genRatio > 0.6f -> 5
            genRatio > 0.25f -> 4
            else -> 3
        }
        val speedMul = 0.7f + genRatio * 1.4f
        val glowAlpha = (0.48f + 0.52f * genRatio).coerceIn(0.42f, 1f)

        for (i in 0 until pulseCount) {
            val t = ((flowPhase * speedMul) + i.toFloat() / pulseCount) % 1f
            val pos = samplePolyline(main2D, t)
            val tailPos = samplePolyline(main2D, (t - 0.048f).coerceAtLeast(0f))

            drawLine(
                color = CableGlowCyan.copy(alpha = 0.44f * glowAlpha),
                start = tailPos,
                end = pos,
                strokeWidth = 9.5f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color(0xFFE6FFFA).copy(alpha = 0.96f * glowAlpha),
                start = tailPos,
                end = pos,
                strokeWidth = 4.0f,
                cap = StrokeCap.Round
            )
            drawCircle(CableGlowCyan.copy(alpha = glowAlpha), radius = 4.6f, center = pos)
        }

        val tb = ((flowPhase * speedMul * 0.8f) + 0.35f) % 1f
        val bPos = samplePolyline(branch2D, tb)
        drawCircle(CableGlowCyan.copy(alpha = 0.75f * glowAlpha), radius = 3.8f, center = bPos)
    }
}

private fun DrawScope.drawPolylineSmooth(pts: List<Offset>, color: Color, strokeWidth: Float) {
    if (pts.size < 2) return
    val p = Path().apply {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
    }
    drawPath(p, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun samplePolyline(pts: List<Offset>, tNormalized: Float): Offset {
    if (pts.isEmpty()) return Offset.Zero
    if (pts.size == 1) return pts[0]
    var totalLen = 0f
    val segLens = FloatArray(pts.size - 1)
    for (i in 0 until pts.size - 1) {
        val dx = pts[i + 1].x - pts[i].x
        val dy = pts[i + 1].y - pts[i].y
        val d = sqrt(dx * dx + dy * dy)
        segLens[i] = d
        totalLen += d
    }
    if (totalLen <= 1e-4f) return pts[0]
    var target = tNormalized.coerceIn(0f, 1f) * totalLen
    for (i in segLens.indices) {
        if (target <= segLens[i] || i == segLens.lastIndex) {
            val localT = if (segLens[i] > 1e-4f) (target / segLens[i]).coerceIn(0f, 1f) else 0f
            return Offset(
                x = pts[i].x + (pts[i + 1].x - pts[i].x) * localT,
                y = pts[i].y + (pts[i + 1].y - pts[i].y) * localT
            )
        }
        target -= segLens[i]
    }
    return pts.last()
}

/**
 * Nuvens 3D cinzas volumétricas contínuas (usando união booleana PathOperation.Union
 * para silhueta limpa de estúdio, sem costuras internas de círculos sobrepostos!).
 */
private fun DrawScope.drawReactive3DGrayClouds(
    cam: Camera3D,
    cloudFactor: Float,
    driftPhase: Float
) {
    val driftX = sin(driftPhase) * 0.07f
    val driftZ = cos(driftPhase * 0.7f) * 0.04f

    if (cloudFactor > 0.25f) {
        val roofShadowCenter = cam.project(Vec3(0.15f, 0.77f, 0.0f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF475569).copy(alpha = 0.20f * cloudFactor), Color.Transparent),
                center = roofShadowCenter,
                radius = size.minDimension * 0.21f
            ),
            radius = size.minDimension * 0.21f,
            center = roofShadowCenter
        )
    }

    val formations = listOf(
        Triple(Vec3(0.16f + driftX, 1.24f, -0.04f + driftZ), 1.04f, (cloudFactor / 0.60f).coerceIn(0f, 1f)),
        Triple(Vec3(-0.46f - driftX * 0.8f, 1.18f, 0.22f), 0.86f, ((cloudFactor - 0.24f) / 0.55f).coerceIn(0f, 1f)),
        Triple(Vec3(0.70f + driftX * 0.6f, 1.29f, 0.16f - driftZ), 0.90f, ((cloudFactor - 0.48f) / 0.45f).coerceIn(0f, 1f))
    )

    val darkness = (0.16f + 0.48f * cloudFactor).coerceIn(0.16f, 0.64f)
    val cloudTopColor = Color(
        red = 0.95f - darkness * 0.28f,
        green = 0.96f - darkness * 0.27f,
        blue = 0.99f - darkness * 0.23f
    )
    val cloudMidColor = Color(
        red = 0.82f - darkness * 0.30f,
        green = 0.85f - darkness * 0.29f,
        blue = 0.90f - darkness * 0.24f
    )
    val cloudShadowColor = Color(
        red = 0.68f - darkness * 0.28f,
        green = 0.72f - darkness * 0.27f,
        blue = 0.79f - darkness * 0.22f
    )

    for ((anchor3D, scaleMul, localVis) in formations) {
        if (localVis <= 0.02f) continue
        val c = cam.project(anchor3D)
        val r = size.minDimension * 0.072f * scaleMul * (0.80f + 0.20f * localVis)
        val alpha = (localVis * 0.94f).coerceIn(0f, 0.95f)

        val puffs = listOf(
            Triple(-1.05f, 0.18f, 0.70f),
            Triple(-0.48f, -0.18f, 0.94f),
            Triple(0.24f, -0.22f, 1.04f),
            Triple(0.95f, 0.14f, 0.76f),
            Triple(-0.12f, 0.22f, 0.86f),
            Triple(0.48f, 0.22f, 0.80f)
        )

        fun buildUnifiedCloudPath(offsetY: Float): Path {
            var unified = Path().apply {
                addRoundRect(
                    androidx.compose.ui.geometry.RoundRect(
                        rect = Rect(c.x - r * 1.15f, c.y - r * 0.10f + offsetY, c.x + r * 1.15f, c.y + r * 0.72f + offsetY),
                        cornerRadius = CornerRadius(r * 0.45f, r * 0.45f)
                    )
                )
            }
            for ((ox, oy, rr) in puffs) {
                val sub = Path().apply {
                    val cx = c.x + ox * r
                    val cy = c.y + oy * r + offsetY
                    val rad = r * rr
                    addOval(Rect(cx - rad, cy - rad, cx + rad, cy + rad))
                }
                val res = Path()
                res.op(unified, sub, PathOperation.Union)
                unified = res
            }
            return unified
        }

        val shadowSil = buildUnifiedCloudPath(r * 0.15f)
        val mainSil = buildUnifiedCloudPath(0f)

        drawPath(shadowSil, color = cloudShadowColor.copy(alpha = alpha * 0.82f))
        drawPath(
            path = mainSil,
            brush = Brush.verticalGradient(
                colors = listOf(
                    cloudTopColor.copy(alpha = alpha),
                    cloudMidColor.copy(alpha = alpha),
                    cloudShadowColor.copy(alpha = alpha * 0.96f)
                ),
                startY = c.y - r * 1.25f,
                endY = c.y + r * 0.85f
            )
        )
    }
}

@Composable
fun SolarPanels3DHero(
    online: Boolean,
    pvPowerWatts: Float,
    installedSolarWatts: Float,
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
            shimmerPos = shimmer
        )

        drawStandingSolarModule(
            left = w * 0.355f,
            top = h * 0.13f,
            panelW = w * 0.185f,
            panelH = h * 0.58f,
            skewY = -h * 0.025f,
            genRatio = genRatio,
            shimmerPos = shimmer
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
    shimmerPos: Float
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
    drawPath(frontFrame, Color(0xFF94A3B8), style = Stroke(width = 1.5f))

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
    val cellBlueTop = Color(
        red = 0.22f + 0.08f * genRatio,
        green = 0.36f + 0.14f * genRatio,
        blue = 0.62f + 0.18f * genRatio
    )
    val cellBlueBot = Color(0.16f, 0.27f, 0.48f)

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
                color = Color.White.copy(alpha = 0.24f * genRatio),
                start = Offset(sx - panelW * 0.2f, tlY),
                end = Offset(sx + panelW * 0.2f, brY),
                strokeWidth = panelW * 0.22f
            )
        }
    }
}

@Composable
fun BatteryPack3DHero(
    online: Boolean,
    socPercent: Float,
    tempCelsius: Float,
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
            color = Color(0xFFD5DFEC),
            topLeft = Offset(boxLeft, boxTop),
            size = Size(boxW, boxH),
            cornerRadius = CornerRadius(10f, 10f),
            style = Stroke(width = 1.5f)
        )

        val grooveY = boxTop + boxH * 0.085f
        drawLine(Color(0xFFCBD5E1), Offset(boxLeft + 3f, grooveY), Offset(boxLeft + boxW - 3f, grooveY), strokeWidth = 2.0f)

        val ledLeft = boxLeft + boxW - 10f
        val ledTop = grooveY + 14f
        val ledH = boxH * 0.76f
        drawRoundRect(Color(0xFFE2E8F0), Offset(ledLeft, ledTop), Size(4f, ledH), CornerRadius(2f, 2f))
        if (online && animSoc > 0f) {
            val fh = ledH * (animSoc / 100f)
            drawRoundRect(SolaxTeal, Offset(ledLeft, ledTop + ledH - fh), Size(4f, fh), CornerRadius(2f, 2f))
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
        drawPath(boltPath, color = NavyPrimary.copy(alpha = 0.85f))
        if (online && animSoc > 1f) {
            clipPath(boltPath) {
                val fillTop = (cy + bh * 0.5f) - bh * (animSoc / 100f)
                drawRect(SolaxTeal, Offset(cx - bw, fillTop), Size(bw * 2f, bh))
            }
        }

        val thX = boxLeft + boxW + w * 0.11f
        val thTop = boxTop + boxH * 0.22f
        val thH = boxH * 0.52f
        drawRoundRect(Color(0xFFE2E8F0), Offset(thX - 5f, thTop), Size(10f, thH), CornerRadius(5f, 5f))
        val tempNorm = ((animTemp - 10f) / 40f).coerceIn(0.12f, 1f)
        val tempColor = when {
            animTemp >= 44f -> Color(0xFFEF4444)
            animTemp >= 34f -> Color(0xFFF59E0B)
            else -> SolaxTeal
        }
        val mercuryH = thH * tempNorm
        drawRoundRect(if (online) tempColor else Color(0xFF94A3B8), Offset(thX - 3.5f, thTop + thH - mercuryH), Size(7f, mercuryH), CornerRadius(3.5f, 3.5f))
        drawCircle(if (online) tempColor else Color(0xFF94A3B8), radius = 8.5f, center = Offset(thX, thTop + thH + 3f))
    }
}
