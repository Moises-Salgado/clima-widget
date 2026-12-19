package cl.moises.climawidget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasurePolicy
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.max

/* ---------- Reglas de adaptación ---------- */

/** Pantalla angosta (< 340 dp) o letra del sistema grande (≥ 1,3×): grillas a 1 columna. */
@Composable
fun isCompactLayout(): Boolean {
    val cfg = LocalConfiguration.current
    val fontScale = LocalDensity.current.fontScale
    return cfg.screenWidthDp < 340 || fontScale >= 1.3f
}

/** Ancho fijo que crece con la letra del sistema (hasta 1,35×), para celdas de horas, columnas, etc. */
@Composable
fun scaledDp(base: Dp): Dp = base * LocalDensity.current.fontScale.coerceIn(1f, 1.35f)

/**
 * Grilla de tarjetas: 2 columnas de igual alto, o 1 columna si la pantalla es angosta o la letra es grande.
 * Cada celda recibe el Modifier que debe usar (weight + alto completo, o ancho completo).
 * Importante: las celdas no deben usar BoxWithConstraints ni Lazy* (se miden con intrínsecos).
 */
@Composable
fun AdaptiveGrid(
    cells: List<@Composable (Modifier) -> Unit>,
    modifier: Modifier = Modifier,
    spacing: Dp = 12.dp,
    forceSingle: Boolean = false,
) {
    val single = forceSingle || isCompactLayout()
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing)) {
        if (single) {
            cells.forEach { cell -> cell(Modifier.fillMaxWidth()) }
        } else {
            cells.chunked(2).forEach { row ->
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                ) {
                    row.forEach { cell -> cell(Modifier.weight(1f).fillMaxHeight()) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/* ---------- Texto que se achica solo ---------- */

/** Número grande con la unidad más chica al lado: "2" + "km/h". La unidad escala junto con el número. */
fun valueUnit(value: String, unit: String, unitScale: Float = 0.5f): AnnotatedString = buildAnnotatedString {
    append(value)
    if (unit.isNotEmpty()) {
        withStyle(SpanStyle(fontSize = unitScale.em, fontWeight = FontWeight.Medium)) {
            append('\u00A0')
            append(unit)
        }
    }
}

@Composable
fun AutoSizeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    maxLines: Int = 1,
    minScale: Float = 0.5f,
    textAlign: TextAlign = TextAlign.Start,
) = AutoSizeText(AnnotatedString(text), modifier, style, color, maxLines, minScale, textAlign)

/**
 * Texto que baja su tamaño hasta caber en el ancho disponible, sin partir palabras
 * (si una palabra tendría que cortarse, se achica en vez de cortarla).
 * Si ni al tamaño mínimo cabe, termina en "…".
 * Es un Layout propio (no subcomposición): funciona dentro de filas con IntrinsicSize.
 */
@OptIn(ExperimentalTextApi::class)
@Composable
fun AutoSizeText(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyMedium,
    color: Color = Color.Unspecified,
    maxLines: Int = 1,
    minScale: Float = 0.5f,
    textAlign: TextAlign = TextAlign.Start,
) {
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val contentColor = LocalContentColor.current
    val finalColor = when {
        color.isSpecified -> color
        style.color.isSpecified -> style.color
        else -> contentColor
    }
    val merged = style.copy(color = finalColor, textAlign = textAlign)
    val fitter = remember(text, merged, maxLines, minScale, measurer) { TextFitter(measurer, text, merged, maxLines.coerceAtLeast(1), minScale) }
    val last = remember { mutableStateOf<TextLayoutResult?>(null) }
    val fillWidth = textAlign != TextAlign.Start && textAlign != TextAlign.Left

    val policy = remember(fitter, fillWidth) {
        object : MeasurePolicy {
            override fun MeasureScope.measure(measurables: List<Measurable>, constraints: Constraints): MeasureResult {
                val r = fitter.fit(constraints.maxWidth)
                last.value = r
                val natural = if (fillWidth && constraints.hasBoundedWidth) constraints.maxWidth else fitter.contentWidth(r)
                val w = constraints.constrainWidth(natural)
                val h = constraints.constrainHeight(r.size.height)
                return layout(w, h) {}
            }

            override fun IntrinsicMeasureScope.minIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
                fitter.fit(width).size.height

            override fun IntrinsicMeasureScope.maxIntrinsicHeight(measurables: List<IntrinsicMeasurable>, width: Int): Int =
                fitter.fit(width).size.height

            override fun IntrinsicMeasureScope.minIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
                fitter.minWidth()

            override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurables: List<IntrinsicMeasurable>, height: Int): Int =
                fitter.maxWidth()
        }
    }

    Layout(
        content = {},
        modifier = modifier
            .semantics { contentDescription = text.text }
            .drawBehind {
                val r = last.value ?: return@drawBehind
                // Una sola línea se mide a su ancho natural: la centramos (o alineamos al final) a mano.
                val factor = when (textAlign) {
                    TextAlign.Center -> 0.5f
                    TextAlign.End, TextAlign.Right -> 1f
                    else -> 0f
                }
                val x = ((size.width - r.size.width) * factor).coerceAtLeast(0f)
                drawText(r, topLeft = Offset(x, 0f))
            },
        measurePolicy = policy,
    )
}

/** Calcula (y recuerda) el tamaño de letra que cabe en cada ancho. */
private class TextFitter(
    private val measurer: TextMeasurer,
    private val text: AnnotatedString,
    private val style: TextStyle,
    private val maxLines: Int,
    private val minScale: Float,
) {
    private val cache = HashMap<Int, TextLayoutResult>()
    private val baseSize: TextUnit = if (style.fontSize.isSpecified) style.fontSize else 14.sp

    private fun styleAt(scale: Float): TextStyle = style.copy(
        fontSize = baseSize * scale,
        lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else style.lineHeight,
        letterSpacing = if (style.letterSpacing.isSpecified) style.letterSpacing * scale else style.letterSpacing,
    )

    private fun measure(scale: Float, maxWidth: Int, ellipsis: Boolean): TextLayoutResult = measurer.measure(
        text = text,
        style = styleAt(scale),
        overflow = if (ellipsis) TextOverflow.Ellipsis else TextOverflow.Clip,
        softWrap = true,
        maxLines = maxLines,
        constraints = Constraints(maxWidth = maxWidth.coerceAtLeast(0)),
    )

    fun fit(maxWidth: Int): TextLayoutResult {
        cache[maxWidth]?.let { return it }
        var scale = 1f
        var result: TextLayoutResult
        while (true) {
            result = measure(scale, maxWidth, ellipsis = false)
            if (fits(result)) break
            if (scale <= minScale) {
                result = measure(scale, maxWidth, ellipsis = true)
                break
            }
            scale = max(minScale, scale * 0.92f)
        }
        if (cache.size > 12) cache.clear()
        cache[maxWidth] = result
        return result
    }

    private fun fits(r: TextLayoutResult): Boolean {
        if (r.hasVisualOverflow) return false
        val s = r.layoutInput.text.text
        for (i in 0 until r.lineCount - 1) {
            val end = r.getLineEnd(i)
            if (end <= 0 || end >= s.length) continue
            val a = s[end - 1]
            val b = s[end]
            // Se cortó dentro de una palabra (p. ej. "crecient|e" o "km/|h").
            if (!a.isWhitespace() && !b.isWhitespace() && a != '-' && a != '\n') return false
        }
        return true
    }

    fun contentWidth(r: TextLayoutResult): Int {
        var w = 0f
        for (i in 0 until r.lineCount) w = max(w, r.getLineRight(i))
        return ceil(w).toInt()
    }

    fun maxWidth(): Int = ceil(measure(1f, Constraints.Infinity, false).multiParagraph.intrinsics.maxIntrinsicWidth).toInt()

    fun minWidth(): Int = ceil(measure(1f, Constraints.Infinity, false).multiParagraph.intrinsics.minIntrinsicWidth * minScale).toInt()
}

/* ---------- Bordes que se desvanecen ---------- */

/**
 * Desvanece los bordes izquierdo/derecho del contenido (filas que se deslizan),
 * solo en el lado hacia donde queda contenido.
 */
fun Modifier.horizontalFadingEdges(
    edge: Dp = 28.dp,
    showStart: () -> Boolean,
    showEnd: () -> Boolean,
): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val e = edge.toPx().coerceAtMost(size.width / 3f)
        if (showStart()) {
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = e),
                topLeft = Offset.Zero,
                size = Size(e, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
        if (showEnd()) {
            drawRect(
                brush = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = size.width - e, endX = size.width),
                topLeft = Offset(size.width - e, 0f),
                size = Size(e, size.height),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/** Desvanece el borde superior de una lista que se desliza bajo un encabezado fijo. */
fun Modifier.topFadingEdge(edge: Dp = 18.dp, show: () -> Boolean): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        if (show()) {
            val e = edge.toPx().coerceAtMost(size.height / 3f)
            drawRect(
                brush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black), startY = 0f, endY = e),
                topLeft = Offset.Zero,
                size = Size(size.width, e),
                blendMode = BlendMode.DstIn,
            )
        }
    }

/**
 * El contenido que se desliza por debajo de la barra de estado se desvanece
 * (no se mezcla con la hora y la batería). Va ANTES de verticalScroll.
 */
@Composable
fun Modifier.fadeUnderStatusBar(extra: Dp = 22.dp): Modifier {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    return this
        .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        .drawWithContent {
            drawContent()
            val bar = top.toPx()
            val end = bar + extra.toPx()
            if (end > 0f) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0f to Color.Transparent,
                        (bar * 0.7f / end) to Color.Transparent,
                        1f to Color.Black,
                        startY = 0f,
                        endY = end,
                    ),
                    topLeft = Offset.Zero,
                    size = Size(size.width, end),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/** Franja degradada detrás de la barra de estado para que la hora y la batería se lean siempre. */
@Composable
fun StatusBarScrim(modifier: Modifier = Modifier) {
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        modifier
            .fillMaxWidth()
            .height(top + 14.dp)
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.38f),
                        0.65f to Color.Black.copy(alpha = 0.16f),
                        1f to Color.Transparent,
                    ),
                )
            },
    )
}
