package cl.moises.climawidget.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshContainer
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Air
import cl.moises.climawidget.core.Current
import cl.moises.climawidget.core.Day
import cl.moises.climawidget.core.Hour
import cl.moises.climawidget.core.MoonPhase
import cl.moises.climawidget.core.Quake
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherCodes
import cl.moises.climawidget.data.QuakeText
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HoyScreen(vm: AppViewModel, actions: UiActions, now: Long, padding: PaddingValues, onGoTab: (Int) -> Unit) {
    val w = vm.weather
    val s = vm.settings
    val busy = vm.busy
    val pull = rememberPullToRefreshState()

    if (pull.isRefreshing) {
        LaunchedEffect(true) {
            val job = vm.refresh(manual = true)
            if (job != null) {
                job.join()
                pull.endRefresh()
            }
        }
    }
    LaunchedEffect(busy) {
        if (busy) pull.startRefresh() else pull.endRefresh()
    }

    Box(Modifier.fillMaxSize().nestedScroll(pull.nestedScrollConnection)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Header(vm, w, now, busy)

            if (s.useGps && !vm.hasLocation) {
                LocationPermissionCard(onAllow = actions.requestLocation, onChoose = { onGoTab(2) })
            }

            if (w == null) {
                NoDataCard(busy)
            } else {
                Hero(w, now, s.fahrenheit)
                HourlyCard(w, now, s.fahrenheit, s.use24h)
                DailyCard(w, now, s.fahrenheit)
                DetailsGrid(w, now, s.use24h)
                QuakesCard(w.quakes, now)
                Text(
                    stringResource(R.string.ui_fuentes),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextFaint,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (s.useGps && vm.hasLocation && !vm.hasBackground) {
                GlassCard(onClick = { onGoTab(3) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, tint = Accent, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.ui_hint_todo_el_tiempo),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSoft,
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        PullToRefreshContainer(
            state = pull,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = padding.calculateTopPadding()),
            containerColor = Accent,
            contentColor = OnAccent,
        )
    }
}

@Composable
private fun Header(vm: AppViewModel, w: Weather?, now: Long, busy: Boolean) {
    val ctx = LocalContext.current
    val s = vm.settings
    val name = w?.place?.name ?: if (!s.useGps) s.selected?.name else null
    val fromGps = w?.fromGps ?: s.useGps
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_pin), contentDescription = null, tint = Accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    name ?: stringResource(R.string.ui_tu_ubicacion),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(Modifier.width(8.dp))
                Badge(stringResource(if (fromGps) R.string.ui_badge_gps else R.string.ui_badge_favorita))
            }
            val status = when {
                w == null -> ""
                vm.lastFailed -> stringResource(R.string.ui_estado_sin_conexion, Fmt.ago(ctx, w.fetchedAt, now))
                else -> stringResource(R.string.ui_estado_actualizado, Fmt.ago(ctx, w.fetchedAt, now))
            }
            if (status.isNotEmpty()) {
                Text(status, style = MaterialTheme.typography.bodySmall, color = TextFaint, modifier = Modifier.padding(start = 28.dp))
            }
        }
        Box(
            Modifier
                .size(48.dp)
                .glass(CircleShape, strong = true)
                .clickable(enabled = !busy) { vm.refresh(manual = true) },
            contentAlignment = Alignment.Center,
        ) {
            if (busy) {
                CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
            } else {
                Icon(painterResource(R.drawable.ic_actualizar), contentDescription = stringResource(R.string.ui_actualizar), tint = Color.White)
            }
        }
    }
}

@Composable
private fun Badge(text: String) {
    val shape = RoundedCornerShape(50)
    Text(
        text,
        style = MaterialTheme.typography.labelSmall.copy(shadow = null),
        color = Color.White,
        modifier = Modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.2f))
            .border(1.dp, Color.White.copy(alpha = 0.35f), shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}

@Composable
private fun LocationPermissionCard(onAllow: () -> Unit, onChoose: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .glass(strong = true)
            .border(2.dp, Accent.copy(alpha = 0.85f), CardShape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocationOn, contentDescription = null, tint = Accent, modifier = Modifier.size(28.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.ui_permiso_titulo), style = MaterialTheme.typography.titleLarge, color = Color.White)
        }
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.ui_permiso_texto), style = MaterialTheme.typography.bodyMedium, color = TextSoft)
        Spacer(Modifier.height(14.dp))
        GlossButton(stringResource(R.string.ui_permiso_boton), onAllow, Modifier.fillMaxWidth(), icon = Icons.Default.LocationOn)
        Spacer(Modifier.height(8.dp))
        GlossButton(stringResource(R.string.ui_permiso_elegir), onChoose, Modifier.fillMaxWidth(), icon = Icons.Default.Place, primary = false)
    }
}

@Composable
private fun NoDataCard(busy: Boolean) {
    GlassCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (busy) {
                CircularProgressIndicator(color = Accent, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
            } else {
                Image(painterResource(R.drawable.ic_parcial_dia), contentDescription = null, modifier = Modifier.size(40.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text(
                    stringResource(if (busy) R.string.ui_cargando else R.string.ui_sin_datos),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                )
                Text(stringResource(R.string.ui_sin_datos_ayuda), style = MaterialTheme.typography.bodyMedium, color = TextSoft)
            }
        }
    }
}

@Composable
private fun Hero(w: Weather, now: Long, f: Boolean) {
    val c: Current = w.current
    val today = Fmt.today(w, now)
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
            painterResource(WeatherCodes.icon(c.code, c.isDay)),
            contentDescription = null,
            modifier = Modifier.size(92.dp),
        )
        Text(WeatherCodes.temp(c.temp, f), style = MaterialTheme.typography.displayLarge, color = Color.White)
        Text(WeatherCodes.label(c.code), style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Spacer(Modifier.height(4.dp))
        Text(
            if (today != null) {
                stringResource(R.string.ui_sensacion_maxmin, WeatherCodes.temp(c.feelsLike, f), WeatherCodes.temp(today.max, f), WeatherCodes.temp(today.min, f))
            } else {
                stringResource(R.string.ui_sensacion, WeatherCodes.temp(c.feelsLike, f))
            },
            style = MaterialTheme.typography.bodyLarge,
            color = TextSoft,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun HourlyCard(w: Weather, now: Long, f: Boolean, use24h: Boolean) {
    val z = Fmt.zone(w)
    val hours: List<Hour> = w.hourly.filter { it.time > now - 3_600_000L }.take(24)
    if (hours.isEmpty()) return
    GlassCard(padding = 14.dp) {
        SectionTitle(stringResource(R.string.ui_proximas_24h))
        Spacer(Modifier.height(10.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(hours) { i, h -> HourCell(h, i == 0, z, f, use24h) }
        }
    }
}

@Composable
private fun HourCell(h: Hour, first: Boolean, z: ZoneId, f: Boolean, use24h: Boolean) {
    val shape = RoundedCornerShape(18.dp)
    val base = Modifier.width(62.dp).clip(shape)
    val m = if (first) base.background(Color.White.copy(alpha = 0.16f)).border(1.dp, Color.White.copy(alpha = 0.3f), shape) else base
    Column(m.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            if (first) stringResource(R.string.ui_ahora) else Fmt.hourLabel(h.time, z, use24h),
            style = MaterialTheme.typography.labelMedium,
            color = if (first) Color.White else TextSoft,
            maxLines = 1,
        )
        Spacer(Modifier.height(6.dp))
        Image(painterResource(WeatherCodes.icon(h.code, h.isDay)), contentDescription = null, modifier = Modifier.size(32.dp))
        Spacer(Modifier.height(6.dp))
        Text(WeatherCodes.temp(h.temp, f), style = MaterialTheme.typography.titleMedium, color = Color.White)
        Text(
            if (h.precipProb >= 10) stringResource(R.string.ui_porcentaje, h.precipProb) else " ",
            style = MaterialTheme.typography.labelSmall,
            color = RainBlue,
        )
    }
}

@Composable
private fun DailyCard(w: Weather, now: Long, f: Boolean) {
    val ctx = LocalContext.current
    val z = Fmt.zone(w)
    val days: List<Day> = w.daily.take(7)
    if (days.isEmpty()) return
    val lo = days.minOf { it.min }
    val hi = days.maxOf { it.max }
    val todayDate = Fmt.date(now, z)
    GlassCard(padding = 14.dp) {
        SectionTitle(stringResource(R.string.ui_proximos_7_dias))
        Spacer(Modifier.height(6.dp))
        days.forEachIndexed { i, d ->
            if (i > 0) ThinDivider()
            val isToday = Fmt.date(d.date, z) == todayDate
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    Fmt.dayShort(ctx, d.date, z, now),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.width(54.dp),
                    maxLines = 1,
                )
                Image(painterResource(WeatherCodes.icon(d.code, true)), contentDescription = null, modifier = Modifier.size(28.dp))
                Text(
                    if (d.precipProbMax >= 10) stringResource(R.string.ui_porcentaje, d.precipProbMax) else "",
                    style = MaterialTheme.typography.labelMedium,
                    color = RainBlue,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(46.dp),
                )
                Text(
                    WeatherCodes.temp(d.min, f),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextFaint,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(38.dp),
                )
                RangeBar(
                    lo = lo, hi = hi, min = d.min, max = d.max,
                    current = if (isToday) w.current.temp else null,
                    modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                )
                Text(
                    WeatherCodes.temp(d.max, f),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    modifier = Modifier.width(38.dp),
                )
            }
        }
    }
}

/** Barra de rango de temperatura estilo Apple: la semana completa de fondo y el día en color. */
@Composable
private fun RangeBar(lo: Double, hi: Double, min: Double, max: Double, current: Double?, modifier: Modifier = Modifier) {
    val c0 = tempColor(min)
    val c1 = tempColor(max)
    Canvas(modifier.height(6.dp)) {
        val r = size.height / 2f
        drawRoundRect(Color.White.copy(alpha = 0.18f), cornerRadius = CornerRadius(r, r))
        val span = (hi - lo).coerceAtLeast(1.0)
        val x0 = ((min - lo) / span * size.width).toFloat().coerceIn(0f, size.width)
        val x1 = ((max - lo) / span * size.width).toFloat().coerceIn(0f, size.width)
        val width = (x1 - x0).coerceAtLeast(size.height)
        drawRoundRect(
            brush = Brush.horizontalGradient(listOf(c0, c1), startX = x0, endX = x0 + width),
            topLeft = Offset(x0, 0f),
            size = Size(width, size.height),
            cornerRadius = CornerRadius(r, r),
        )
        if (current != null) {
            val x = ((current - lo) / span * size.width).toFloat().coerceIn(r, size.width - r)
            drawCircle(Color.Black.copy(alpha = 0.35f), radius = size.height * 0.95f, center = Offset(x, r))
            drawCircle(Color.White, radius = size.height * 0.7f, center = Offset(x, r))
        }
    }
}

@Composable
private fun DetailsGrid(w: Weather, now: Long, use24h: Boolean) {
    val c = w.current
    val z = Fmt.zone(w)
    val today = Fmt.today(w, now)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            WindTile(c, Modifier.weight(1f).fillMaxHeight())
            HumidityTile(c, Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            UvTile(c, today, Modifier.weight(1f).fillMaxHeight())
            AirTile(w.air, Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SunTile(today, z, use24h, Modifier.weight(1f).fillMaxHeight())
            MoonTile(now, w.place.lat < 0, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun DetailTile(title: String, modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.glass().padding(14.dp)) {
        Text(title.uppercase(Fmt.locale), style = MaterialTheme.typography.labelMedium, color = TextSoft)
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun BigValue(text: String) {
    Text(text, style = MaterialTheme.typography.headlineMedium, color = Color.White, maxLines = 1)
}

@Composable
private fun SmallNote(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = TextSoft)
}

@Composable
private fun WindTile(c: Current, modifier: Modifier) {
    DetailTile(stringResource(R.string.ui_viento), modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BigValue(stringResource(R.string.ui_kmh, c.windKmh.roundToInt()))
                SmallNote(stringResource(R.string.ui_viento_desde, WeatherCodes.windDir(c.windDirDeg)))
            }
            WindCompass(c.windDirDeg, Modifier.size(40.dp))
        }
    }
}

@Composable
private fun HumidityTile(c: Current, modifier: Modifier) {
    DetailTile(stringResource(R.string.ui_humedad), modifier) {
        BigValue(stringResource(R.string.ui_porcentaje, c.humidity))
        Spacer(Modifier.height(8.dp))
        MeterBar(c.humidity / 100f, Brush.horizontalGradient(listOf(Color(0xFF7FD6F5), RainBlue, Color(0xFF6FA8FF))))
        if (c.precipitationMm > 0.0) {
            Spacer(Modifier.height(6.dp))
            SmallNote(stringResource(R.string.ui_precipitacion, Fmt.decimal(c.precipitationMm)))
        }
    }
}

@Composable
private fun UvTile(c: Current, today: Day?, modifier: Modifier) {
    DetailTile(stringResource(R.string.ui_uv), modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            BigValue(c.uv.roundToInt().toString())
            Spacer(Modifier.width(8.dp))
            Text(
                WeatherCodes.uvLabel(c.uv),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.padding(bottom = 4.dp),
            )
        }
        Spacer(Modifier.height(8.dp))
        MeterBar(
            (c.uv / 11.0).toFloat(),
            Brush.horizontalGradient(listOf(Color(0xFF7BE0A0), Color(0xFFFFD45C), Color(0xFFFF9248), Color(0xFFFF5A5F), Color(0xFFB57BFF))),
        )
        if (today != null) {
            Spacer(Modifier.height(6.dp))
            SmallNote(stringResource(R.string.ui_uv_max_hoy, today.uvMax.roundToInt()))
        }
    }
}

@Composable
private fun AirTile(air: Air?, modifier: Modifier) {
    DetailTile(stringResource(R.string.ui_aire), modifier) {
        if (air == null) {
            BigValue("—")
            SmallNote(stringResource(R.string.ui_sin_dato))
        } else {
            BigValue(WeatherCodes.aqiLabel(air.aqi))
            SmallNote(stringResource(R.string.ui_aire_pm25, Fmt.decimal(air.pm25)))
            SmallNote(stringResource(R.string.ui_aire_indice, air.aqi))
        }
    }
}

@Composable
private fun SunTile(today: Day?, z: ZoneId, use24h: Boolean, modifier: Modifier) {
    DetailTile(stringResource(R.string.ui_sol), modifier) {
        if (today == null || today.sunrise == 0L) {
            BigValue("—")
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_sol), contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    SmallNote(stringResource(R.string.ui_amanecer))
                    Text(Fmt.clock(today.sunrise, z, use24h), style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(painterResource(R.drawable.ic_luna), contentDescription = null, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    SmallNote(stringResource(R.string.ui_atardecer))
                    Text(Fmt.clock(today.sunset, z, use24h), style = MaterialTheme.typography.titleLarge, color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun MoonTile(now: Long, southern: Boolean, modifier: Modifier) {
    val phase = MoonPhase.at(now)
    val illum = ((1.0 - cos(2.0 * PI * phase)) / 2.0 * 100.0).roundToInt()
    DetailTile(stringResource(R.string.ui_luna), modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoonDrawing(phase, southern, Modifier.size(52.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(MoonPhase.name(phase), style = MaterialTheme.typography.titleMedium, color = Color.White)
                SmallNote(stringResource(R.string.ui_iluminacion, illum))
            }
        }
    }
}

private fun quakeColor(m: Double): Color = when {
    m < 4.0 -> Color(0xFF7BE0A0)
    m < 5.0 -> Color(0xFFFFD45C)
    m < 6.0 -> Color(0xFFFF9F43)
    else -> Color(0xFFFF5A5F)
}

@Composable
private fun QuakesCard(quakes: List<Quake>, now: Long) {
    val ctx = LocalContext.current
    GlassCard(padding = 14.dp) {
        SectionTitle(stringResource(R.string.ui_sismos_titulo), Icons.Default.Warning)
        Spacer(Modifier.height(6.dp))
        if (quakes.isEmpty()) {
            Text(
                stringResource(R.string.ui_sin_sismos),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSoft,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            quakes.take(6).forEachIndexed { i, q ->
                if (i > 0) ThinDivider()
                val open: () -> Unit = {
                    if (q.url.isNotBlank()) {
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(q.url))) }
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = open)
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val col = quakeColor(q.magnitude)
                    Box(
                        Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(Brush.verticalGradient(listOf(col.copy(alpha = 0.95f), col.copy(alpha = 0.7f))))
                            .border(1.5.dp, Color.White.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            Fmt.decimal(q.magnitude),
                            style = MaterialTheme.typography.titleLarge.copy(shadow = null),
                            color = Color(0xFF2A1A00),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 19.sp,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            QuakeText.es(q.place),
                            style = MaterialTheme.typography.bodyLarge,
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            stringResource(R.string.ui_sismo_detalle, q.distanceKm, Fmt.ago(ctx, q.time, now), q.depthKm.roundToInt()),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextFaint,
                        )
                    }
                }
            }
        }
    }
}
