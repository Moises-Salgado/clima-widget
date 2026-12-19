package cl.moises.climawidget.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Air
import cl.moises.climawidget.core.Hour
import cl.moises.climawidget.core.MoonPhase
import cl.moises.climawidget.core.Quake
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherCodes
import cl.moises.climawidget.data.QuakeText
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt

/** Detalles a pantalla completa. La clave es texto para conservarla al rotar la pantalla. */
object Details {
    const val WIND = "viento"
    const val HUMIDITY = "humedad"
    const val UV = "uv"
    const val AIR = "aire"
    const val SUN = "sol"
    const val MOON = "luna"
    const val QUAKES = "sismos"
    private const val DAY = "dia:"

    fun day(date: Long, hour: Long = -1L): String = "$DAY$date:$hour"

    /** (fecha del día, hora destacada o -1), o null si la clave no es de un día. */
    fun parseDay(key: String): Pair<Long, Long>? {
        if (!key.startsWith(DAY)) return null
        val parts = key.removePrefix(DAY).split(':')
        val date = parts.getOrNull(0)?.toLongOrNull() ?: return null
        return date to (parts.getOrNull(1)?.toLongOrNull() ?: -1L)
    }
}

private const val SYNODIC = 29.530588853
private const val DAY_MS = 86_400_000L
private const val HOUR_MS = 3_600_000L

/** Datos v2.1 por hora presentes (un caché viejo trae humedad 0 en todas las horas). */
private fun hasHourDetail(w: Weather): Boolean = w.hourly.any { it.humidity > 0 }

/** Datos v2.1 por día presentes. */
private fun hasDayDetail(w: Weather): Boolean = w.daily.any { it.windMaxKmh > 0.0 || it.daylightSec > 0.0 }

private fun next24(w: Weather, now: Long): List<Hour> = w.hourly.filter { it.time > now - HOUR_MS }.take(24)

private fun tempValue(c: Double, f: Boolean): Float = (if (f) c * 9.0 / 5.0 + 32.0 else c).toFloat()

private val Dash = AnnotatedString("—")

/**
 * Capa de detalle: entra deslizándose desde abajo sobre el mismo cielo animado.
 * El botón/gesto atrás la cierra.
 */
@Composable
fun DetailHost(key: String?, vm: AppViewModel, now: Long, onClose: () -> Unit) {
    // Conserva la última clave para poder animar la salida.
    val held = remember { arrayOfNulls<String>(1) }
    if (key != null) held[0] = key
    val shown = key ?: held[0]
    BackHandler(enabled = key != null, onBack = onClose)
    AnimatedVisibility(
        visible = key != null,
        enter = slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it } + fadeIn(tween(260)),
        exit = slideOutVertically(tween(320, easing = FastOutSlowInEasing)) { it } + fadeOut(tween(260)),
    ) {
        if (shown != null) DetailContent(shown, vm.weather, vm.settings, now, onClose)
    }
}

@Composable
private fun DetailContent(key: String, w: Weather?, s: Settings, now: Long, onClose: () -> Unit) {
    val day = Details.parseDay(key)
    val title = when {
        day != null -> Fmt.dateLong(day.first, Fmt.zone(w))
        key == Details.WIND -> stringResource(R.string.ui_viento)
        key == Details.HUMIDITY -> stringResource(R.string.ui_humedad)
        key == Details.UV -> stringResource(R.string.ui_uv)
        key == Details.AIR -> stringResource(R.string.ui_aire)
        key == Details.SUN -> stringResource(R.string.ui_sol)
        key == Details.MOON -> stringResource(R.string.ui_luna)
        key == Details.QUAKES -> stringResource(R.string.ui_sismos_titulo)
        else -> ""
    }
    DetailFrame(title, onClose) {
        if (key == Details.MOON) {
            MoonDetail(w, now)
        } else if (w == null) {
            GlassCard { Text(stringResource(R.string.ui_sin_datos), style = MaterialTheme.typography.bodyLarge, color = Color.White) }
        } else when {
            day != null -> DayDetail(w, s, now, day.first, day.second)
            key == Details.WIND -> WindDetail(w, s, now)
            key == Details.HUMIDITY -> HumidityDetail(w, s, now)
            key == Details.UV -> UvDetail(w, s, now)
            key == Details.AIR -> AirDetail(w.air, Fmt.zone(w), s, now)
            key == Details.SUN -> SunDetail(w, s, now)
            key == Details.QUAKES -> QuakesDetail(w, s, now)
        }
    }
}

@Composable
private fun DetailFrame(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.20f), Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.30f)),
                ),
            )
            // Absorbe los toques para que no lleguen a la pantalla de abajo.
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 14.dp, top = 10.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AutoSizeText(
                    title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    maxLines = 2,
                    minScale = 0.6f,
                )
                Spacer(Modifier.width(10.dp))
                Box(
                    Modifier
                        .size(46.dp)
                        .glass(CircleShape, strong = true)
                        .clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ui_cerrar), tint = Color.White)
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .topFadingEdge { scroll.value > 0 }
                    .verticalScroll(scroll)
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp)
                    .navigationBarsPadding()
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content,
            )
        }
    }
}

/* ---------- Piezas comunes ---------- */

@Composable
private fun StatTile(
    label: String,
    value: AnnotatedString,
    modifier: Modifier,
    note: String? = null,
    valueColor: Color = Color.White,
    valueLines: Int = 1,
) {
    Column(modifier.glass().padding(14.dp)) {
        AutoSizeText(
            label.uppercase(Fmt.locale),
            style = MaterialTheme.typography.labelMedium,
            color = TextSoft,
            maxLines = 2,
            minScale = 0.7f,
        )
        Spacer(Modifier.height(6.dp))
        AutoSizeText(value, style = MaterialTheme.typography.headlineSmall, color = valueColor, maxLines = valueLines, minScale = 0.45f)
        if (note != null) {
            Spacer(Modifier.height(4.dp))
            Text(note, style = MaterialTheme.typography.bodySmall, color = TextSoft)
        }
    }
}

@Composable
private fun Legend(items: List<Pair<Color, String>>) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (c, t) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(c))
                Spacer(Modifier.width(6.dp))
                Text(t, style = MaterialTheme.typography.labelMedium, color = TextSoft)
            }
        }
    }
}

@Composable
private fun LevelPill(text: String, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.3f), color)))
            .border(1.dp, Color.White.copy(alpha = 0.6f), shape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    ) {
        AutoSizeText(
            text,
            style = MaterialTheme.typography.titleMedium.copy(shadow = null),
            color = Color(0xFF1E1A10),
            minScale = 0.6f,
        )
    }
}

@Composable
private fun Paragraph(text: String, color: Color = TextSoft) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
}

/** Círculo de color con la magnitud del sismo. */
@Composable
fun MagnitudeBadge(magnitude: Double, size: Dp) {
    val col = quakeColor(magnitude)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(lerp(col, Color.White, 0.25f), col.copy(alpha = 0.8f))))
            .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        AutoSizeText(
            Fmt.decimal(magnitude),
            modifier = Modifier.padding(horizontal = 6.dp),
            style = MaterialTheme.typography.titleLarge.copy(shadow = null, fontWeight = FontWeight.ExtraBold),
            color = Color(0xFF2A1A00),
            minScale = 0.5f,
        )
    }
}

fun quakeColor(m: Double): Color = when {
    m < 4.0 -> Color(0xFF7BE0A0)
    m < 5.0 -> Color(0xFFFFD45C)
    m < 6.0 -> Color(0xFFFF9F43)
    else -> Color(0xFFFF5A5F)
}

/* ---------- Fila de horas (Hoy y detalle del día) ---------- */

@Composable
fun HourStripCard(
    title: String,
    hours: List<Hour>,
    z: ZoneId,
    f: Boolean,
    use24h: Boolean,
    highlight: Int,
    firstIsNow: Boolean,
    showWind: Boolean,
    onClick: ((Hour) -> Unit)?,
) {
    if (hours.isEmpty()) return
    val state = rememberLazyListState(initialFirstVisibleItemIndex = (highlight - 1).coerceIn(0, hours.size - 1))
    val now = stringResource(R.string.ui_ahora)
    Column(Modifier.fillMaxWidth().glass().padding(vertical = 14.dp)) {
        SectionTitle(title, modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(10.dp))
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalFadingEdges(showStart = { state.canScrollBackward }, showEnd = { state.canScrollForward }),
        ) {
            itemsIndexed(hours) { i, h ->
                HourCell(
                    h = h,
                    label = if (firstIsNow && i == 0) now else Fmt.hourLabel(h.time, z, use24h),
                    selected = i == highlight,
                    f = f,
                    showWind = showWind,
                    onClick = onClick?.let { cb -> { cb(h) } },
                )
            }
        }
    }
}

@Composable
private fun HourCell(h: Hour, label: String, selected: Boolean, f: Boolean, showWind: Boolean, onClick: (() -> Unit)?) {
    val shape = RoundedCornerShape(18.dp)
    var m = Modifier.width(scaledDp(60.dp)).clip(shape)
    if (selected) m = m.background(Color.White.copy(alpha = 0.16f)).border(1.dp, Color.White.copy(alpha = 0.3f), shape)
    if (onClick != null) m = m.clickable(onClick = onClick)
    Column(m.padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AutoSizeText(
            label,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else TextSoft,
            textAlign = TextAlign.Center,
            minScale = 0.6f,
        )
        Spacer(Modifier.height(6.dp))
        Image(painterResource(WeatherCodes.icon(h.code, h.isDay)), contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(6.dp))
        AutoSizeText(
            WeatherCodes.temp(h.temp, f),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
            minScale = 0.6f,
        )
        AutoSizeText(
            if (h.precipProb >= 10) stringResource(R.string.ui_porcentaje, h.precipProb) else " ",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = RainBlue,
            textAlign = TextAlign.Center,
            minScale = 0.6f,
        )
        if (showWind) {
            AutoSizeText(
                valueUnit(h.windKmh.roundToInt().toString(), stringResource(R.string.ui_unidad_kmh), 0.8f),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.labelSmall,
                color = TextFaint,
                textAlign = TextAlign.Center,
                minScale = 0.6f,
            )
        }
    }
}

/* ---------- Viento ---------- */

private val BeaufortLimits = intArrayOf(1, 6, 12, 20, 29, 39, 50, 62, 75, 89, 103, 118)

private fun beaufort(kmh: Double): Int {
    val i = BeaufortLimits.indexOfFirst { kmh < it }
    return if (i < 0) 12 else i
}

private fun beaufortColor(force: Int): Color {
    val stops = listOf(Color(0xFF9AD8FF), Color(0xFF7BE0A0), Color(0xFFFFD45C), Color(0xFFFF9248), Color(0xFFFF5A5F), Color(0xFFB57BFF))
    val t = force / 12f * (stops.size - 1)
    val i = t.toInt().coerceIn(0, stops.size - 2)
    return lerp(stops[i], stops[i + 1], t - i)
}

@Composable
private fun WindDetail(w: Weather, s: Settings, now: Long) {
    val c = w.current
    val z = Fmt.zone(w)
    val detail = hasHourDetail(w)
    val dayDetail = hasDayDetail(w)
    val hours = next24(w, now)
    val today = Fmt.today(w, now)
    val kmh = stringResource(R.string.ui_unidad_kmh)

    GlassCard(strong = true) {
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                SectionTitle(stringResource(R.string.ui_velocidad))
                AutoSizeText(valueUnit(c.windKmh.roundToInt().toString(), kmh), style = MaterialTheme.typography.displaySmall, color = Color.White, minScale = 0.45f)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                SectionTitle(stringResource(R.string.ui_rafagas))
                val g = if (detail || c.gustsKmh > 0.0) valueUnit(c.gustsKmh.roundToInt().toString(), kmh) else Dash
                AutoSizeText(g, style = MaterialTheme.typography.displaySmall, color = Accent, minScale = 0.45f)
            }
        }
        Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            BigCompass(c.windDirDeg)
        }
        Spacer(Modifier.height(10.dp))
        AutoSizeText(
            stringResource(R.string.ui_viento_viene, WeatherCodes.windDir(c.windDirDeg), c.windDirDeg),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minScale = 0.7f,
        )
    }

    val force = beaufort(c.windKmh)
    val names = stringArrayResource(R.array.ui_beaufort_nombres)
    val effects = stringArrayResource(R.array.ui_beaufort_efectos)
    GlassCard {
        SectionTitle(stringResource(R.string.ui_beaufort_titulo))
        Spacer(Modifier.height(8.dp))
        AutoSizeText(
            stringResource(R.string.ui_beaufort_fuerza, force, names.getOrElse(force) { "" }),
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            maxLines = 2,
            minScale = 0.7f,
        )
        Spacer(Modifier.height(4.dp))
        Paragraph(effects.getOrElse(force) { "" })
        Spacer(Modifier.height(14.dp))
        BeaufortScale(force)
    }

    if (detail && hours.size >= 2) {
        GlassCard {
            SectionTitle(stringResource(R.string.ui_viento_24h))
            Spacer(Modifier.height(8.dp))
            Legend(listOf(RainBlue to stringResource(R.string.ui_viento), Accent to stringResource(R.string.ui_rafagas)))
            Spacer(Modifier.height(6.dp))
            HourChart(
                times = hours.map { it.time },
                zone = z,
                use24h = s.use24h,
                valueLabel = { it.roundToInt().toString() },
                lines = listOf(
                    ChartLine(hours.map { it.windKmh.toFloat() }, RainBlue),
                    ChartLine(hours.map { it.gustsKmh.toFloat() }, Accent, fill = false, dashed = true),
                ),
                yMin = 0f,
                highlight = 0,
                arrows = hours.map { it.windDirDeg },
            )
        }
    }

    val maxWind = today?.windMaxKmh?.takeIf { dayDetail && it > 0.0 }
    val maxGust = today?.gustMaxKmh?.takeIf { dayDetail && it > 0.0 }
    AdaptiveGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { m ->
                StatTile(
                    stringResource(R.string.ui_viento_max_dia),
                    maxWind?.let { valueUnit(it.roundToInt().toString(), kmh) } ?: Dash,
                    m,
                    note = maxGust?.let { stringResource(R.string.ui_rafagas_valor, it.roundToInt()) },
                )
            },
            { m ->
                StatTile(
                    stringResource(R.string.ui_direccion_dominante),
                    if (today != null && dayDetail) AnnotatedString(WeatherCodes.windDir(today.windDirDeg)) else Dash,
                    m,
                )
            },
        ),
    )
}

@Composable
private fun BeaufortScale(force: Int) {
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val gap = 3.dp.toPx()
        val segW = (size.width - gap * 12) / 13f
        for (i in 0..12) {
            val x = i * (segW + gap)
            val active = i == force
            val h = if (active) size.height else size.height * 0.55f
            val y = (size.height - h) / 2f
            val col = beaufortColor(i)
            drawRoundRect(
                Brush.verticalGradient(listOf(lerp(col, Color.White, 0.3f), col.copy(alpha = if (i <= force) 0.95f else 0.35f)), startY = y, endY = y + h),
                topLeft = Offset(x, y),
                size = Size(segW, h),
                cornerRadius = CornerRadius(segW / 3f, segW / 3f),
            )
            if (active) {
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(x, y),
                    size = Size(segW, h),
                    cornerRadius = CornerRadius(segW / 3f, segW / 3f),
                    style = Stroke(2.dp.toPx()),
                )
            }
        }
    }
}

/* ---------- Humedad ---------- */

private fun humidityFeel(dew: Double?, humidity: Int): Int = if (dew != null) {
    when {
        dew < 10.0 -> R.string.ui_hum_seco
        dew < 16.0 -> R.string.ui_hum_comodo
        dew < 20.0 -> R.string.ui_hum_humedo
        else -> R.string.ui_hum_bochornoso
    }
} else {
    when {
        humidity < 30 -> R.string.ui_hum_seco
        humidity < 65 -> R.string.ui_hum_comodo
        humidity < 85 -> R.string.ui_hum_humedo
        else -> R.string.ui_hum_bochornoso
    }
}

@Composable
private fun HumidityDetail(w: Weather, s: Settings, now: Long) {
    val c = w.current
    val z = Fmt.zone(w)
    val detail = hasHourDetail(w)
    val hours = next24(w, now)

    GlassCard(strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AutoSizeText(
                valueUnit(c.humidity.toString(), "%", 0.55f),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.displayMedium,
                color = Color.White,
                minScale = 0.5f,
            )
            Spacer(Modifier.width(12.dp))
            WaterDrop(c.humidity / 100f, Modifier.size(width = 62.dp, height = 84.dp))
        }
        Spacer(Modifier.height(10.dp))
        MeterBar(c.humidity / 100f, Brush.horizontalGradient(listOf(Color(0xFF7FD6F5), RainBlue, Color(0xFF6FA8FF))))
    }

    AdaptiveGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { m ->
                StatTile(
                    stringResource(R.string.ui_punto_rocio),
                    if (detail) AnnotatedString(WeatherCodes.temp(c.dewPoint, s.fahrenheit)) else Dash,
                    m,
                )
            },
            { m ->
                StatTile(
                    stringResource(R.string.ui_sensacion_corta),
                    AnnotatedString(stringResource(humidityFeel(if (detail) c.dewPoint else null, c.humidity))),
                    m,
                )
            },
        ),
    )

    GlassCard { Paragraph(stringResource(R.string.ui_hum_explica)) }

    if (detail && hours.size >= 2) {
        GlassCard {
            SectionTitle(stringResource(R.string.ui_humedad_24h))
            Spacer(Modifier.height(6.dp))
            HourChart(
                times = hours.map { it.time },
                zone = z,
                use24h = s.use24h,
                valueLabel = { pctText(it.roundToInt()) },
                lines = listOf(ChartLine(hours.map { it.humidity.toFloat() }, RainBlue)),
                yMin = 0f,
                yMax = 100f,
                highlight = 0,
            )
            Spacer(Modifier.height(6.dp))
            Paragraph(stringResource(R.string.ui_humedad_rango, hours.minOf { it.humidity }, hours.maxOf { it.humidity }))
        }
    }
}

private fun pctText(percent: Int): String = "$percent%"

/** Gota de vidrio llena hasta el nivel de humedad. */
@Composable
private fun WaterDrop(level: Float, modifier: Modifier) {
    Canvas(modifier) {
        val r = size.width / 2f * 0.92f
        val cx = size.width / 2f
        val cy = size.height - r - 1.dp.toPx()
        val d = cy - 1.dp.toPx()
        val alpha = acos((r / d).coerceIn(-1f, 1f)) * 180f / PI.toFloat()
        val start = -90f + alpha
        val drop = Path().apply {
            moveTo(cx, 1.dp.toPx())
            arcTo(Rect(cx - r, cy - r, cx + r, cy + r), start, 360f - 2f * alpha, false)
            close()
        }
        drawPath(drop, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.06f))))
        clipPath(drop) {
            val top = size.height * (1f - level.coerceIn(0f, 1f))
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFBFE9FF), RainBlue, Color(0xFF5E9BFF)), startY = top, endY = size.height),
                topLeft = Offset(0f, top),
                size = Size(size.width, size.height - top),
            )
            drawCircle(Color.White.copy(alpha = 0.35f), radius = r * 0.18f, center = Offset(cx - r * 0.4f, cy - r * 0.2f))
        }
        drawPath(drop, Color.White.copy(alpha = 0.6f), style = Stroke(1.5.dp.toPx()))
    }
}

/* ---------- Índice UV ---------- */

private val UvGradient = listOf(Color(0xFF7BE0A0), Color(0xFFFFD45C), Color(0xFFFF9248), Color(0xFFFF5A5F), Color(0xFFB57BFF))

@Composable
private fun UvDetail(w: Weather, s: Settings, now: Long) {
    val c = w.current
    val z = Fmt.zone(w)
    val detail = hasHourDetail(w)
    val today = Fmt.today(w, now)
    val uvNow = c.uv.roundToInt()

    GlassCard(strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AutoSizeText(
                uvNow.toString(),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.displayMedium,
                color = Color.White,
                minScale = 0.5f,
            )
            Spacer(Modifier.width(12.dp))
            LevelPill(WeatherCodes.uvLabel(uvNow.toDouble()), uvColor(uvNow.toDouble()), Modifier.widthIn(max = 180.dp))
        }
        Spacer(Modifier.height(12.dp))
        LevelBar((c.uv / 11.0).toFloat(), UvGradient)
    }

    val todayDate = Fmt.date(now, z)
    val todayHours = w.hourly.filter { Fmt.date(it.time, z) == todayDate && it.time > now - HOUR_MS }
    val useTomorrow = detail && todayHours.none { it.uv >= 0.5 }
    val list = if (useTomorrow) w.hourly.filter { Fmt.date(it.time, z) == todayDate.plusDays(1) } else todayHours
    val daylight = list.filter { it.isDay }.takeIf { it.size >= 2 } ?: list

    if (detail && daylight.size >= 2 && daylight.any { it.uv > 0.0 }) {
        GlassCard {
            SectionTitle(stringResource(if (useTomorrow) R.string.ui_uv_manana else R.string.ui_uv_hoy))
            Spacer(Modifier.height(6.dp))
            val peakUv = daylight.maxOf { it.uv }.toFloat()
            HourChart(
                times = daylight.map { it.time },
                zone = z,
                use24h = s.use24h,
                valueLabel = { it.roundToInt().toString() },
                bars = daylight.map { it.uv.toFloat() },
                barColor = { uvColor(it.toDouble()) },
                yMin = 0f,
                yMax = max(8f, peakUv + 1f),
                highlight = if (useTomorrow) -1 else daylight.indexOfLast { it.time <= now },
            )
            val peak = daylight.maxByOrNull { it.uv }
            if (peak != null) {
                Spacer(Modifier.height(6.dp))
                Paragraph(stringResource(R.string.ui_uv_hora_max, Fmt.clock(peak.time, z, s.use24h), peak.uv.roundToInt()), Color.White)
            }
        }
    }

    val strongHours = if (detail) list.filter { it.uv >= 3.0 } else emptyList()
    val maxUv = if (detail && list.isNotEmpty()) list.maxOf { it.uv } else (today?.uvMax ?: c.uv)
    val reco = buildString {
        when {
            strongHours.isNotEmpty() -> append(
                stringResource(
                    R.string.ui_uv_reco_protector,
                    Fmt.clock(strongHours.first().time, z, s.use24h),
                    Fmt.clock(strongHours.last().time + HOUR_MS, z, s.use24h),
                ),
            )
            !detail && maxUv >= 3.0 -> append(stringResource(R.string.ui_uv_reco_general))
            else -> append(stringResource(R.string.ui_uv_reco_bajo))
        }
        if (maxUv >= 8.0) {
            append(' ')
            append(stringResource(R.string.ui_uv_reco_alto))
        }
    }
    GlassCard {
        SectionTitle(stringResource(R.string.ui_recomendacion))
        Spacer(Modifier.height(6.dp))
        Paragraph(reco, Color.White)
    }

    if (today != null) {
        AdaptiveGrid(
            listOf<@Composable (Modifier) -> Unit>(
                { m ->
                    val u = today.uvMax.roundToInt()
                    StatTile(
                        stringResource(R.string.ui_uv_max),
                        valueUnit(u.toString(), WeatherCodes.uvLabel(u.toDouble()), 0.5f),
                        m,
                        valueColor = lerp(uvColor(u.toDouble()), Color.White, 0.35f),
                    )
                },
            ),
            forceSingle = true,
        )
    }
}

/* ---------- Calidad del aire ---------- */

private val Pm25Limits = doubleArrayOf(10.0, 20.0, 25.0, 50.0, 75.0)
private val Pm10Limits = doubleArrayOf(20.0, 40.0, 50.0, 100.0, 150.0)
private val O3Limits = doubleArrayOf(50.0, 100.0, 130.0, 240.0, 380.0)
private val No2Limits = doubleArrayOf(40.0, 90.0, 120.0, 230.0, 340.0)

private fun pollutantLevel(v: Double, limits: DoubleArray): Int {
    val i = limits.indexOfFirst { v <= it }
    return if (i < 0) 5 else i
}

/** Nombre del nivel 0..5 (Buena … Pésima), igual que el índice europeo. */
private fun levelName(level: Int): String = WeatherCodes.aqiLabel(level * 20 + 10)

@Composable
private fun AirDetail(air: Air?, z: ZoneId, s: Settings, now: Long) {
    if (air == null) {
        GlassCard { Paragraph(stringResource(R.string.ui_sin_dato), Color.White) }
        return
    }
    val level = aqiLevel(air.aqi)
    GlassCard(strong = true) {
        SectionTitle(stringResource(R.string.ui_aire_indice_titulo))
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AutoSizeText(
                WeatherCodes.aqiLabel(air.aqi),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                minScale = 0.5f,
            )
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier
                    .size(scaledDp(62.dp))
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(lerp(aqiColor(air.aqi), Color.White, 0.3f), aqiColor(air.aqi))))
                    .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                AutoSizeText(
                    air.aqi.toString(),
                    modifier = Modifier.padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.titleLarge.copy(shadow = null, fontWeight = FontWeight.ExtraBold),
                    color = Color(0xFF1E1A10),
                    minScale = 0.5f,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        LevelBar(air.aqi / 120f, AqiColors)
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            for (i in 0..5) {
                AutoSizeText(
                    levelName(i),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == level) Color.White else TextFaint,
                    textAlign = TextAlign.Center,
                    minScale = 0.55f,
                )
            }
        }
    }

    val recos = stringArrayResource(R.array.ui_aire_recos)
    GlassCard {
        SectionTitle(stringResource(R.string.ui_recomendacion))
        Spacer(Modifier.height(6.dp))
        Paragraph(recos.getOrElse(level) { "" }, Color.White)
    }

    SectionTitle(stringResource(R.string.ui_contaminantes), modifier = Modifier.padding(start = 4.dp, top = 4.dp))
    val gases = air.o3 > 0.0 || air.no2 > 0.0
    AdaptiveGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { m -> PollutantTile(stringResource(R.string.ui_pm25), air.pm25, Pm25Limits, stringResource(R.string.ui_pm25_exp), m) },
            { m -> PollutantTile(stringResource(R.string.ui_pm10), air.pm10, Pm10Limits, stringResource(R.string.ui_pm10_exp), m) },
            { m -> PollutantTile(stringResource(R.string.ui_o3), air.o3.takeIf { gases }, O3Limits, stringResource(R.string.ui_o3_exp), m) },
            { m -> PollutantTile(stringResource(R.string.ui_no2), air.no2.takeIf { gases }, No2Limits, stringResource(R.string.ui_no2_exp), m) },
        ),
    )

    val hourly = air.hourly.filter { it.time > now - HOUR_MS }.take(24)
    if (hourly.size >= 2) {
        GlassCard {
            SectionTitle(stringResource(R.string.ui_aire_24h))
            Spacer(Modifier.height(6.dp))
            val top = hourly.maxOf { it.aqi }.toFloat()
            HourChart(
                times = hourly.map { it.time },
                zone = z,
                use24h = s.use24h,
                valueLabel = { it.roundToInt().toString() },
                bars = hourly.map { it.aqi.toFloat() },
                barColor = { aqiColor(it.roundToInt()) },
                yMin = 0f,
                yMax = max(60f, top + 10f),
                highlight = hourly.indexOfLast { it.time <= now },
            )
        }
    }
}

@Composable
private fun PollutantTile(name: String, value: Double?, limits: DoubleArray, explain: String, modifier: Modifier) {
    Column(modifier.glass().padding(14.dp)) {
        AutoSizeText(name, style = MaterialTheme.typography.titleSmall, color = TextSoft, maxLines = 2, minScale = 0.7f)
        Spacer(Modifier.height(6.dp))
        AutoSizeText(
            value?.let { valueUnit(Fmt.decimal(it), stringResource(R.string.ui_unidad_ugm3), 0.45f) } ?: Dash,
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            minScale = 0.5f,
        )
        if (value != null) {
            val lvl = pollutantLevel(value, limits)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(AqiColors[lvl]))
                Spacer(Modifier.width(6.dp))
                AutoSizeText(levelName(lvl), modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = Color.White, minScale = 0.7f)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(explain, style = MaterialTheme.typography.bodySmall, color = TextFaint)
    }
}

/* ---------- Sol ---------- */

@Composable
private fun SunDetail(w: Weather, s: Settings, now: Long) {
    val ctx = LocalContext.current
    val z = Fmt.zone(w)
    val today = Fmt.today(w, now)
    if (today == null || today.sunrise == 0L || today.sunset <= today.sunrise) {
        GlassCard { Paragraph(stringResource(R.string.ui_sin_dato), Color.White) }
        return
    }
    // Si la descarga es de otro día, lleva amanecer y atardecer a hoy (aproximado).
    val shift = ChronoUnit.DAYS.between(Fmt.date(today.date, z), Fmt.date(now, z)) * DAY_MS
    val rise = today.sunrise + shift
    val set = today.sunset + shift
    val progress = (now - rise).toFloat() / (set - rise).toFloat()

    GlassCard(strong = true) {
        SunArc(progress)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.ui_amanecer), style = MaterialTheme.typography.bodySmall, color = TextSoft)
                AutoSizeText(Fmt.clock(rise, z, s.use24h), style = MaterialTheme.typography.headlineSmall, color = Color.White, minScale = 0.6f)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.ui_atardecer), style = MaterialTheme.typography.bodySmall, color = TextSoft)
                AutoSizeText(Fmt.clock(set, z, s.use24h), style = MaterialTheme.typography.headlineSmall, color = Color.White, minScale = 0.6f)
            }
        }
    }

    val daySec = if (today.daylightSec > 0.0) today.daylightSec.toLong() else (set - rise) / 1000L
    val remaining = when {
        now < rise -> stringResource(R.string.ui_sol_aun_no)
        now > set -> stringResource(R.string.ui_sol_ya_se_puso)
        else -> Fmt.duration(ctx, (set - now) / 1000L)
    }
    val golden = stringResource(
        R.string.ui_hora_dorada_valor,
        Fmt.clock(rise, z, s.use24h), Fmt.clock(rise + HOUR_MS, z, s.use24h),
        Fmt.clock(set - HOUR_MS, z, s.use24h), Fmt.clock(set, z, s.use24h),
    )
    val tomorrowDate = Fmt.date(now, z).plusDays(1)
    val tomorrowRise = w.daily.firstOrNull { Fmt.date(it.date, z) == tomorrowDate }?.sunrise?.takeIf { it > 0L }

    AdaptiveGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { m -> StatTile(stringResource(R.string.ui_duracion_dia), AnnotatedString(Fmt.duration(ctx, daySec)), m) },
            { m -> StatTile(stringResource(R.string.ui_luz_restante), AnnotatedString(remaining), m, valueLines = 2) },
            { m -> StatTile(stringResource(R.string.ui_hora_dorada), AnnotatedString(golden), m, note = stringResource(R.string.ui_hora_dorada_nota), valueColor = AccentLight, valueLines = 2) },
            { m -> StatTile(stringResource(R.string.ui_amanecer_manana), tomorrowRise?.let { AnnotatedString(Fmt.clock(it, z, s.use24h)) } ?: Dash, m) },
        ),
    )
}

/* ---------- Luna ---------- */

@Composable
private fun MoonDetail(w: Weather?, now: Long) {
    val z = Fmt.zone(w)
    val southern = w?.place?.lat?.let { it < 0.0 } ?: true
    val phase = MoonPhase.at(now)
    val illum = ((1.0 - cos(2.0 * PI * phase)) / 2.0 * 100.0).roundToInt()

    GlassCard(strong = true) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MoonDrawing(phase, southern, Modifier.widthIn(max = 220.dp).fillMaxWidth(0.7f).aspectRatio(1f))
            Spacer(Modifier.height(6.dp))
            AutoSizeText(
                MoonPhase.name(phase),
                modifier = Modifier.fillMaxWidth(),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                minScale = 0.6f,
            )
            Text(stringResource(R.string.ui_iluminacion, illum), style = MaterialTheme.typography.titleMedium, color = Color.White)
            Text(
                stringResource(R.string.ui_luna_edad, Fmt.decimal(phase * SYNODIC)),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSoft,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                stringResource(if (southern) R.string.ui_luna_sur else R.string.ui_luna_norte),
                style = MaterialTheme.typography.bodySmall,
                color = TextFaint,
            )
        }
    }

    val p = phase.toDouble()
    val toFull = ((0.5 - p + 1.0) % 1.0) * SYNODIC
    val toNew = ((1.0 - p) % 1.0) * SYNODIC
    val fullAt = now + (toFull * DAY_MS).toLong()
    val newAt = now + (toNew * DAY_MS).toLong()
    AdaptiveGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { m -> MoonEventTile(stringResource(R.string.ui_luna_llena_prox), fullAt, 0.5f, southern, z, now, m) },
            { m -> MoonEventTile(stringResource(R.string.ui_luna_nueva_prox), newAt, 0f, southern, z, now, m) },
        ),
    )

    // Calendario de 30 días.
    val today = Fmt.date(now, z)
    val days = remember(today, z) { (0 until 30).map { today.plusDays(it.toLong()).atStartOfDay(z).toInstant().toEpochMilli() } }
    val state = rememberLazyListState()
    Column(Modifier.fillMaxWidth().glass().padding(vertical = 14.dp)) {
        SectionTitle(stringResource(R.string.ui_luna_calendario), modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(10.dp))
        LazyRow(
            state = state,
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalFadingEdges(showStart = { state.canScrollBackward }, showEnd = { state.canScrollForward }),
        ) {
            itemsIndexed(days) { i, start -> MoonDayCell(start, i == 0, southern, z) }
        }
    }
}

@Composable
private fun MoonEventTile(label: String, at: Long, phase: Float, southern: Boolean, z: ZoneId, now: Long, modifier: Modifier) {
    val diff = ChronoUnit.DAYS.between(Fmt.date(now, z), Fmt.date(at, z)).toInt()
    val rel = when (diff) {
        0 -> stringResource(R.string.ui_hoy)
        1 -> stringResource(R.string.ui_manana)
        else -> stringResource(R.string.ui_en_dias, diff)
    }
    Row(modifier.glass().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
        MoonDrawing(phase, southern, Modifier.size(scaledDp(46.dp)))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            AutoSizeText(label.uppercase(Fmt.locale), style = MaterialTheme.typography.labelMedium, color = TextSoft, maxLines = 2, minScale = 0.7f)
            AutoSizeText(Fmt.dayMonth(at, z), style = MaterialTheme.typography.titleLarge, color = Color.White, minScale = 0.55f)
            Text(rel, style = MaterialTheme.typography.bodySmall, color = Accent)
        }
    }
}

@Composable
private fun MoonDayCell(start: Long, isToday: Boolean, southern: Boolean, z: ZoneId) {
    val p0 = MoonPhase.at(start)
    val p1 = MoonPhase.at(start + DAY_MS)
    val event = when {
        p1 < p0 -> stringResource(R.string.ui_fase_nueva)
        p0 < 0.25f && p1 >= 0.25f -> stringResource(R.string.ui_fase_creciente)
        p0 < 0.5f && p1 >= 0.5f -> stringResource(R.string.ui_fase_llena)
        p0 < 0.75f && p1 >= 0.75f -> stringResource(R.string.ui_fase_menguante)
        else -> " "
    }
    val shape = RoundedCornerShape(18.dp)
    var m = Modifier.width(scaledDp(60.dp)).clip(shape)
    if (isToday) m = m.background(Color.White.copy(alpha = 0.16f)).border(1.dp, Color.White.copy(alpha = 0.3f), shape)
    Column(m.padding(vertical = 10.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AutoSizeText(
            if (isToday) stringResource(R.string.ui_hoy) else Fmt.weekdayShort(start, z),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelMedium,
            color = if (isToday) Color.White else TextSoft,
            textAlign = TextAlign.Center,
            minScale = 0.6f,
        )
        AutoSizeText(
            Fmt.date(start, z).dayOfMonth.toString(),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.titleMedium,
            color = Color.White,
            textAlign = TextAlign.Center,
            minScale = 0.6f,
        )
        Spacer(Modifier.height(4.dp))
        MoonDrawing(MoonPhase.at(start + DAY_MS / 2), southern, Modifier.size(34.dp))
        Spacer(Modifier.height(4.dp))
        AutoSizeText(
            event,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = Accent,
            textAlign = TextAlign.Center,
            minScale = 0.55f,
        )
    }
}

/* ---------- Sismos ---------- */

@Composable
private fun QuakesDetail(w: Weather, s: Settings, now: Long) {
    val z = Fmt.zone(w)
    Text(stringResource(R.string.ui_sismos_nota), style = MaterialTheme.typography.bodySmall, color = TextFaint)
    if (w.quakes.isEmpty()) {
        GlassCard { Paragraph(stringResource(R.string.ui_sin_sismos), Color.White) }
    } else {
        w.quakes.forEach { q -> QuakeCard(q, z, s.use24h, now) }
    }
}

@Composable
private fun QuakeCard(q: Quake, z: ZoneId, use24h: Boolean, now: Long) {
    val ctx = LocalContext.current
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MagnitudeBadge(q.magnitude, scaledDp(60.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(QuakeText.es(q.place), style = MaterialTheme.typography.titleMedium, color = Color.White)
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(R.string.ui_sismo_distancia, q.distanceKm) + " · " +
                        stringResource(R.string.ui_sismo_profundidad, q.depthKm.roundToInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSoft,
                )
                Text(
                    stringResource(
                        R.string.ui_sismo_cuando,
                        Fmt.dayMonth(q.time, z) + " " + Fmt.clock(q.time, z, use24h),
                        Fmt.ago(ctx, q.time, now),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextFaint,
                )
            }
        }
        if (q.url.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            GlossButton(
                text = stringResource(R.string.ui_sismo_ver),
                onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(q.url))) } },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.Info,
                primary = false,
            )
        }
    }
}

/* ---------- Día del pronóstico ---------- */

@Composable
private fun DayDetail(w: Weather, s: Settings, now: Long, date: Long, focus: Long) {
    val ctx = LocalContext.current
    val z = Fmt.zone(w)
    val f = s.fahrenheit
    val d = w.daily.firstOrNull { it.date == date } ?: w.daily.firstOrNull { Fmt.date(it.date, z) == Fmt.date(date, z) }
    if (d == null) {
        GlassCard { Paragraph(stringResource(R.string.ui_sin_datos), Color.White) }
        return
    }
    val dayDate = Fmt.date(d.date, z)
    val hours = w.hourly.filter { Fmt.date(it.time, z) == dayDate }
    val isToday = dayDate == Fmt.date(now, z)
    val focusIdx = when {
        focus > 0L -> hours.indexOfFirst { it.time == focus }
        isToday -> hours.indexOfLast { it.time <= now }
        else -> -1
    }
    val detail = hasHourDetail(w)
    val dayDetail = hasDayDetail(w)
    val kmh = stringResource(R.string.ui_unidad_kmh)

    GlassCard(strong = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(WeatherCodes.icon(d.code, true)), contentDescription = null, modifier = Modifier.size(scaledDp(68.dp)))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                AutoSizeText(WeatherCodes.label(d.code), style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 2, minScale = 0.6f)
                AutoSizeText(
                    stringResource(R.string.ui_maxmin_corto, WeatherCodes.temp(d.max, f), WeatherCodes.temp(d.min, f)),
                    style = MaterialTheme.typography.displaySmall,
                    color = Color.White,
                    minScale = 0.5f,
                )
            }
        }
    }

    if (hours.size >= 2) {
        GlassCard {
            SectionTitle(stringResource(R.string.ui_dia_temp_hora))
            Spacer(Modifier.height(6.dp))
            HourChart(
                times = hours.map { it.time },
                zone = z,
                use24h = s.use24h,
                valueLabel = { it.roundToInt().toString() + "°" },
                lines = listOf(
                    ChartLine(
                        hours.map { tempValue(it.temp, f) },
                        Accent,
                        colorFor = { v -> tempColor(if (f) ((v - 32f) * 5f / 9f).toDouble() else v.toDouble()) },
                    ),
                ),
                highlight = focusIdx,
            )
        }
        HourStripCard(
            title = stringResource(R.string.ui_hora_por_hora),
            hours = hours,
            z = z,
            f = f,
            use24h = s.use24h,
            highlight = focusIdx,
            firstIsNow = false,
            showWind = detail,
            onClick = null,
        )
        GlassCard {
            SectionTitle(stringResource(R.string.ui_dia_lluvia_hora))
            Spacer(Modifier.height(6.dp))
            if (hours.any { it.precipProb > 0 }) {
                HourChart(
                    times = hours.map { it.time },
                    zone = z,
                    use24h = s.use24h,
                    valueLabel = { pctText(it.roundToInt()) },
                    bars = hours.map { it.precipProb.toFloat() },
                    barColor = { v -> lerp(Color(0xFFCFEFFF), Color(0xFF5E9BFF), (v / 100f).coerceIn(0f, 1f)) },
                    yMin = 0f,
                    yMax = 100f,
                    highlight = focusIdx,
                    chartHeight = 170.dp,
                )
            } else {
                Paragraph(stringResource(R.string.ui_dia_sin_lluvia), Color.White)
            }
        }
    } else {
        GlassCard { Paragraph(stringResource(R.string.ui_dia_sin_horas)) }
    }

    val daySec = when {
        d.daylightSec > 0.0 -> d.daylightSec.toLong()
        d.sunrise > 0L && d.sunset > d.sunrise -> (d.sunset - d.sunrise) / 1000L
        else -> 0L
    }
    AdaptiveGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { m ->
                StatTile(
                    stringResource(R.string.ui_lluvia),
                    valueUnit(d.precipProbMax.toString(), "%", 0.55f),
                    m,
                    note = if (dayDetail) stringResource(R.string.ui_lluvia_mm, Fmt.decimal(d.precipSumMm)) else null,
                    valueColor = RainBlue,
                )
            },
            { m ->
                StatTile(
                    stringResource(R.string.ui_viento_max),
                    if (dayDetail) valueUnit(d.windMaxKmh.roundToInt().toString(), kmh) else Dash,
                    m,
                    note = if (dayDetail) {
                        stringResource(R.string.ui_rafagas_valor, d.gustMaxKmh.roundToInt()) + " · " + WeatherCodes.windDir(d.windDirDeg)
                    } else {
                        null
                    },
                )
            },
            { m ->
                val u = d.uvMax.roundToInt()
                StatTile(
                    stringResource(R.string.ui_uv_max),
                    valueUnit(u.toString(), WeatherCodes.uvLabel(u.toDouble()), 0.5f),
                    m,
                    valueColor = lerp(uvColor(u.toDouble()), Color.White, 0.35f),
                )
            },
            { m ->
                StatTile(
                    stringResource(R.string.ui_sol),
                    if (d.sunrise > 0L) {
                        AnnotatedString("↑" + Fmt.clock(d.sunrise, z, s.use24h) + "  ↓" + Fmt.clock(d.sunset, z, s.use24h))
                    } else {
                        Dash
                    },
                    m,
                    note = if (daySec > 0L) stringResource(R.string.ui_duracion_dia) + ": " + Fmt.duration(ctx, daySec) else null,
                )
            },
        ),
    )
}
