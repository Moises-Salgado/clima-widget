package cl.moises.climawidget.ui

import android.content.Context
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Day
import cl.moises.climawidget.core.Place
import cl.moises.climawidget.core.Weather
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Formatos de hora, fecha y números para la interfaz (español de Chile). */
object Fmt {
    val locale: Locale = Locale("es", "CL")
    private val f24: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", locale)
    private val f12: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mm", locale)
    private val h12: DateTimeFormatter = DateTimeFormatter.ofPattern("h a", locale)
    private val fecha: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", locale)

    fun zone(w: Weather?): ZoneId =
        w?.timezone?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: ZoneId.systemDefault()

    fun date(ms: Long, z: ZoneId): LocalDate = Instant.ofEpochMilli(ms).atZone(z).toLocalDate()

    fun clock(ms: Long, z: ZoneId, use24h: Boolean): String =
        Instant.ofEpochMilli(ms).atZone(z).format(if (use24h) f24 else f12)

    fun hourLabel(ms: Long, z: ZoneId, use24h: Boolean): String =
        Instant.ofEpochMilli(ms).atZone(z).format(if (use24h) f24 else h12)

    fun dateLong(ms: Long, z: ZoneId): String =
        Instant.ofEpochMilli(ms).atZone(z).format(fecha).replaceFirstChar { it.titlecase(locale) }

    fun dayShort(ctx: Context, ms: Long, z: ZoneId, now: Long): String {
        val d = date(ms, z)
        if (d == date(now, z)) return ctx.getString(R.string.ui_hoy)
        val names = ctx.resources.getStringArray(R.array.ui_dias_cortos)
        return names[(d.dayOfWeek.value - 1).coerceIn(0, names.size - 1)]
    }

    fun ago(ctx: Context, ms: Long, now: Long): String {
        val min = ((now - ms) / 60_000L).coerceAtLeast(0L)
        return when {
            min < 1 -> ctx.getString(R.string.ui_hace_recien)
            min < 60 -> ctx.getString(R.string.ui_hace_min, min.toInt())
            min < 60 * 24 -> ctx.getString(R.string.ui_hace_h, (min / 60).toInt())
            min < 60 * 48 -> ctx.getString(R.string.ui_hace_un_dia)
            else -> ctx.getString(R.string.ui_hace_dias, (min / 1440).toInt())
        }
    }

    /** El pronóstico diario que corresponde a hoy (o el primero si la descarga es vieja). */
    fun today(w: Weather, now: Long): Day? {
        val z = zone(w)
        val d = date(now, z)
        return w.daily.firstOrNull { date(it.date, z) == d } ?: w.daily.firstOrNull()
    }

    private val diaMes: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE d 'de' MMM", locale)
    private val diaCorto: DateTimeFormatter = DateTimeFormatter.ofPattern("EEE", locale)

    /** "sáb 20 de dic." */
    fun dayMonth(ms: Long, z: ZoneId): String = Instant.ofEpochMilli(ms).atZone(z).format(diaMes)

    /** "sáb" */
    fun weekdayShort(ms: Long, z: ZoneId): String = Instant.ofEpochMilli(ms).atZone(z).format(diaCorto).removeSuffix(".")

    /** "14 h 05 min" */
    fun duration(ctx: Context, seconds: Long): String {
        val total = (seconds / 60L).coerceAtLeast(0L)
        return ctx.getString(R.string.ui_duracion_valor, (total / 60L).toInt(), (total % 60L).toInt())
    }

    fun decimal(v: Double, digits: Int = 1): String = String.format(locale, "%." + digits + "f", v)

    fun samePlace(a: Place, b: Place): Boolean =
        a.name == b.name && abs(a.lat - b.lat) < 0.01 && abs(a.lon - b.lon) < 0.01
}
