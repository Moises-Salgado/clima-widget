package cl.moises.climawidget.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cl.moises.climawidget.core.Scene
import cl.moises.climawidget.wallpaper.SkyAnimator
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

val CardShape = RoundedCornerShape(24.dp)

/**
 * Vidrio: relleno blanco 14–18 % (degradado), brillo suave arriba y borde blanco ~30 %.
 * No usa blur (requiere API 31).
 */
fun Modifier.glass(shape: Shape = CardShape, strong: Boolean = false): Modifier {
    val top = if (strong) 0.24f else 0.18f
    val bottom = if (strong) 0.18f else 0.14f
    return this
        .clip(shape)
        .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = top), Color.White.copy(alpha = bottom))))
        .drawBehind {
            val h = size.height * 0.45f
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.10f),
                    1f to Color.Transparent,
                    startY = 0f,
                    endY = h,
                ),
                size = Size(size.width, h),
            )
        }
        .border(
            1.dp,
            Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.18f))),
            shape,
        )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    strong: Boolean = false,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val base = modifier.fillMaxWidth().glass(strong = strong)
    val m = if (onClick != null) base.clickable(onClick = onClick) else base
    Column(m.padding(padding), content = content)
}

@Composable
fun SectionTitle(text: String, icon: ImageVector? = null, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = TextSoft, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text.uppercase(Fmt.locale), style = MaterialTheme.typography.labelMedium, color = TextSoft)
    }
}

@Composable
fun ThinDivider(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
}

@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    val bg by animateColorAsState(if (selected) Accent else Color.White.copy(alpha = 0.12f), label = "chip")
    Row(
        modifier
            .clip(shape)
            .background(bg)
            .border(1.dp, if (selected) Color.White.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.3f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (selected) {
            Icon(Icons.Default.Check, contentDescription = null, tint = OnAccent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(4.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge.copy(shadow = null),
            color = if (selected) OnAccent else Color.White,
            maxLines = 1,
        )
    }
}

/** Fila de chips de una sola elección, desplazable si no cabe. */
@Composable
fun ChipRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    Row(
        modifier
            .fillMaxWidth()
            .horizontalFadingEdges(edge = 20.dp, showStart = { scroll.value > 0 }, showEnd = { scroll.value < scroll.maxValue })
            .horizontalScroll(scroll),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { i, label -> GlassChip(label, i == selected, { onSelect(i) }) }
    }
}

/** Botón brillante (glossy). primary = amarillo; si no, vidrio. */
@Composable
fun GlossButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = true,
    enabled: Boolean = true,
) {
    val shape = RoundedCornerShape(18.dp)
    val fill = if (primary) {
        Brush.verticalGradient(listOf(AccentLight, Accent, AccentDeep))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.14f)))
    }
    val fg = if (primary) OnAccent else Color.White
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clip(shape)
            .background(fill)
            .drawBehind {
                val h = size.height * 0.5f
                drawRoundRect(
                    brush = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.38f), 1f to Color.Transparent, startY = 0f, endY = h),
                    topLeft = Offset(4.dp.toPx(), 2.dp.toPx()),
                    size = Size(size.width - 8.dp.toPx(), h),
                    cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                )
            }
            .border(1.dp, Color.White.copy(alpha = if (primary) 0.7f else 0.35f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text,
                style = MaterialTheme.typography.labelLarge.copy(shadow = null),
                color = fg,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun SettingSwitch(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextFaint)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AccentDeep,
                checkedBorderColor = Color.White.copy(alpha = 0.6f),
                uncheckedThumbColor = Color.White.copy(alpha = 0.85f),
                uncheckedTrackColor = Color.White.copy(alpha = 0.14f),
                uncheckedBorderColor = Color.White.copy(alpha = 0.45f),
            ),
        )
    }
}

/**
 * Slider con título y valor. Mientras se arrastra solo cambia el estado local (y avisa con onLive);
 * al soltar llama a onCommit (ahí se guarda).
 */
@Composable
fun LabeledSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    label: (Float) -> String,
    onCommit: (Float) -> Unit,
    onLive: (Float) -> Unit = {},
    enabled: Boolean = true,
) {
    var v by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.5f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White, modifier = Modifier.weight(1f))
            Text(label(v), style = MaterialTheme.typography.titleMedium, color = Accent)
        }
        Slider(
            value = v,
            onValueChange = { v = it; onLive(it) },
            valueRange = range,
            steps = steps,
            enabled = enabled,
            onValueChangeFinished = { onCommit(v) },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Accent,
                inactiveTrackColor = Color.White.copy(alpha = 0.22f),
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
        )
    }
}

@Composable
fun Swatch(color: Int, selected: Boolean, onClick: () -> Unit, size: Dp = 38.dp) {
    val c = Color(color)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(lerp(c, Color.White, 0.35f), c)))
            .border(if (selected) 3.dp else 1.dp, if (selected) Color.White else Color.White.copy(alpha = 0.4f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = if (c.luminance() > 0.6f) Color.Black else Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/** Paleta en filas de 6. Si el color elegido no está en la lista, se muestra primero. */
@Composable
fun ColorPalette(colors: List<Int>, selected: Int, onPick: (Int) -> Unit) {
    val all = if (colors.contains(selected)) colors else listOf(selected) + colors
    // Tantos círculos por fila como quepan (pantallas angostas: 4 o 5; anchas: hasta 8).
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perRow = ((maxWidth + 10.dp) / 48.dp).toInt().coerceIn(3, 8)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            all.chunked(perRow).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { c -> Swatch(c, c == selected, { onPick(c) }) }
                }
            }
        }
    }
}

/** Fondo de la app: el cielo animado real del módulo de fondo de pantalla. */
@Composable
fun AnimatedSky(scene: Scene, running: Boolean, parallax: Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val animator = remember(density) { SkyAnimator(density).also { it.setScene(scene) } }
    LaunchedEffect(animator, scene) { animator.setScene(scene) }
    var frame by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(running) {
        if (running) {
            while (true) {
                withFrameNanos { frame = it }
            }
        }
    }
    Canvas(modifier) {
        val t = frame
        val w = size.width.toInt()
        val h = size.height.toInt()
        if (w > 0 && h > 0) {
            drawIntoCanvas { animator.draw(it.nativeCanvas, w, h, t, parallax.coerceIn(0f, 1f)) }
        }
    }
}

/** Papel tapiz de ejemplo con cuadros, para notar la transparencia del widget. */
@Composable
fun SampleWallpaper(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawRect(
            Brush.linearGradient(
                listOf(Color(0xFF5B4BDB), Color(0xFFE0609A), Color(0xFFFFB25B)),
                start = Offset.Zero,
                end = Offset(size.width, size.height),
            ),
        )
        val cell = 14.dp.toPx()
        val cols = (size.width / cell).toInt() + 1
        val rows = (size.height / cell).toInt() + 1
        for (y in 0 until rows) {
            for (x in 0 until cols) {
                if ((x + y) % 2 == 0) {
                    drawRect(Color.White.copy(alpha = 0.14f), topLeft = Offset(x * cell, y * cell), size = Size(cell, cell))
                }
            }
        }
    }
}

/** Dibujo de la luna en su fase. En el hemisferio sur la parte iluminada se ve al revés. */
@Composable
fun MoonDrawing(phase: Float, southern: Boolean, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f * 0.8f
        val c = center
        drawCircle(
            Brush.radialGradient(listOf(Color(0x55FFF4D6), Color.Transparent), center = c, radius = r * 1.35f),
            radius = r * 1.35f,
            center = c,
        )
        drawCircle(Color(0xD92A3550), radius = r, center = c)
        val p = ((phase % 1f) + 1f) % 1f
        if (p > 0.02f && p < 0.98f) {
            val k = cos(2.0 * PI * p).toFloat()
            val waxing = p < 0.5f
            val litRight = waxing != southern
            val crescent = k > 0f
            val ex = (abs(k) * r).coerceAtLeast(0.5f)
            val sweep = if (litRight) (if (crescent) -180f else 180f) else (if (crescent) 180f else -180f)
            val path = Path().apply {
                moveTo(c.x, c.y - r)
                arcTo(Rect(c.x - r, c.y - r, c.x + r, c.y + r), -90f, if (litRight) 180f else -180f, false)
                arcTo(Rect(c.x - ex, c.y - r, c.x + ex, c.y + r), 90f, sweep, false)
                close()
            }
            drawPath(path, Brush.radialGradient(listOf(Color(0xFFFFFBEA), Color(0xFFEFDFAE)), center = c, radius = r))
        }
        drawCircle(Color.White.copy(alpha = 0.35f), radius = r, center = c, style = Stroke(1.dp.toPx()))
    }
}

/** Brújula con flecha hacia donde va el viento (deg = de dónde viene). */
@Composable
fun WindCompass(deg: Int, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val r = size.minDimension / 2f - 2.dp.toPx()
        drawCircle(Color.White.copy(alpha = 0.35f), radius = r, center = center, style = Stroke(1.5.dp.toPx()))
        rotate(((deg + 180) % 360).toFloat()) {
            val p = Path().apply {
                moveTo(center.x, center.y - r * 0.8f)
                lineTo(center.x + r * 0.34f, center.y + r * 0.5f)
                lineTo(center.x, center.y + r * 0.22f)
                lineTo(center.x - r * 0.34f, center.y + r * 0.5f)
                close()
            }
            drawPath(p, Accent)
        }
    }
}

/** Barra fina de progreso de vidrio (humedad, UV…). */
@Composable
fun MeterBar(fraction: Float, brush: Brush, modifier: Modifier = Modifier) {
    Canvas(modifier.fillMaxWidth().height(6.dp)) {
        val r = size.height / 2f
        drawRoundRect(Color.White.copy(alpha = 0.18f), cornerRadius = CornerRadius(r, r))
        val w = (size.width * fraction.coerceIn(0f, 1f)).coerceAtLeast(size.height)
        drawRoundRect(brush, size = Size(w, size.height), cornerRadius = CornerRadius(r, r))
    }
}

private val TempStops = listOf(
    -5.0 to Color(0xFF9DB8FF),
    5.0 to Color(0xFF7FD6F5),
    12.0 to Color(0xFF7CE0B8),
    18.0 to Color(0xFFC8E86B),
    24.0 to Color(0xFFFFD45C),
    30.0 to Color(0xFFFF9248),
    36.0 to Color(0xFFFF5A5F),
)

/** Color según temperatura, para las barras de rango. */
fun tempColor(c: Double): Color {
    if (c <= TempStops.first().first) return TempStops.first().second
    for (i in 1 until TempStops.size) {
        val (t1, c1) = TempStops[i]
        if (c <= t1) {
            val (t0, c0) = TempStops[i - 1]
            return lerp(c0, c1, ((c - t0) / (t1 - t0)).toFloat())
        }
    }
    return TempStops.last().second
}
