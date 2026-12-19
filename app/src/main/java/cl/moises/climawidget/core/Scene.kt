package cl.moises.climawidget.core

import kotlin.math.abs
import kotlin.math.floor

enum class TimeOfDay { DAWN, DAY, DUSK, NIGHT }

/**
 * Lo que hay que dibujar en un momento dado. Lo usan el fondo animado (cada cuadro),
 * el widget (imagen fija) y la vista previa de la app.
 */
data class Scene(
    val sky: Sky,
    val time: TimeOfDay,
    val sunProgress: Float,    // 0 = amanecer, 1 = atardecer (fuera de ese rango de noche)
    val moonPhase: Float,      // 0 nueva, 0.25 creciente, 0.5 llena, 0.75 menguante
    val windKmh: Float,
    val cloudCover: Float,     // 0..1 cuántas nubes dibujar
    val precipitation: Float,  // 0..1 intensidad de lluvia o nieve
)

object SceneFactory {
    private const val TWILIGHT = 45 * 60_000L

    fun from(w: Weather?, now: Long = System.currentTimeMillis()): Scene {
        if (w == null) {
            val h = java.time.LocalTime.now().hour
            val t = when (h) { in 7..19 -> TimeOfDay.DAY; 6, 20 -> TimeOfDay.DUSK; else -> TimeOfDay.NIGHT }
            return Scene(Sky.PARTLY, t, ((h - 7) / 12f).coerceIn(0f, 1f), MoonPhase.at(now), 10f, 0.4f, 0f)
        }
        // El código de la hora en curso manda (más fresco que "current" si la descarga es vieja).
        val hour = w.hourly.lastOrNull { it.time <= now }?.takeIf { now - it.time < 3_600_000L }
        val code = hour?.code ?: w.current.code
        val sky = WeatherCodes.sky(code)

        val today = w.daily.lastOrNull { it.date <= now } ?: w.daily.firstOrNull()
        var rise = today?.sunrise ?: 0L
        var set = today?.sunset ?: 0L
        if (rise > 0 && set > 0) {
            // Si la descarga es de otro día, lleva amanecer y atardecer a hoy.
            val days = floor((now - rise + 12 * 3_600_000.0) / 86_400_000.0).toLong()
            rise += days * 86_400_000L; set += days * 86_400_000L
        }
        val time = when {
            rise == 0L -> if (w.current.isDay) TimeOfDay.DAY else TimeOfDay.NIGHT
            abs(now - rise) < TWILIGHT -> TimeOfDay.DAWN
            abs(now - set) < TWILIGHT -> TimeOfDay.DUSK
            now in rise..set -> TimeOfDay.DAY
            else -> TimeOfDay.NIGHT
        }
        val progress = if (rise > 0 && set > rise) ((now - rise).toFloat() / (set - rise)).coerceIn(0f, 1f) else 0.5f
        val cover = when (sky) {
            Sky.CLEAR -> 0.05f; Sky.PARTLY -> if (code == 1) 0.3f else 0.5f; Sky.CLOUDY -> 0.75f
            Sky.OVERCAST, Sky.FOG -> 1f; Sky.DRIZZLE -> 0.85f; else -> 1f
        }
        val precip = when (sky) {
            Sky.DRIZZLE -> 0.3f; Sky.RAIN -> 0.6f; Sky.HEAVY_RAIN, Sky.STORM -> 1f
            Sky.SNOW -> if (code == 75 || code == 86) 0.9f else 0.5f
            else -> 0f
        }
        return Scene(sky, time, progress, MoonPhase.at(now), w.current.windKmh.toFloat(), cover, precip)
    }
}

object MoonPhase {
    private const val SYNODIC = 29.530588853
    private const val NEW_MOON_2000 = 947_182_440_000L // 6 ene 2000 18:14 UTC

    /** 0 = luna nueva, 0.5 = llena. */
    fun at(now: Long): Float {
        val days = (now - NEW_MOON_2000) / 86_400_000.0
        val p = (days / SYNODIC) % 1.0
        return (if (p < 0) p + 1 else p).toFloat()
    }

    fun name(phase: Float): String = when {
        phase < 0.03f || phase > 0.97f -> "Luna nueva"
        phase < 0.22f -> "Creciente"
        phase < 0.28f -> "Cuarto creciente"
        phase < 0.47f -> "Gibosa creciente"
        phase < 0.53f -> "Luna llena"
        phase < 0.72f -> "Gibosa menguante"
        phase < 0.78f -> "Cuarto menguante"
        else -> "Menguante"
    }
}
