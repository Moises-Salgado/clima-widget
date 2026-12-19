package cl.moises.climawidget.wallpaper

import android.graphics.Color
import cl.moises.climawidget.core.Scene
import cl.moises.climawidget.core.Sky
import cl.moises.climawidget.core.TimeOfDay
import kotlin.math.abs
import kotlin.math.pow

/**
 * Parámetros visuales continuos de una escena. Todo es numérico para poder
 * interpolar suavemente entre dos escenas (transición de 1,5 s) sin asignar memoria.
 */
internal class Look {
    val sky = IntArray(3)          // degradado: arriba, medio, abajo
    var sunAlpha = 0f
    var sunProgress = 0.5f
    var warm = 0f                  // 0 sol blanco-dorado, 1 sol naranjo de atardecer
    var night = 0f                 // 0 día, 1 noche (tiñe lluvia y nieve)
    var moonAlpha = 0f
    var moonPhase = 0.5f
    var starAlpha = 0f
    var cloudCover = 0f
    var cloudTint = Color.WHITE
    var cloudAlpha = 1f
    var rain = 0f
    var drizzle = 0f               // 0 lluvia normal, 1 llovizna fina
    var snow = 0f
    var fog = 0f
    var storm = 0f
    var wind = 10f

    fun copyFrom(o: Look) {
        sky[0] = o.sky[0]; sky[1] = o.sky[1]; sky[2] = o.sky[2]
        sunAlpha = o.sunAlpha; sunProgress = o.sunProgress; warm = o.warm; night = o.night
        moonAlpha = o.moonAlpha; moonPhase = o.moonPhase; starAlpha = o.starAlpha
        cloudCover = o.cloudCover; cloudTint = o.cloudTint; cloudAlpha = o.cloudAlpha
        rain = o.rain; drizzle = o.drizzle; snow = o.snow; fog = o.fog; storm = o.storm; wind = o.wind
    }

    fun lerp(a: Look, b: Look, t: Float) {
        for (i in 0..2) sky[i] = SkyArt.lerpColor(a.sky[i], b.sky[i], t)
        sunAlpha = SkyArt.lerp(a.sunAlpha, b.sunAlpha, t)
        sunProgress = SkyArt.lerp(a.sunProgress, b.sunProgress, t)
        warm = SkyArt.lerp(a.warm, b.warm, t)
        night = SkyArt.lerp(a.night, b.night, t)
        moonAlpha = SkyArt.lerp(a.moonAlpha, b.moonAlpha, t)
        moonPhase = b.moonPhase    // cambia muy lento; no se interpola (evita el salto 0,99 → 0)
        starAlpha = SkyArt.lerp(a.starAlpha, b.starAlpha, t)
        cloudCover = SkyArt.lerp(a.cloudCover, b.cloudCover, t)
        cloudTint = SkyArt.lerpColor(a.cloudTint, b.cloudTint, t)
        cloudAlpha = SkyArt.lerp(a.cloudAlpha, b.cloudAlpha, t)
        rain = SkyArt.lerp(a.rain, b.rain, t)
        drizzle = SkyArt.lerp(a.drizzle, b.drizzle, t)
        snow = SkyArt.lerp(a.snow, b.snow, t)
        fog = SkyArt.lerp(a.fog, b.fog, t)
        storm = SkyArt.lerp(a.storm, b.storm, t)
        wind = SkyArt.lerp(a.wind, b.wind, t)
    }

    /** true si ambas miradas son prácticamente iguales (no vale la pena una transición). */
    fun near(o: Look): Boolean =
        sky[0] == o.sky[0] && sky[1] == o.sky[1] && sky[2] == o.sky[2] &&
            cloudTint == o.cloudTint &&
            abs(sunAlpha - o.sunAlpha) < 0.01f && abs(sunProgress - o.sunProgress) < 0.002f &&
            abs(warm - o.warm) < 0.01f && abs(moonAlpha - o.moonAlpha) < 0.01f &&
            abs(moonPhase - o.moonPhase) < 0.002f && abs(starAlpha - o.starAlpha) < 0.01f &&
            abs(cloudCover - o.cloudCover) < 0.01f && abs(rain - o.rain) < 0.01f &&
            abs(snow - o.snow) < 0.01f && abs(fog - o.fog) < 0.01f && abs(storm - o.storm) < 0.01f &&
            abs(wind - o.wind) < 0.5f && abs(drizzle - o.drizzle) < 0.01f && abs(cloudAlpha - o.cloudAlpha) < 0.01f
}

/** Paletas y reglas de arte compartidas por el fondo animado y la versión estática. */
internal object SkyArt {

    fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    fun smooth(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    fun lerpColor(a: Int, b: Int, t: Float): Int {
        if (t <= 0f) return a
        if (t >= 1f) return b
        val aa = (a ushr 24) and 0xFF; val ar = (a shr 16) and 0xFF; val ag = (a shr 8) and 0xFF; val ab = a and 0xFF
        val ba = (b ushr 24) and 0xFF; val br = (b shr 16) and 0xFF; val bg = (b shr 8) and 0xFF; val bb = b and 0xFF
        val ra = (aa + (ba - aa) * t + 0.5f).toInt()
        val rr = (ar + (br - ar) * t + 0.5f).toInt()
        val rg = (ag + (bg - ag) * t + 0.5f).toInt()
        val rb = (ab + (bb - ab) * t + 0.5f).toInt()
        return (ra shl 24) or (rr shl 16) or (rg shl 8) or rb
    }

    /** Multiplica dos colores canal a canal (alfa = 255). */
    fun mul(a: Int, b: Int): Int {
        val r = ((a shr 16) and 0xFF) * ((b shr 16) and 0xFF) / 255
        val g = ((a shr 8) and 0xFF) * ((b shr 8) and 0xFF) / 255
        val bl = (a and 0xFF) * (b and 0xFF) / 255
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
    }

    fun darken(c: Int, f: Float): Int {
        val r = (((c shr 16) and 0xFF) * f).toInt().coerceIn(0, 255)
        val g = (((c shr 8) and 0xFF) * f).toInt().coerceIn(0, 255)
        val b = ((c and 0xFF) * f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    /** Cuánto cielo despejado se ve (1 despejado … 0 cubierto por lluvia/tormenta). */
    fun clearness(sky: Sky): Float = when (sky) {
        Sky.CLEAR -> 1f
        Sky.PARTLY -> 0.75f
        Sky.CLOUDY -> 0.35f
        Sky.OVERCAST -> 0.12f
        Sky.FOG -> 0.2f
        Sky.DRIZZLE -> 0.08f
        Sky.SNOW -> 0.08f
        Sky.RAIN, Sky.HEAVY_RAIN, Sky.STORM -> 0f
    }

    private fun dayPalette(sky: Sky): IntArray = when (sky) {
        Sky.CLEAR -> DAY_CLEAR
        Sky.PARTLY -> DAY_PARTLY
        Sky.CLOUDY -> DAY_CLOUDY
        Sky.OVERCAST -> DAY_OVERCAST
        Sky.FOG -> DAY_FOG
        Sky.DRIZZLE -> DAY_DRIZZLE
        Sky.RAIN -> DAY_RAIN
        Sky.HEAVY_RAIN -> DAY_HEAVY
        Sky.STORM -> DAY_STORM
        Sky.SNOW -> DAY_SNOW
    }

    /** Degradado del cielo (3 colores) según la hora y el tipo de cielo. */
    fun skyColors(time: TimeOfDay, sky: Sky, out: IntArray) {
        val day = dayPalette(sky)
        val weight = 1f - clearness(sky)       // cuánto manda el mal tiempo sobre el color de la hora
        when (time) {
            TimeOfDay.DAY -> for (i in 0..2) out[i] = day[i]
            TimeOfDay.DAWN -> for (i in 0..2) out[i] = lerpColor(DAWN[i], darken(day[i], 0.8f), weight * 0.85f)
            TimeOfDay.DUSK -> for (i in 0..2) out[i] = lerpColor(DUSK[i], darken(day[i], 0.7f), weight * 0.85f)
            TimeOfDay.NIGHT -> for (i in 0..2) out[i] = lerpColor(NIGHT[i], darken(day[i], 0.26f), weight * 0.9f)
        }
    }

    /** Color por el que se multiplican las nubes (blancas en el bitmap). */
    fun cloudTint(time: TimeOfDay, sky: Sky): Int {
        val base = when (sky) {
            Sky.CLEAR, Sky.PARTLY -> 0xFFFFFFFF.toInt()
            Sky.CLOUDY -> 0xFFE4E9F0.toInt()
            Sky.OVERCAST -> 0xFFC4C9D1.toInt()
            Sky.FOG -> 0xFFEDEFF2.toInt()
            Sky.DRIZZLE -> 0xFFB0B9C5.toInt()
            Sky.RAIN -> 0xFF8C95A2.toInt()
            Sky.HEAVY_RAIN -> 0xFF717A88.toInt()
            Sky.STORM -> 0xFF4A5366.toInt()
            Sky.SNOW -> 0xFFDCE2EA.toInt()
        }
        return when (time) {
            TimeOfDay.DAY -> base
            TimeOfDay.DAWN -> mul(base, 0xFFFFD3C8.toInt())
            TimeOfDay.DUSK -> mul(base, 0xFFFFBE9E.toInt())
            TimeOfDay.NIGHT -> mul(base, 0xFF3E4966.toInt())
        }
    }

    fun look(s: Scene, out: Look) {
        val clear = clearness(s.sky)
        skyColors(s.time, s.sky, out.sky)
        val isNight = s.time == TimeOfDay.NIGHT
        out.sunAlpha = if (isNight) 0f else clear
        out.sunProgress = s.sunProgress.coerceIn(0f, 1f)
        out.warm = when (s.time) { TimeOfDay.DAWN -> 0.75f; TimeOfDay.DUSK -> 1f; else -> 0f }
        out.night = when (s.time) { TimeOfDay.NIGHT -> 1f; TimeOfDay.DAY -> 0f; else -> 0.35f }
        out.moonAlpha = if (isNight) clear else 0f
        out.moonPhase = s.moonPhase.coerceIn(0f, 1f)
        out.starAlpha = when (s.time) {
            TimeOfDay.NIGHT -> clear.pow(1.5f)
            TimeOfDay.DAWN, TimeOfDay.DUSK -> clear * 0.12f
            TimeOfDay.DAY -> 0f
        }
        out.cloudCover = s.cloudCover.coerceIn(0f, 1f)
        out.cloudTint = cloudTint(s.time, s.sky)
        out.cloudAlpha = if (s.sky == Sky.FOG) 0.6f else 1f
        val p = s.precipitation.coerceIn(0f, 1f)
        out.rain = when (s.sky) {
            Sky.DRIZZLE, Sky.RAIN, Sky.HEAVY_RAIN -> p
            Sky.STORM -> p.coerceAtLeast(0.8f)
            else -> 0f
        }
        out.drizzle = if (s.sky == Sky.DRIZZLE) 1f else 0f
        out.snow = if (s.sky == Sky.SNOW) p.coerceAtLeast(0.3f) else 0f
        out.fog = when (s.sky) {
            Sky.FOG -> 1f
            Sky.OVERCAST -> 0.12f
            Sky.DRIZZLE -> 0.3f
            Sky.RAIN -> 0.18f
            Sky.HEAVY_RAIN -> 0.25f
            Sky.SNOW -> 0.25f
            Sky.STORM -> 0.15f
            else -> 0f
        }
        out.storm = if (s.sky == Sky.STORM) 1f else 0f
        out.wind = s.windKmh.coerceIn(0f, 90f)
    }

    private val DAY_CLEAR = intArrayOf(0xFF0A5BD3.toInt(), 0xFF2D8EF2.toInt(), 0xFF95D6FF.toInt())
    private val DAY_PARTLY = intArrayOf(0xFF1767C8.toInt(), 0xFF4596E3.toInt(), 0xFFA6D4F5.toInt())
    private val DAY_CLOUDY = intArrayOf(0xFF557390.toInt(), 0xFF7E96AD.toInt(), 0xFFB3C2D0.toInt())
    private val DAY_OVERCAST = intArrayOf(0xFF66707D.toInt(), 0xFF878F9A.toInt(), 0xFFADB3BA.toInt())
    private val DAY_FOG = intArrayOf(0xFFA7B0B9.toInt(), 0xFFC5CBD1.toInt(), 0xFFE0E3E6.toInt())
    private val DAY_DRIZZLE = intArrayOf(0xFF526376.toInt(), 0xFF718297.toInt(), 0xFF98A6B5.toInt())
    private val DAY_RAIN = intArrayOf(0xFF38424F.toInt(), 0xFF525E6D.toInt(), 0xFF73808F.toInt())
    private val DAY_HEAVY = intArrayOf(0xFF29313C.toInt(), 0xFF404A57.toInt(), 0xFF5B6674.toInt())
    private val DAY_STORM = intArrayOf(0xFF10151F.toInt(), 0xFF1F2636.toInt(), 0xFF353D4F.toInt())
    private val DAY_SNOW = intArrayOf(0xFF8D9BAA.toInt(), 0xFFB4C0CB.toInt(), 0xFFDCE3EA.toInt())
    private val DAWN = intArrayOf(0xFF35488F.toInt(), 0xFFC77AA8.toInt(), 0xFFFFB98E.toInt())   // rosa-durazno
    private val DUSK = intArrayOf(0xFF262766.toInt(), 0xFF8E4C99.toInt(), 0xFFFF8A4A.toInt())   // naranjo-violeta
    private val NIGHT = intArrayOf(0xFF020A22.toInt(), 0xFF0A1944.toInt(), 0xFF1C3468.toInt())  // azul profundo
}

/** Generador pseudoaleatorio xorshift: rápido, reproducible y sin asignar memoria. */
internal class Rng(seed: Long) {
    private var state = 1L

    init { seed(seed) }

    fun seed(v: Long) {
        state = v xor 0x5DEECE66DL
        if (state == 0L) state = 1L
        repeat(4) { nextFloat() }
    }

    fun nextFloat(): Float {
        var x = state
        x = x xor (x shl 13)
        x = x xor (x ushr 7)
        x = x xor (x shl 17)
        state = x
        return (x ushr 40).toFloat() / 16_777_216f
    }

    fun range(a: Float, b: Float): Float = a + (b - a) * nextFloat()
}
