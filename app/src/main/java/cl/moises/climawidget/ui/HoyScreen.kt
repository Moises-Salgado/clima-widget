package cl.moises.climawidget.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
fun HoyScreen(
    vm: AppViewModel,
    actions: UiActions,
    now: Long,
    padding: PaddingValues,
    onGoTab: (Int) -> Unit,
    onOpenDetail: (String) -> Unit,
) {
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
    // El indicador solo existe mientras se desliza hacia abajo o mientras actualiza.
    val showPull by remember { derivedStateOf { pull.progress > 0f || pull.isRefreshing } }

    Box(Modifier.fillMaxSize().nestedScroll(pull.nestedScrollConnection)) {
        Column(
            Modifier
                .fillMaxSize()
                .fadeUnderStatusBar()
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
                val z = Fmt.zone(w)
                Hero(w, now, s.fahrenheit)
                HourlyCard(w, now, s.fahrenheit, s.use24h) { h ->
                    val d = w.daily.firstOrNull { Fmt.date(it.date, z) == Fmt.date(h.time, z) }
                    if (d != null) onOpenDetail(Details.day(d.date, h.time))
                }
                DailyCard(w, now, s.fahrenheit) { d -> onOpenDetail(Details.day(d.date)) }
                DetailsGrid(w, now, s.use24h, s.fahrenheit, onOpenDetail)
                QuakesCard(w.quakes, now) { onOpenDetail(Details.QUAKES) }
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
            // Aire extra al final: el último elemento nunca queda bajo la barra inferior.
            Spacer(Modifier.height(16.dp))
        }

        // Ventana recortada bajo la barra de estado: el círculo no se asoma cuando está en reposo.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = padding.calculateTopPadding())
                .fillMaxWidth()
                .height(140.dp)
                .clipToBounds(),
        ) {
            if (showPull) {
                PullToRefreshContainer(
                    state = pull,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .graphicsLayer { alpha = if (pull.isRefreshing) 1f else (pull.progress * 1.5f).coerceIn(0f, 1f) },
                    containerColor = Accent,
                    contentColor = OnAccent,
                )
            }
        }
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
                AutoSizeText(
                    name ?: stringResource(R.string.ui_tu_ubicacion),
                    modifier = Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    minScale = 0.7f,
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
        Spacer(Modifier.width(8.dp))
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
        maxLines = 1,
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
        AutoSizeText(
            WeatherCodes.temp(c.temp, f),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.displayLarge,
            color = Color.White,
            textAlign = TextAlign.Center,
            minScale = 0.5f,
        )
        AutoSizeText(
            WeatherCodes.label(c.code),
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minScale = 0.7f,
        )
        Spacer(Modifier.height(4.dp))
        AutoSizeText(
            if (today != null) {
                stringResource(R.string.ui_sensacion_maxmin, WeatherCodes.temp(c.feelsLike, f), WeatherCodes.temp(today.max, f), WeatherCodes.temp(today.min, f))
            } else {
                stringResource(R.string.ui_sensacion, WeatherCodes.temp(c.feelsLike, f))
            },
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge,
            color = TextSoft,
            textAlign = TextAlign.Center,
            maxLines = 2,
            minScale = 0.75f,
        )
    }
}

@Composable
private fun HourlyCard(w: Weather, now: Long, f: Boolean, use24h: Boolean, onOpen: (Hour) -> Unit) {
    val hours: List<Hour> = w.hourly.filter { it.time > now - 3_600_000L }.take(24)
    if (hours.isEmpty()) return
    HourStripCard(
        title = stringResource(R.string.ui_proximas_24h),
        hours = hours,
        z = Fmt.zone(w),
        f = f,
        use24h = use24h,
        highlight = 0,
        firstIsNow = true,
        showWind = false,
        onClick = onOpen,
    )
}

@Composable
private fun DailyCard(w: Weather, now: Long, f: Boolean, onOpen: (Day) -> Unit) {
    val ctx = LocalContext.current
    val z = Fmt.zone(w)
    val days: List<Day> = w.daily.take(7)
    if (days.isEmpty()) return
    val lo = days.minOf { it.min }
    val hi = days.maxOf { it.max }
    val todayDate = Fmt.date(now, z)

    // Anchos que crecen con la letra; la barra de rango solo si queda espacio (≥ 44 dp).
    val dayW = scaledDp(50.dp)
    val rainW = scaledDp(42.dp)
    val tempW = scaledDp(40.dp)
    val iconW = 28.dp
    val available = (LocalConfiguration.current.screenWidthDp - 32 - 28 - 4).dp
    val showBar = available - dayW - rainW - tempW - tempW - iconW >= 44.dp

    GlassCard(padding = 14.dp) {
        SectionTitle(stringResource(R.string.ui_proximos_7_dias))
        Spacer(Modifier.height(6.dp))
        days.forEachIndexed { i, d ->
            if (i > 0) ThinDivider()
            val isToday = Fmt.date(d.date, z) == todayDate
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpen(d) }
                    .padding(vertical = 8.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AutoSizeText(
                    Fmt.dayShort(ctx, d.date, z, now),
                    modifier = Modifier.width(dayW),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    minScale = 0.6f,
                )
                Image(painterResource(WeatherCodes.icon(d.code, true)), contentDescription = null, modifier = Modifier.size(iconW))
                AutoSizeText(
                    if (d.precipProbMax >= 10) stringResource(R.string.ui_porcentaje, d.precipProbMax) else "",
                    modifier = Modifier.width(rainW),
                    style = MaterialTheme.typography.labelMedium,
                    color = RainBlue,
                    textAlign = TextAlign.Center,
                    minScale = 0.6f,
                )
                AutoSizeText(
                    WeatherCodes.temp(d.min, f),
                    modifier = Modifier.width(tempW),
                    style = MaterialTheme.typography.titleMedium,
                    color = TextFaint,
                    textAlign = TextAlign.End,
                    minScale = 0.6f,
                )
                if (showBar) {
                    RangeBar(
                        lo = lo, hi = hi, min = d.min, max = d.max,
                        current = if (isToday) w.current.temp else null,
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                AutoSizeText(
                    WeatherCodes.temp(d.max, f),
                    modifier = Modifier.width(tempW),
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    textAlign = TextAlign.End,
                    minScale = 0.6f,
                )
            }
        }
    }
}

/** Barra de rango de temperatura: la semana completa de fondo y el día en color. */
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
private fun DetailsGrid(w: Weather, now: Long, use24h: Boolean, f: Boolean, onOpen: (String) -> Unit) {
    val c = w.current
    val z = Fmt.zone(w)
    val today = Fmt.today(w, now)
    val detail = w.hourly.any { it.humidity > 0 }
    AdaptiveGrid(
        listOf<@Composable (Modifier) -> Unit>(
            { m -> WindTile(c, detail, m) { onOpen(Details.WIND) } },
            { m -> HumidityTile(c, detail, f, m) { onOpen(Details.HUMIDITY) } },
            { m -> UvTile(c, today, m) { onOpen(Details.UV) } },
            { m -> AirTile(w.air, m) { onOpen(Details.AIR) } },
            { m -> SunTile(today, z, use24h, m) { onOpen(Details.SUN) } },
            { m -> MoonTile(now, w.place.lat < 0, m) { onOpen(Details.MOON) } },
        ),
    )
}

@Composable
private fun DetailTile(title: String, modifier: Modifier, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .glass()
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AutoSizeText(
                title.uppercase(Fmt.locale),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium,
                color = TextSoft,
                maxLines = 2,
                minScale = 0.7f,
            )
            // Indica que se puede tocar.
            Text("›", style = MaterialTheme.typography.titleMedium, color = TextFaint)
        }
        Spacer(Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun BigValue(text: String) {
    AutoSizeText(text, style = MaterialTheme.typography.headlineMedium, color = Color.White, minScale = 0.45f)
}

@Composable
private fun SmallNote(text: String) {
    AutoSizeText(text, style = MaterialTheme.typography.bodySmall, color = TextSoft, maxLines = 2, minScale = 0.75f)
}

@Composable
private fun WindTile(c: Current, detail: Boolean, modifier: Modifier, onClick: () -> Unit) {
    DetailTile(stringResource(R.string.ui_viento), modifier, onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                AutoSizeText(
                    valueUnit(c.windKmh.roundToInt().toString(), stringResource(R.string.ui_unidad_kmh)),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    minScale = 0.45f,
                )
                SmallNote(stringResource(R.string.ui_viento_desde, WeatherCodes.windDir(c.windDirDeg)))
            }
            Spacer(Modifier.width(6.dp))
            WindCompass(c.windDirDeg, Modifier.size(40.dp))
        }
        if (detail && c.gustsKmh > 0.0) {
            Spacer(Modifier.height(4.dp))
            SmallNote(stringResource(R.string.ui_rafagas_valor, c.gustsKmh.roundToInt()))
        }
    }
}

@Composable
private fun HumidityTile(c: Current, detail: Boolean, f: Boolean, modifier: Modifier, onClick: () -> Unit) {
    DetailTile(stringResource(R.string.ui_humedad), modifier, onClick) {
        AutoSizeText(
            valueUnit(c.humidity.toString(), "%", 0.6f),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            minScale = 0.45f,
        )
        Spacer(Modifier.height(8.dp))
        MeterBar(c.humidity / 100f, Brush.horizontalGradient(listOf(Color(0xFF7FD6F5), RainBlue, Color(0xFF6FA8FF))))
        if (detail) {
            Spacer(Modifier.height(6.dp))
            SmallNote(stringResource(R.string.ui_punto_rocio) + " " + WeatherCodes.temp(c.dewPoint, f))
        } else if (c.precipitationMm > 0.0) {
            Spacer(Modifier.height(6.dp))
            SmallNote(stringResource(R.string.ui_precipitacion, Fmt.decimal(c.precipitationMm)))
        }
    }
}

@Composable
private fun UvTile(c: Current, today: Day?, modifier: Modifier, onClick: () -> Unit) {
    val uv = c.uv.roundToInt()
    DetailTile(stringResource(R.string.ui_uv), modifier, onClick) {
        // El nivel se calcula con el mismo número que se muestra (3 → "Moderado", no "Bajo").
        AutoSizeText(
            valueUnit(uv.toString(), WeatherCodes.uvLabel(uv.toDouble()), 0.45f),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            minScale = 0.45f,
        )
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
private fun AirTile(air: Air?, modifier: Modifier, onClick: () -> Unit) {
    DetailTile(stringResource(R.string.ui_aire), modifier, onClick) {
        if (air == null) {
            BigValue("—")
            SmallNote(stringResource(R.string.ui_sin_dato))
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(aqiColor(air.aqi)))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) { BigValue(WeatherCodes.aqiLabel(air.aqi)) }
            }
            SmallNote(stringResource(R.string.ui_aire_pm25, Fmt.decimal(air.pm25)))
            SmallNote(stringResource(R.string.ui_aire_indice, air.aqi))
        }
    }
}

@Composable
private fun SunTile(today: Day?, z: ZoneId, use24h: Boolean, modifier: Modifier, onClick: () -> Unit) {
    DetailTile(stringResource(R.string.ui_sol), modifier, onClick) {
        if (today == null || today.sunrise == 0L) {
            BigValue("—")
        } else {
            SunRow(R.drawable.ic_sol, stringResource(R.string.ui_amanecer), Fmt.clock(today.sunrise, z, use24h))
            Spacer(Modifier.height(6.dp))
            SunRow(R.drawable.ic_luna, stringResource(R.string.ui_atardecer), Fmt.clock(today.sunset, z, use24h))
        }
    }
}

@Composable
private fun SunRow(icon: Int, label: String, time: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(icon), contentDescription = null, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            SmallNote(label)
            AutoSizeText(time, style = MaterialTheme.typography.titleLarge, color = Color.White, minScale = 0.6f)
        }
    }
}

@Composable
private fun MoonTile(now: Long, southern: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val phase = MoonPhase.at(now)
    val illum = ((1.0 - cos(2.0 * PI * phase)) / 2.0 * 100.0).roundToInt()
    DetailTile(stringResource(R.string.ui_luna), modifier, onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoonDrawing(phase, southern, Modifier.size(scaledDp(48.dp)))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                // Sin partir palabras: "Gibosa / creciente" en dos líneas, o más chico si no cabe.
                AutoSizeText(MoonPhase.name(phase), style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 2, minScale = 0.6f)
                SmallNote(stringResource(R.string.ui_iluminacion, illum))
            }
        }
    }
}

@Composable
private fun QuakesCard(quakes: List<Quake>, now: Long, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    GlassCard(padding = 14.dp, onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { SectionTitle(stringResource(R.string.ui_sismos_titulo), Icons.Default.Warning) }
            Text("›", style = MaterialTheme.typography.titleMedium, color = TextFaint)
        }
        Spacer(Modifier.height(6.dp))
        if (quakes.isEmpty()) {
            Text(
                stringResource(R.string.ui_sin_sismos),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSoft,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            quakes.take(3).forEachIndexed { i, q ->
                if (i > 0) ThinDivider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MagnitudeBadge(q.magnitude, scaledDp(54.dp))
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
            if (quakes.size > 3) {
                Text(
                    stringResource(R.string.ui_ver_todos, quakes.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = Accent,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
