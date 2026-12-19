package cl.moises.climawidget.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/* ---------- Colores por nivel ---------- */

fun uvColor(uv: Double): Color = when {
    uv < 3 -> Color(0xFF7BE0A0)
    uv < 6 -> Color(0xFFFFD45C)
    uv < 8 -> Color(0xFFFF9248)
    uv < 11 -> Color(0xFFFF5A5F)
    else -> Color(0xFFB57BFF)
}

/** Colores de los 6 niveles del índice europeo (Buena … Pésima). */
val AqiColors = listOf(
    Color(0xFF50E3C2), Color(0xFF7BE0A0), Color(0xFFFFD45C),
    Color(0xFFFF9248), Color(0xFFFF5A5F), Color(0xFFB57BFF),
)

fun aqiLevel(aqi: Int): Int = when {
    aqi <= 20 -> 0
    aqi <= 40 -> 1
    aqi <= 60 -> 2
    aqi <= 80 -> 3
    aqi <= 100 -> 4
    else -> 5
}

fun aqiColor(aqi: Int): Color = AqiColors[aqiLevel(aqi)]

/** Una serie de valores por hora. */
class ChartLine(
    val values: List<Float>,
    val color: Color,
    val fill: Boolean = true,
    val dashed: Boolean = false,
    /** Si no es null, la línea se pinta con un degradado según el valor (p. ej. temperatura). */
    val colorFor: ((Float) -> Color)? = null,
)

/**
 * Gráfico por hora estilo vidrio: líneas suaves con área brillante y/o barras de color,
 * etiquetas de hora que se espacian solas según el ancho, máximo y mínimo marcados,
 * hora destacada y, si se pasan, flechitas de dirección del viento.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun HourChart(
    times: List<Long>,
    zone: ZoneId,
    use24h: Boolean,
    valueLabel: (Float) -> String,
    modifier: Modifier = Modifier,
    lines: List<ChartLine> = emptyList(),
    bars: List<Float>? = null,
    barColor: (Float) -> Color = { RainBlue },
    yMin: Float? = null,
    yMax: Float? = null,
    highlight: Int = -1,
    arrows: List<Int>? = null,
    chartHeight: Dp = 210.dp,
) {
    val n = times.size
    if (n < 2) return
    val measurer = rememberTextMeasurer()
    val small = MaterialTheme.typography.labelSmall.copy(color = TextFaint, shadow = null)
    val valueStyle = MaterialTheme.typography.labelMedium.copy(color = Color.White, shadow = null, letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing)
    val hourLabels = remember(times, zone, use24h) { times.map { Fmt.hourLabel(it, zone, use24h) } }
    val reveal = remember(times) { Animatable(0f) }
    LaunchedEffect(times) { reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }

    Canvas(modifier.fillMaxWidth().height(chartHeight)) {
        val labelH = measurer.measure("00", small).size.height.toFloat()
        val valueH = measurer.measure("00", valueStyle).size.height.toFloat()
        val arrowH = if (arrows != null) 22.dp.toPx() else 0f
        val top = valueH + 8.dp.toPx()
        val bottom = labelH + 10.dp.toPx() + arrowH
        val padX = 14.dp.toPx()
        val plotW = size.width - padX * 2
        val plotH = (size.height - top - bottom).coerceAtLeast(10f)
        val step = plotW / (n - 1)

        val all = lines.flatMap { it.values } + (bars ?: emptyList())
        if (all.isEmpty()) return@Canvas
        val dMin = all.minOrNull() ?: 0f
        val dMax = all.maxOrNull() ?: 1f
        val pad = max((dMax - dMin) * 0.14f, 1f)
        val lo = yMin ?: (dMin - pad)
        var hi = yMax ?: (dMax + pad)
        if (hi - lo < 1e-3f) hi = lo + 1f
        val span = (hi - lo).coerceAtLeast(1e-3f)
        fun x(i: Int) = padX + i * step
        fun y(v: Float) = top + plotH * (1f - ((v - lo) / span).coerceIn(0f, 1f))

        // Rejilla suave.
        val grid = Color.White.copy(alpha = 0.12f)
        val dash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 6.dp.toPx()))
        for (k in 0..2) {
            val gy = top + plotH * k / 2f
            drawLine(grid, Offset(padX, gy), Offset(size.width - padX, gy), 1.dp.toPx(), pathEffect = dash)
        }
        drawLine(Color.White.copy(alpha = 0.22f), Offset(padX, top + plotH), Offset(size.width - padX, top + plotH), 1.dp.toPx())

        // Cada cuánto poner etiqueta de hora para que no se encimen.
        val labelW = measurer.measure(hourLabels.maxByOrNull { it.length } ?: "00:00", small).size.width + 10.dp.toPx()
        val every = max(1, ceil(labelW / step).toInt())

        clipRect(right = padX + plotW * reveal.value + step) {
            // Barras.
            if (bars != null && bars.size == n) {
                val bw = (step * 0.62f).coerceIn(2.dp.toPx(), 26.dp.toPx())
                bars.forEachIndexed { i, v ->
                    val c = barColor(v)
                    val by = y(v)
                    val h = (top + plotH - by).coerceAtLeast(if (v > 0f) 2.dp.toPx() else 0f)
                    if (h > 0f) {
                        drawRoundRect(
                            brush = Brush.verticalGradient(listOf(lerp(c, Color.White, 0.25f), c.copy(alpha = 0.55f)), startY = top + plotH - h, endY = top + plotH),
                            topLeft = Offset(x(i) - bw / 2f, top + plotH - h),
                            size = Size(bw, h),
                            cornerRadius = CornerRadius(bw / 3f, bw / 3f),
                        )
                        // Brillo de vidrio.
                        drawRoundRect(
                            Color.White.copy(alpha = 0.22f),
                            topLeft = Offset(x(i) - bw / 2f + bw * 0.18f, top + plotH - h + 1.dp.toPx()),
                            size = Size(bw * 0.22f, (h - 2.dp.toPx()).coerceAtLeast(0f)),
                            cornerRadius = CornerRadius(bw / 6f, bw / 6f),
                        )
                    }
                }
            }

            // Líneas.
            lines.forEach { line ->
                if (line.values.size != n) return@forEach
                val pts = line.values.mapIndexed { i, v -> Offset(x(i), y(v)) }
                val path = smoothPath(pts)
                val brush: Brush = line.colorFor?.let { f ->
                    val vmax = line.values.maxOrNull() ?: 0f
                    val vmin = line.values.minOrNull() ?: 0f
                    Brush.verticalGradient(listOf(f(vmax), f(vmin)), startY = y(vmax), endY = y(vmin) + 1f)
                } ?: Brush.linearGradient(listOf(line.color, line.color))
                if (line.fill) {
                    val area = Path().apply {
                        addPath(path)
                        lineTo(pts.last().x, top + plotH)
                        lineTo(pts.first().x, top + plotH)
                        close()
                    }
                    val base = line.colorFor?.let { it(line.values.maxOrNull() ?: 0f) } ?: line.color
                    drawPath(area, Brush.verticalGradient(listOf(base.copy(alpha = 0.42f), base.copy(alpha = 0.02f)), startY = top, endY = top + plotH))
                }
                val effect = if (line.dashed) PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())) else null
                if (!line.dashed) {
                    // Resplandor.
                    drawPath(path, brush, alpha = 0.25f, style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round))
                }
                drawPath(path, brush, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, pathEffect = effect))
            }
        }

        // Máximo y mínimo de la serie principal (o de las barras).
        val main = lines.firstOrNull { it.values.size == n }?.values ?: bars?.takeIf { it.size == n }
        if (main != null && reveal.value > 0.95f) {
            val iMax = main.indices.maxByOrNull { main[it] } ?: 0
            val iMin = main.indices.minByOrNull { main[it] } ?: 0
            val marks = mutableListOf(iMax)
            if (lines.isNotEmpty() && main[iMin] < main[iMax] && iMin != iMax) marks.add(iMin)
            if (highlight in 0 until n && highlight !in marks) marks.add(highlight)
            marks.forEach { i ->
                val p = Offset(x(i), y(main[i]))
                val accentDot = i == highlight
                drawCircle(Color.Black.copy(alpha = 0.25f), radius = 6.dp.toPx(), center = p + Offset(0f, 1.dp.toPx()))
                drawCircle(if (accentDot) Accent else Color.White, radius = 5.dp.toPx(), center = p)
                drawCircle(Color.White, radius = 2.dp.toPx(), center = p)
                val t = measurer.measure(valueLabel(main[i]), valueStyle)
                val tx = (p.x - t.size.width / 2f).coerceIn(0f, size.width - t.size.width)
                val above = p.y - t.size.height - 6.dp.toPx()
                val ty = if (above < 0f) p.y + 8.dp.toPx() else above
                drawText(t, topLeft = Offset(tx, ty))
            }
        }

        // Etiquetas de hora (y flechas de viento).
        for (i in 0 until n step every) {
            val t = measurer.measure(hourLabels[i], if (i == highlight) small.copy(color = Accent, fontWeight = FontWeight.Bold) else small)
            val tx = (x(i) - t.size.width / 2f).coerceIn(0f, size.width - t.size.width)
            val ty = top + plotH + 6.dp.toPx()
            drawText(t, topLeft = Offset(tx, ty))
            if (arrows != null && i < arrows.size) {
                windArrow(Offset(x(i), ty + labelH + arrowH / 2f + 2.dp.toPx()), arrows[i], 7.dp.toPx())
            }
        }
    }
}

/** Curva suave sin sobrepasos (controles en el punto medio horizontal). */
private fun smoothPath(pts: List<Offset>): Path = Path().apply {
    if (pts.isEmpty()) return@apply
    moveTo(pts[0].x, pts[0].y)
    for (i in 1 until pts.size) {
        val a = pts[i - 1]
        val b = pts[i]
        val mx = (a.x + b.x) / 2f
        cubicTo(mx, a.y, mx, b.y, b.x, b.y)
    }
}

/** Flechita que apunta hacia donde va el viento (deg = de dónde viene). */
private fun DrawScope.windArrow(center: Offset, deg: Int, r: Float) {
    rotate(((deg + 180) % 360).toFloat(), pivot = center) {
        val p = Path().apply {
            moveTo(center.x, center.y - r)
            lineTo(center.x + r * 0.62f, center.y + r * 0.8f)
            lineTo(center.x, center.y + r * 0.35f)
            lineTo(center.x - r * 0.62f, center.y + r * 0.8f)
            close()
        }
        drawPath(p, Color.White.copy(alpha = 0.85f))
    }
}

/** Barra de niveles con degradado y una perilla blanca en la posición actual. */
@Composable
fun LevelBar(fraction: Float, colors: List<Color>, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(fraction) { anim.animateTo(fraction.coerceIn(0f, 1f), tween(800, easing = FastOutSlowInEasing)) }
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val h = 8.dp.toPx()
        val y0 = (size.height - h) / 2f
        drawRoundRect(
            Brush.horizontalGradient(colors),
            topLeft = Offset(0f, y0),
            size = Size(size.width, h),
            cornerRadius = CornerRadius(h / 2f, h / 2f),
        )
        drawRoundRect(
            Color.White.copy(alpha = 0.25f),
            topLeft = Offset(h / 2f, y0 + 1.dp.toPx()),
            size = Size(size.width - h, h * 0.3f),
            cornerRadius = CornerRadius(h, h),
        )
        val x = (size.width * anim.value).coerceIn(size.height / 2f, size.width - size.height / 2f)
        drawCircle(Color.Black.copy(alpha = 0.3f), radius = size.height / 2f + 1.dp.toPx(), center = Offset(x, size.height / 2f + 1.dp.toPx()))
        drawCircle(Color.White, radius = size.height / 2f, center = Offset(x, size.height / 2f))
    }
}

/** Brújula grande de vidrio con la flecha animada hacia donde sopla el viento. */
@OptIn(ExperimentalTextApi::class)
@Composable
fun BigCompass(deg: Int, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val letter = MaterialTheme.typography.titleMedium.copy(color = TextSoft, shadow = null)
    val target = ((deg + 180) % 360).toFloat()
    val angle = remember { Animatable(target - 140f) }
    LaunchedEffect(target) { angle.animateTo(target, spring(dampingRatio = 0.42f, stiffness = 28f)) }

    Canvas(modifier.widthIn(max = 260.dp).fillMaxWidth().aspectRatio(1f)) {
        val c = center
        val r = size.minDimension / 2f - 2.dp.toPx()
        drawCircle(
            Brush.radialGradient(listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.05f)), center = c, radius = r),
            radius = r, center = c,
        )
        drawCircle(Color.White.copy(alpha = 0.4f), radius = r, center = c, style = Stroke(1.5.dp.toPx()))
        // Brillo superior.
        drawArc(
            Color.White.copy(alpha = 0.18f), startAngle = 200f, sweepAngle = 140f, useCenter = false,
            topLeft = Offset(c.x - r * 0.9f, c.y - r * 0.9f), size = Size(r * 1.8f, r * 1.8f),
            style = Stroke(r * 0.06f, cap = StrokeCap.Round),
        )
        // Marcas.
        for (a in 0 until 360 step 10) {
            val long = a % 45 == 0
            val rad = (a - 90) * PI / 180.0
            val r1 = r * (if (long) 0.80f else 0.86f)
            val r2 = r * 0.92f
            drawLine(
                Color.White.copy(alpha = if (long) 0.7f else 0.3f),
                Offset(c.x + (r1 * cos(rad)).toFloat(), c.y + (r1 * sin(rad)).toFloat()),
                Offset(c.x + (r2 * cos(rad)).toFloat(), c.y + (r2 * sin(rad)).toFloat()),
                strokeWidth = (if (long) 2.dp else 1.dp).toPx(),
                cap = StrokeCap.Round,
            )
        }
        listOf("N" to 0, "E" to 90, "S" to 180, "O" to 270).forEach { (txt, a) ->
            val t = measurer.measure(txt, if (txt == "N") letter.copy(color = Accent) else letter)
            val rad = (a - 90) * PI / 180.0
            val rr = r * 0.64f
            drawText(t, topLeft = Offset(c.x + (rr * cos(rad)).toFloat() - t.size.width / 2f, c.y + (rr * sin(rad)).toFloat() - t.size.height / 2f))
        }
        // Flecha.
        rotate(angle.value, pivot = c) {
            val head = Path().apply {
                moveTo(c.x, c.y - r * 0.74f)
                lineTo(c.x + r * 0.13f, c.y - r * 0.40f)
                lineTo(c.x + r * 0.04f, c.y - r * 0.42f)
                lineTo(c.x + r * 0.04f, c.y + r * 0.50f)
                lineTo(c.x - r * 0.04f, c.y + r * 0.50f)
                lineTo(c.x - r * 0.04f, c.y - r * 0.42f)
                lineTo(c.x - r * 0.13f, c.y - r * 0.40f)
                close()
            }
            translate(top = 2.dp.toPx()) { drawPath(head, Color.Black.copy(alpha = 0.25f)) }
            drawPath(head, Brush.verticalGradient(listOf(AccentLight, Accent, AccentDeep), startY = c.y - r * 0.74f, endY = c.y + r * 0.5f))
            drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.05f, center = Offset(c.x, c.y + r * 0.5f))
        }
        drawCircle(Brush.verticalGradient(listOf(Color.White, Color(0xFFDDE6F5))), radius = r * 0.08f, center = c)
    }
}

/**
 * Arco del día: horizonte, recorrido punteado y el sol en su posición.
 * progress 0 = amanecer, 1 = atardecer; fuera de 0..1 es de noche (el sol queda bajo el horizonte, tenue).
 */
@Composable
fun SunArc(progress: Float, modifier: Modifier = Modifier) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(progress) { anim.animateTo(progress.coerceIn(0f, 1f), tween(1200, easing = FastOutSlowInEasing)) }
    val night = progress <= 0f || progress >= 1f
    Canvas(modifier.fillMaxWidth().height(160.dp)) {
        val padX = 22.dp.toPx()
        val horizon = size.height - 22.dp.toPx()
        val rx = (size.width - padX * 2) / 2f
        val ry = min(horizon - 18.dp.toPx(), rx)
        val cx = size.width / 2f
        val rect = Rect(cx - rx, horizon - ry, cx + rx, horizon + ry)
        val arc = Path().apply { arcTo(rect, 180f, 180f, true) }

        drawLine(Color.White.copy(alpha = 0.35f), Offset(0f, horizon), Offset(size.width, horizon), 1.5.dp.toPx())
        drawPath(arc, Color.White.copy(alpha = 0.35f), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 6.dp.toPx()))))

        val p = anim.value
        val a = (180f + 180f * p) * PI.toFloat() / 180f
        val sun = Offset(cx + rx * cos(a), horizon + ry * sin(a))
        if (!night) {
            val done = Path().apply {
                arcTo(rect, 180f, 180f * p, true)
                lineTo(sun.x, horizon)
                lineTo(cx - rx, horizon)
                close()
            }
            drawPath(done, Brush.verticalGradient(listOf(Accent.copy(alpha = 0.45f), Accent.copy(alpha = 0.03f)), startY = horizon - ry, endY = horizon))
            val doneArc = Path().apply { arcTo(rect, 180f, 180f * p, true) }
            drawPath(doneArc, Brush.horizontalGradient(listOf(AccentDeep, Accent)), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            drawCircle(Brush.radialGradient(listOf(Accent.copy(alpha = 0.55f), Color.Transparent), center = sun, radius = 30.dp.toPx()), radius = 30.dp.toPx(), center = sun)
            drawCircle(Brush.radialGradient(listOf(Color.White, AccentLight, Accent), center = sun - Offset(3.dp.toPx(), 3.dp.toPx()), radius = 12.dp.toPx()), radius = 11.dp.toPx(), center = sun)
        } else {
            // De noche: el sol descansa bajo el horizonte.
            val side = if (progress >= 1f) cx + rx else cx - rx
            drawCircle(Accent.copy(alpha = 0.35f), radius = 8.dp.toPx(), center = Offset(side, horizon + 8.dp.toPx()))
        }
        drawCircle(Color.White.copy(alpha = 0.7f), radius = 3.dp.toPx(), center = Offset(cx - rx, horizon))
        drawCircle(Color.White.copy(alpha = 0.7f), radius = 3.dp.toPx(), center = Offset(cx + rx, horizon))
    }
}
