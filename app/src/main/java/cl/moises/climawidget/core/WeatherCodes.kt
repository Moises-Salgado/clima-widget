package cl.moises.climawidget.core

import cl.moises.climawidget.R
import kotlin.math.roundToInt

/** Tipo de cielo que dibujan el fondo animado, el widget y la app. */
enum class Sky { CLEAR, PARTLY, CLOUDY, OVERCAST, FOG, DRIZZLE, RAIN, HEAVY_RAIN, SNOW, STORM }

object WeatherCodes {
    fun sky(code: Int): Sky = when (code) {
        0 -> Sky.CLEAR
        1, 2 -> Sky.PARTLY
        3 -> Sky.OVERCAST
        45, 48 -> Sky.FOG
        51, 53, 55, 56, 57 -> Sky.DRIZZLE
        61, 63, 66, 80, 81 -> Sky.RAIN
        65, 67, 82 -> Sky.HEAVY_RAIN
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.STORM
        else -> if (code > 3) Sky.CLOUDY else Sky.PARTLY
    }

    fun label(code: Int): String = when (code) {
        0 -> "Despejado"
        1 -> "Casi despejado"
        2 -> "Algo nublado"
        3 -> "Nublado"
        45, 48 -> "Niebla"
        51, 53, 55 -> "Llovizna"
        56, 57, 66, 67 -> "Lluvia helada"
        61, 63 -> "Lluvia"
        65 -> "Lluvia fuerte"
        71, 73, 75, 77 -> "Nieve"
        80, 81 -> "Chubascos"
        82 -> "Chubascos fuertes"
        85, 86 -> "Chubascos de nieve"
        95 -> "Tormenta"
        96, 99 -> "Tormenta con granizo"
        else -> "—"
    }

    /** Ícono vectorial (res/drawable/ic_*.xml). */
    fun icon(code: Int, isDay: Boolean): Int = when (sky(code)) {
        Sky.CLEAR -> if (isDay) R.drawable.ic_sol else R.drawable.ic_luna
        Sky.PARTLY -> if (isDay) R.drawable.ic_parcial_dia else R.drawable.ic_parcial_noche
        Sky.CLOUDY, Sky.OVERCAST -> R.drawable.ic_nube
        Sky.FOG -> R.drawable.ic_niebla
        Sky.DRIZZLE, Sky.RAIN, Sky.HEAVY_RAIN -> R.drawable.ic_lluvia
        Sky.SNOW -> R.drawable.ic_nieve
        Sky.STORM -> R.drawable.ic_tormenta
    }

    fun aqiLabel(aqi: Int): String = when {
        aqi <= 20 -> "Buena"
        aqi <= 40 -> "Aceptable"
        aqi <= 60 -> "Regular"
        aqi <= 80 -> "Mala"
        aqi <= 100 -> "Muy mala"
        else -> "Pésima"
    }

    fun uvLabel(uv: Double): String = when {
        uv < 3 -> "Bajo"
        uv < 6 -> "Moderado"
        uv < 8 -> "Alto"
        uv < 11 -> "Muy alto"
        else -> "Extremo"
    }

    fun windDir(deg: Int): String = listOf("N", "NE", "E", "SE", "S", "SO", "O", "NO")[(((deg % 360) + 360) % 360 + 22) / 45 % 8]

    /** "18°" en °C o °F según ajustes. */
    fun temp(c: Double, fahrenheit: Boolean): String = (if (fahrenheit) c * 9 / 5 + 32 else c).roundToInt().toString() + "°"
}
