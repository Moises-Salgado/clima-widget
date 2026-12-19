package cl.moises.climawidget.work

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Day
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.SettingsStore
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherCodes
import cl.moises.climawidget.data.Permissions
import cl.moises.climawidget.data.QuakeText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Avisos: lluvia próxima, UV alto, helada, resumen matinal y sismos cercanos. */
object Alerts {
    private const val CHANNEL_WEATHER = "clima"
    private const val CHANNEL_QUAKES = "sismos"

    private const val ID_RAIN = 1001
    private const val ID_UV = 1002
    private const val ID_FROST = 1003
    private const val ID_MORNING = 1004
    private const val ID_QUAKE_BASE = 2000

    private const val PREFS = "dt_avisos"
    private const val KEY_RAIN_AT = "rain_at"
    private const val KEY_UV_DAY = "uv_day"
    private const val KEY_FROST_DAY = "frost_day"
    private const val KEY_MORNING_DAY = "morning_day"
    private const val KEY_QUAKES_SEEN = "quakes_seen"

    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L
    private const val RAIN_PROB = 60
    private const val UV_HIGH = 8.0
    private const val FROST_MAX_MIN = 1.0
    private const val QUAKE_FRESH_MS = 12 * HOUR_MS
    private const val MAX_SEEN = 100

    private const val MAIN_ACTIVITY = "cl.moises.climawidget.ui.MainActivity"
    private val LOCALE_CL = Locale("es", "CL")

    /** Crea (o actualiza) los canales "Clima" y "Sismos". Seguro de llamar varias veces. */
    fun createChannels(ctx: Context) {
        val nm = NotificationManagerCompat.from(ctx)
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_WEATHER, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(ctx.getString(R.string.dt_channel_weather))
                .setDescription(ctx.getString(R.string.dt_channel_weather_desc))
                .build()
        )
        nm.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_QUAKES, NotificationManagerCompat.IMPORTANCE_HIGH)
                .setName(ctx.getString(R.string.dt_channel_quakes))
                .setDescription(ctx.getString(R.string.dt_channel_quakes_desc))
                .build()
        )
    }

    /** Revisa todas las reglas con el clima dado y muestra los avisos que correspondan (respeta Settings y permisos). */
    fun check(ctx: Context, weather: Weather) {
        val app = ctx.applicationContext
        if (!Permissions.hasNotifications(app)) return
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return
        createChannels(app)

        val s = SettingsStore.load(app)
        val zone = zoneOf(weather)
        val now = System.currentTimeMillis()
        val local = ZonedDateTime.ofInstant(Instant.ofEpochMilli(now), zone)
        val today = local.toLocalDate()
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

        if (s.alertRain) checkRain(app, weather, now)
        if (s.alertUv) checkUv(app, weather, now, local, today)
        if (s.alertFrost) checkFrost(app, weather, s, now, local, today)
        if (s.morningSummary) checkMorning(app, weather, s, now, local, today)
        if (s.alertQuakes) checkQuakes(app, weather, s, now, zone)
        else rememberQuakes(prefs.getString(KEY_QUAKES_SEEN, "") ?: "", weather.quakes.map { it.id }, app)
    }

    // ---------------------------------------------------------------- reglas

    private fun checkRain(ctx: Context, w: Weather, now: Long) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (now - prefs.getLong(KEY_RAIN_AT, 0L) < 3 * HOUR_MS) return
        // Horas que se cruzan con [ahora, ahora + 1 h].
        val prob = w.hourly
            .filter { it.time + HOUR_MS > now && it.time <= now + HOUR_MS }
            .maxOfOrNull { it.precipProb } ?: return
        if (prob < RAIN_PROB) return
        val text = ctx.getString(R.string.dt_rain_text, w.place.name, prob)
        if (notify(ctx, CHANNEL_WEATHER, ID_RAIN, ctx.getString(R.string.dt_rain_title), text)) {
            prefs.edit().putLong(KEY_RAIN_AT, now).apply()
        }
    }

    private fun checkUv(ctx: Context, w: Weather, now: Long, local: ZonedDateTime, today: LocalDate) {
        if (local.hour < 9) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_UV_DAY, null) == today.toString()) return
        val day = todayOf(w, now) ?: return
        if (day.uvMax < UV_HIGH) return
        val text = ctx.getString(
            R.string.dt_uv_text, w.place.name, day.uvMax.roundToInt(), WeatherCodes.uvLabel(day.uvMax).lowercase(LOCALE_CL)
        )
        if (notify(ctx, CHANNEL_WEATHER, ID_UV, ctx.getString(R.string.dt_uv_title), text)) {
            prefs.edit().putString(KEY_UV_DAY, today.toString()).apply()
        }
    }

    private fun checkFrost(ctx: Context, w: Weather, s: Settings, now: Long, local: ZonedDateTime, today: LocalDate) {
        if (local.hour < 18) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_FROST_DAY, null) == today.toString()) return
        val tomorrow = tomorrowOf(w, now) ?: return
        if (tomorrow.min > FROST_MAX_MIN) return
        val text = ctx.getString(R.string.dt_frost_text, w.place.name, WeatherCodes.temp(tomorrow.min, s.fahrenheit))
        if (notify(ctx, CHANNEL_WEATHER, ID_FROST, ctx.getString(R.string.dt_frost_title), text)) {
            prefs.edit().putString(KEY_FROST_DAY, today.toString()).apply()
        }
    }

    private fun checkMorning(ctx: Context, w: Weather, s: Settings, now: Long, local: ZonedDateTime, today: LocalDate) {
        if (local.hour < s.morningHour || local.hour >= s.morningHour + 3) return
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_MORNING_DAY, null) == today.toString()) return
        val day = todayOf(w, now) ?: return
        val text = ctx.getString(
            R.string.dt_morning_text,
            w.place.name,
            WeatherCodes.temp(day.min, s.fahrenheit),
            WeatherCodes.temp(day.max, s.fahrenheit),
            WeatherCodes.label(day.code).lowercase(LOCALE_CL),
            day.precipProbMax,
        )
        if (notify(ctx, CHANNEL_WEATHER, ID_MORNING, ctx.getString(R.string.dt_morning_title), text)) {
            prefs.edit().putString(KEY_MORNING_DAY, today.toString()).apply()
        }
    }

    private fun checkQuakes(ctx: Context, w: Weather, s: Settings, now: Long, zone: ZoneId) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seenRaw = prefs.getString(KEY_QUAKES_SEEN, "") ?: ""
        val seen = seenRaw.split('|').filter { it.isNotEmpty() }.toSet()
        val handled = ArrayList<String>()
        val clock = DateTimeFormatter.ofPattern("HH:mm", LOCALE_CL)

        // Del más antiguo al más reciente, para que el último aviso quede arriba.
        for (q in w.quakes.sortedBy { it.time }) {
            if (q.id in seen) continue
            if (now - q.time > QUAKE_FRESH_MS) { handled += q.id; continue }
            if (q.magnitude < s.quakeMinMag || q.distanceKm > s.quakeRadiusKm) continue
            val title = ctx.getString(
                R.string.dt_quake_title,
                String.format(LOCALE_CL, "%.1f", q.magnitude),
                q.distanceKm,
                QuakeText.es(q.place),
            )
            val time = ZonedDateTime.ofInstant(Instant.ofEpochMilli(q.time), zone).format(clock)
            val text = ctx.getString(R.string.dt_quake_text, q.depthKm.roundToInt(), time)
            val id = ID_QUAKE_BASE + (q.id.hashCode() and 0x7FFF)
            if (notify(ctx, CHANNEL_QUAKES, id, title, text)) handled += q.id
        }
        if (handled.isNotEmpty()) rememberQuakes(seenRaw, handled, ctx)
    }

    /** Agrega ids a la lista de sismos ya avisados/descartados (máx. MAX_SEEN, los más nuevos al final). */
    private fun rememberQuakes(seenRaw: String, ids: List<String>, ctx: Context) {
        val all = LinkedHashSet<String>()
        seenRaw.split('|').filter { it.isNotEmpty() }.forEach { all += it }
        ids.filter { it.isNotEmpty() && !it.contains('|') }.forEach { all += it }
        val trimmed = all.toList().takeLast(MAX_SEEN)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_QUAKES_SEEN, trimmed.joinToString("|")).apply()
    }

    // ---------------------------------------------------------------- utilidades

    private fun zoneOf(w: Weather): ZoneId = try {
        ZoneId.of(w.timezone)
    } catch (e: Exception) {
        ZoneId.systemDefault()
    }

    private fun todayOf(w: Weather, now: Long): Day? =
        w.daily.firstOrNull { now >= it.date && now < it.date + DAY_MS }
            ?: w.daily.lastOrNull { it.date <= now }?.takeIf { now - it.date < 2 * DAY_MS }

    private fun tomorrowOf(w: Weather, now: Long): Day? {
        val idx = w.daily.indexOfFirst { now >= it.date && now < it.date + DAY_MS }
        return if (idx >= 0) w.daily.getOrNull(idx + 1) else null
    }

    /** Muestra una notificación que abre la app. Devuelve true si se pudo mostrar. */
    @SuppressLint("MissingPermission")
    private fun notify(ctx: Context, channel: String, id: Int, title: String, text: String): Boolean {
        if (!Permissions.hasNotifications(ctx)) return false
        val intent = Intent()
            .setClassName(ctx, MAIN_ACTIVITY)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            ctx, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.dt_notif)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setColor(0xFF1E6FD0.toInt())
            .setCategory(if (channel == CHANNEL_QUAKES) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            .setPriority(if (channel == CHANNEL_QUAKES) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return try {
            NotificationManagerCompat.from(ctx).notify(id, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
