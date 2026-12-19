package cl.moises.climawidget.wallpaper

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherCodes
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min

/**
 * Hora y fecha grandes y elegantes sobre el fondo animado, con comuna y temperatura debajo.
 * Los textos se rearman solo una vez por minuto (o si cambian el clima o los ajustes).
 */
internal class ClockOverlay(density: Float) {

    private val d = if (density > 0f) density else 1f
    private val locale: Locale = Locale.forLanguageTag("es-CL")
    private val fmt24 = DateTimeFormatter.ofPattern("HH:mm", locale)
    private val fmt12 = DateTimeFormatter.ofPattern("h:mm", locale)
    private val fmtDate = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", locale)

    private val timePaint = textPaint("sans-serif-thin", 255).apply { letterSpacing = 0.02f }
    private val datePaint = textPaint("sans-serif-light", 240).apply { letterSpacing = 0.04f }
    private val infoPaint = textPaint("sans-serif-medium", 225).apply { letterSpacing = 0.02f }

    private var timeText = ""
    private var dateText = ""
    private var infoText = ""
    private var lastMinute = -1L
    private var dirty = true

    private fun textPaint(family: String, alpha: Int) = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        color = Color.WHITE
        this.alpha = alpha
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(family, Typeface.NORMAL)
        setShadowLayer(8f * d, 0f, 2f * d, 0x66000000)
    }

    fun invalidate() {
        dirty = true
    }

    fun draw(c: Canvas, width: Int, height: Int, settings: Settings, weather: Weather?) {
        val minute = System.currentTimeMillis() / 60_000L
        if (dirty || minute != lastMinute) {
            rebuild(settings, weather)
            lastMinute = minute
            dirty = false
        }
        val w = width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val timeSize = min(w * 0.22f, 92f * d)
        val dateSize = min(w * 0.05f, 19f * d)
        val infoSize = min(w * 0.042f, 16f * d)
        timePaint.textSize = timeSize
        datePaint.textSize = dateSize
        infoPaint.textSize = infoSize

        var y = h * 0.07f + timeSize
        c.drawText(timeText, cx, y, timePaint)
        y += dateSize * 1.7f
        c.drawText(dateText, cx, y, datePaint)
        if (infoText.isNotEmpty()) {
            y += infoSize * 1.8f
            c.drawText(infoText, cx, y, infoPaint)
        }
    }

    private fun rebuild(settings: Settings, weather: Weather?) {
        val now = LocalDateTime.now()
        timeText = now.format(if (settings.use24h) fmt24 else fmt12)
        dateText = now.format(fmtDate).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
        infoText = if (weather == null) "" else {
            weather.place.name + "  ·  " + WeatherCodes.temp(weather.current.temp, settings.fahrenheit) +
                "  ·  " + WeatherCodes.label(weather.current.code)
        }
    }
}
