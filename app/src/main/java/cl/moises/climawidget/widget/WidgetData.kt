package cl.moises.climawidget.widget

import android.content.Context
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherCodes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToInt

internal class HourItem(val label: String, val icon: Int, val temp: String)

internal class DayItem(val name: String, val icon: Int, val max: String, val min: String)

/** Textos e íconos ya listos para pintar; se calculan una vez y sirven para todas las variantes. */
internal class WidgetData(
    val hasData: Boolean,
    val place: String,
    val icon: Int,              // 0 = sin ícono
    val temp: String,
    val state: String,
    val maxMin: String?,        // null = no hay dato de hoy
    val hours: List<HourItem>,
    val days: List<DayItem>,
    val wind: String,
    val windLabel: String,
    val humidity: String,
    val uv: String,
    val uvLabel: String,
    val air: String,
) {
    companion object {
        private const val HORA = 3_600_000L
        private const val DATO_VIEJO = 90 * 60_000L
        private const val MAX_ITEMS = 5

        fun from(ctx: Context, s: Settings, w: Weather?, now: Long = System.currentTimeMillis()): WidgetData {
            val dash = ctx.getString(R.string.wg_sin_valor)
            if (w == null) {
                return WidgetData(
                    hasData = false,
                    place = ctx.getString(R.string.wg_sin_datos),
                    icon = 0,
                    temp = ctx.getString(R.string.wg_sin_temp),
                    state = ctx.getString(R.string.wg_sin_estado),
                    maxMin = null,
                    hours = emptyList(),
                    days = emptyList(),
                    wind = dash,
                    windLabel = ctx.getString(R.string.wg_viento, "").trim(),
                    humidity = dash,
                    uv = dash,
                    uvLabel = ctx.getString(R.string.wg_uv, "").trim(),
                    air = dash,
                )
            }
            val f = s.fahrenheit
            val zone = try { ZoneId.of(w.timezone) } catch (e: Exception) { ZoneId.systemDefault() }

            // Igual que SceneFactory: el código de la hora en curso manda (así ícono y cielo coinciden).
            val hourNow = w.hourly.lastOrNull { it.time <= now }?.takeIf { now - it.time < HORA }
            val code = hourNow?.code ?: w.current.code
            val isDay = hourNow?.isDay ?: w.current.isDay
            val temp = if (hourNow != null && now - w.fetchedAt > DATO_VIEJO) hourNow.temp else w.current.temp

            val todayIdx = w.daily.indexOfLast { it.date <= now }.coerceAtLeast(0)
            val today = w.daily.getOrNull(todayIdx)

            val hours = w.hourly.asSequence()
                .filter { it.time > now }
                .take(MAX_ITEMS)
                .map { HourItem(hourLabel(ctx, it.time, zone, s.use24h), WeatherCodes.icon(it.code, it.isDay), WeatherCodes.temp(it.temp, f)) }
                .toList()

            val todayDate = LocalDate.now(zone)
            val dayNames = ctx.resources.getStringArray(R.array.wg_dias_cortos)
            val days = w.daily.drop(todayIdx).take(MAX_ITEMS).map { d ->
                val date = Instant.ofEpochMilli(d.date).atZone(zone).toLocalDate()
                val name = if (date == todayDate) ctx.getString(R.string.wg_hoy) else dayNames[date.dayOfWeek.value - 1]
                DayItem(name, WeatherCodes.icon(d.code, true), WeatherCodes.temp(d.max, f), WeatherCodes.temp(d.min, f))
            }

            val uv = w.current.uv
            return WidgetData(
                hasData = true,
                place = w.place.name.ifBlank { ctx.getString(R.string.wg_ubicacion) } + edad(now - w.fetchedAt),
                icon = WeatherCodes.icon(code, isDay),
                temp = WeatherCodes.temp(temp, f),
                state = WeatherCodes.label(code),
                maxMin = today?.let { ctx.getString(R.string.wg_max_min, WeatherCodes.temp(it.max, f), WeatherCodes.temp(it.min, f)) },
                hours = hours,
                days = days,
                wind = ctx.getString(R.string.wg_viento_valor, w.current.windKmh.roundToInt()),
                windLabel = ctx.getString(R.string.wg_viento, WeatherCodes.windDir(w.current.windDirDeg)),
                humidity = "${w.current.humidity}%",
                uv = uv.roundToInt().toString(),
                uvLabel = ctx.getString(R.string.wg_uv, WeatherCodes.uvLabel(uv).lowercase(Locale.ROOT)),
                air = w.air?.let { WeatherCodes.aqiLabel(it.aqi) } ?: dash,
            )
        }

        private fun hourLabel(ctx: Context, time: Long, zone: ZoneId, use24h: Boolean): String {
            val h = Instant.ofEpochMilli(time).atZone(zone).hour
            if (use24h) return ctx.getString(R.string.wg_hora_24, h)
            val h12 = if (h % 12 == 0) 12 else h % 12
            return ctx.getString(if (h < 12) R.string.wg_hora_am else R.string.wg_hora_pm, h12)
        }
    }
}

/** " · hace 2 h" cuando la última descarga tiene más de 90 minutos (para que se note si el teléfono frenó las actualizaciones). */
internal fun edad(ms: Long): String = when {
    ms < 90 * 60_000L -> ""
    ms < 24 * 3_600_000L -> " · hace ${ms / 3_600_000L} h"
    else -> " · hace ${ms / 86_400_000L} d"
}
