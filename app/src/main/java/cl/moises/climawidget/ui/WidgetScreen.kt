package cl.moises.climawidget.ui

import android.graphics.Typeface
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.moises.climawidget.R
import cl.moises.climawidget.core.BgMode
import cl.moises.climawidget.core.FontStyle
import cl.moises.climawidget.core.Scene
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherCodes
import cl.moises.climawidget.core.WidgetStyle
import cl.moises.climawidget.wallpaper.SkyPainter
import cl.moises.climawidget.widget.WidgetPinner
import kotlin.math.roundToInt

private val BgPalette: List<Int> = listOf(
    0xFF1E6FD0, 0xFF00A6D6, 0xFF13B5A6, 0xFF2BB673, 0xFF8BC34A, 0xFFFFB020,
    0xFFFF7A45, 0xFFFF4D6D, 0xFFE0409A, 0xFF9B5DE5, 0xFF5B4BDB, 0xFF1F2937,
).map { it.toInt() }

private val AccentPalette: List<Int> = listOf(
    0xFFFFD45C, 0xFFFF9F43, 0xFFFF6B8B, 0xFFC3A6FF, 0xFF8FD3FF, 0xFF7CF0C8,
).map { it.toInt() }

private const val WHITE = 0xFFFFFFFF.toInt()
private const val BLACK = 0xFF000000.toInt()

private val CondensedFamily: FontFamily by lazy { FontFamily(Typeface.create("sans-serif-condensed", Typeface.NORMAL)) }

@Composable
fun WidgetScreen(vm: AppViewModel, now: Long, scene: Scene, padding: PaddingValues) {
    val ctx = LocalContext.current
    val saved = vm.settings
    // Borrador para ver los sliders en vivo; se guarda al soltar.
    var draft by remember(saved) { mutableStateOf(saved) }

    Column(
        Modifier
            .fillMaxSize()
            .fadeUnderStatusBar()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            stringResource(R.string.ui_widget_titulo),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            modifier = Modifier.padding(top = 8.dp),
        )

        // Vista previa sobre un papel tapiz de ejemplo.
        val frame = RoundedCornerShape(28.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(frame)
                .border(1.dp, Color.White.copy(alpha = 0.35f), frame),
            contentAlignment = Alignment.Center,
        ) {
            SampleWallpaper(Modifier.matchParentSize())
            WidgetPreview(draft, vm.weather, now, scene, Modifier.padding(vertical = 30.dp, horizontal = 22.dp))
        }
        Text(
            stringResource(R.string.ui_widget_preview_nota),
            style = MaterialTheme.typography.bodySmall,
            color = TextFaint,
        )

        GlassCard {
            SectionTitle(stringResource(R.string.ui_estilo))
            Spacer(Modifier.height(10.dp))
            ChipRow(
                listOf(stringResource(R.string.ui_estilo_vidrio), stringResource(R.string.ui_estilo_solido), stringResource(R.string.ui_estilo_minimal)),
                selected = saved.style.ordinal,
                onSelect = { i -> vm.update { it.copy(style = WidgetStyle.values()[i]) } },
            )
        }

        GlassCard {
            SectionTitle(stringResource(R.string.ui_fondo))
            Spacer(Modifier.height(10.dp))
            ChipRow(
                listOf(stringResource(R.string.ui_fondo_dinamico), stringResource(R.string.ui_fondo_color), stringResource(R.string.ui_fondo_ver_animado)),
                selected = saved.bgMode.ordinal,
                onSelect = { i -> vm.update { it.copy(bgMode = BgMode.values()[i]) } },
            )
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.ui_color_fondo), style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Spacer(Modifier.height(10.dp))
            ColorPalette(BgPalette, saved.customColor) { c -> vm.update { it.copy(customColor = c, bgMode = BgMode.CUSTOM) } }
            Spacer(Modifier.height(14.dp))
            LabeledSlider(
                title = stringResource(R.string.ui_opacidad),
                value = saved.opacity * 100f,
                range = 15f..100f,
                steps = 0,
                label = { stringResource0(ctx, R.string.ui_porcentaje, it.roundToInt()) },
                onLive = { v -> draft = draft.copy(opacity = v / 100f) },
                onCommit = { v -> vm.update { it.copy(opacity = (v.roundToInt() / 100f).coerceIn(0.15f, 1f)) } },
            )
            LabeledSlider(
                title = stringResource(R.string.ui_esquinas),
                value = saved.cornerDp.toFloat(),
                range = 0f..40f,
                steps = 39,
                label = { stringResource0(ctx, R.string.ui_dp, it.roundToInt()) },
                onLive = { v -> draft = draft.copy(cornerDp = v.roundToInt()) },
                onCommit = { v -> vm.update { it.copy(cornerDp = v.roundToInt().coerceIn(0, 40)) } },
            )
        }

        GlassCard {
            SectionTitle(stringResource(R.string.ui_colores_letra))
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.ui_color_acento), style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Spacer(Modifier.height(10.dp))
            ColorPalette(AccentPalette, saved.accent) { c ->
                vm.update {
                    val textFollows = it.textColor == it.accent && it.accent != WHITE && it.accent != BLACK
                    it.copy(accent = c, textColor = if (textFollows) c else it.textColor)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.ui_color_texto), style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Spacer(Modifier.height(10.dp))
            val textChoice = when (saved.textColor) {
                WHITE -> 0
                BLACK -> 1
                else -> 2
            }
            ChipRow(
                listOf(stringResource(R.string.ui_texto_blanco), stringResource(R.string.ui_texto_negro), stringResource(R.string.ui_texto_acento)),
                selected = textChoice,
                onSelect = { i -> vm.update { it.copy(textColor = when (i) { 0 -> WHITE; 1 -> BLACK; else -> it.accent }) } },
            )
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.ui_letra), style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Spacer(Modifier.height(10.dp))
            ChipRow(
                listOf(
                    stringResource(R.string.ui_letra_light),
                    stringResource(R.string.ui_letra_normal),
                    stringResource(R.string.ui_letra_negrita),
                    stringResource(R.string.ui_letra_condensada),
                ),
                selected = saved.font.ordinal,
                onSelect = { i -> vm.update { it.copy(font = FontStyle.values()[i]) } },
            )
        }

        GlassCard {
            SectionTitle(stringResource(R.string.ui_mostrar))
            Spacer(Modifier.height(4.dp))
            SettingSwitch(stringResource(R.string.ui_formato_24h), saved.use24h, { v -> vm.update { it.copy(use24h = v) } })
            SettingSwitch(stringResource(R.string.ui_fahrenheit), saved.fahrenheit, { v -> vm.update { it.copy(fahrenheit = v) } })
            SettingSwitch(stringResource(R.string.ui_mostrar_fecha), saved.showDate, { v -> vm.update { it.copy(showDate = v) } })
            SettingSwitch(stringResource(R.string.ui_mostrar_maxmin), saved.showMaxMin, { v -> vm.update { it.copy(showMaxMin = v) } })
            SettingSwitch(
                stringResource(R.string.ui_mostrar_pronostico),
                saved.showForecast,
                { v -> vm.update { it.copy(showForecast = v) } },
                subtitle = stringResource(R.string.ui_mostrar_pronostico_sub),
            )
            SettingSwitch(stringResource(R.string.ui_mostrar_comuna), saved.showPlace, { v -> vm.update { it.copy(showPlace = v) } })
            SettingSwitch(stringResource(R.string.ui_widget_movimiento), saved.widgetAnimated, { v -> vm.update { it.copy(widgetAnimated = v) } })
        }

        GlassCard {
            SectionTitle(stringResource(R.string.ui_poner_titulo))
            Spacer(Modifier.height(10.dp))
            val sizes = listOf(
                "chico" to R.string.ui_poner_chico,
                "mediano" to R.string.ui_poner_mediano,
                "grande" to R.string.ui_poner_grande,
            )
            sizes.forEachIndexed { i, (size, label) ->
                if (i > 0) Spacer(Modifier.height(10.dp))
                GlossButton(
                    text = stringResource(label),
                    onClick = {
                        val ok = runCatching { WidgetPinner.pin(ctx, size) }.getOrDefault(false)
                        if (!ok) Toast.makeText(ctx, R.string.ui_toast_widget_manual, Toast.LENGTH_LONG).show()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Default.Add,
                    primary = i == 1,
                )
            }
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.ui_poner_nota), style = MaterialTheme.typography.bodySmall, color = TextFaint)
        }
        // Aire extra al final: el último elemento nunca queda bajo la barra inferior.
        Spacer(Modifier.height(16.dp))
    }
}

/** getString con argumentos fuera de un @Composable (para lambdas de etiqueta). */
private fun stringResource0(ctx: android.content.Context, id: Int, vararg args: Any): String = ctx.getString(id, *args)

/** Imitación en Compose del widget mediano, con los ajustes del borrador. */
@Composable
fun WidgetPreview(s: Settings, weather: Weather?, now: Long, scene: Scene, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val shape = RoundedCornerShape(s.cornerDp.dp)
    val textColor = Color(s.textColor)
    val accent = Color(s.accent)
    val weight = when (s.font) {
        FontStyle.LIGHT -> FontWeight.Light
        FontStyle.REGULAR -> FontWeight.Normal
        FontStyle.BOLD -> FontWeight.Bold
        FontStyle.CONDENSED -> FontWeight.Normal
    }
    val family = if (s.font == FontStyle.CONDENSED) CondensedFamily else FontFamily.SansSerif
    val shadowColor = if (Color(s.textColor).red + Color(s.textColor).green + Color(s.textColor).blue < 1.2f) Color.White else Color.Black
    val textStyle = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        shadow = Shadow(shadowColor.copy(alpha = if (s.style == WidgetStyle.MINIMAL) 0.55f else 0.25f), Offset(0f, 1.5f), 6f),
    )
    val z = Fmt.zone(weather)

    // Con letra grande o pantalla angosta, la vista previa gana alto para que nada se corte.
    val ratio = if (isCompactLayout()) 1.6f else 2f
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(ratio).clip(shape)) {
        val boxWidth = maxWidth
        val wPx = constraints.maxWidth
        val hPx = constraints.maxHeight
        if (s.style != WidgetStyle.MINIMAL) {
            if (s.bgMode == BgMode.DYNAMIC && wPx > 0 && hPx > 0) {
                val sky = remember(scene, wPx, hPx) { SkyPainter.bitmap(wPx, hPx, scene, density.density).asImageBitmap() }
                Image(
                    bitmap = sky,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    alpha = s.opacity,
                    modifier = Modifier.fillMaxSize(),
                )
            } else if (s.bgMode == BgMode.WALLPAPER) {
                Box(Modifier.fillMaxSize().background(Color(0xFF0B1A33).copy(alpha = (s.opacity * 0.32f).coerceIn(0.06f, 0.4f))))
            } else {
                Box(Modifier.fillMaxSize().background(Color(s.customColor).copy(alpha = s.opacity)))
            }
            if (s.style == WidgetStyle.GLASS) {
                // Brillo de vidrio arriba y borde claro.
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.26f),
                                0.45f to Color.White.copy(alpha = 0.04f),
                                1f to Color.Transparent,
                            ),
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.35f), shape),
                )
            }
        } else {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.22f * s.opacity), Color.Transparent))),
            )
        }

        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    PText(Fmt.clock(now, z, s.use24h), textStyle, textColor, 40.sp)
                    if (s.showDate) PText(Fmt.dateLong(now, z), textStyle, textColor.copy(alpha = 0.9f), 12.sp)
                    if (s.showPlace) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(painterResource(R.drawable.ic_pin), contentDescription = null, tint = accent, modifier = Modifier.size(12.dp))
                            Spacer(Modifier.width(3.dp))
                            PText(
                                weather?.place?.name ?: stringResource(R.string.ui_tu_ubicacion),
                                textStyle, textColor.copy(alpha = 0.9f), 12.sp,
                            )
                        }
                    }
                }
                Spacer(Modifier.width(6.dp))
                Column(Modifier.widthIn(max = boxWidth * 0.5f), horizontalAlignment = Alignment.End) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val code = weather?.current?.code ?: 2
                        val isDay = weather?.current?.isDay ?: true
                        Image(painterResource(WeatherCodes.icon(code, isDay)), contentDescription = null, modifier = Modifier.size(30.dp))
                        Spacer(Modifier.width(4.dp))
                        PText(weather?.let { WeatherCodes.temp(it.current.temp, s.fahrenheit) } ?: "--°", textStyle, accent, 30.sp)
                    }
                    if (weather != null) {
                        PText(WeatherCodes.label(weather.current.code), textStyle, textColor.copy(alpha = 0.9f), 11.sp)
                        val today = Fmt.today(weather, now)
                        if (s.showMaxMin && today != null) {
                            PText(
                                stringResource(R.string.ui_maxmin_corto, WeatherCodes.temp(today.max, s.fahrenheit), WeatherCodes.temp(today.min, s.fahrenheit)),
                                textStyle, textColor.copy(alpha = 0.9f), 11.sp,
                            )
                        }
                    }
                }
            }
            if (s.showForecast && weather != null) {
                val next = weather.hourly.filter { it.time > now }.take(4)
                if (next.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        next.forEach { h ->
                            Row(
                                Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                            ) {
                                PText(
                                    Fmt.hourLabel(h.time, z, s.use24h), textStyle, textColor.copy(alpha = 0.85f), 10.sp,
                                    Modifier.weight(1f, fill = false),
                                )
                                Spacer(Modifier.width(2.dp))
                                Image(painterResource(WeatherCodes.icon(h.code, h.isDay)), contentDescription = null, modifier = Modifier.size(16.dp))
                                PText(WeatherCodes.temp(h.temp, s.fahrenheit), textStyle, textColor, 11.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Texto de la vista previa: se achica solo si no cabe (letra grande, pantalla angosta). */
@Composable
private fun PText(text: String, style: TextStyle, color: Color, size: TextUnit, modifier: Modifier = Modifier) {
    AutoSizeText(
        text,
        modifier = modifier,
        style = style.copy(fontSize = size, lineHeight = size * 1.12f),
        color = color,
        minScale = 0.5f,
    )
}
