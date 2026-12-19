package cl.moises.climawidget.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** HTTP simple y bloqueante (llamar siempre desde Dispatchers.IO). */
internal object Http {
    private const val TIMEOUT_MS = 15_000
    private const val USER_AGENT = "ClimaAqui/2.0 (Android)"

    fun getJson(url: String): JSONObject = JSONObject(getText(url))

    fun getText(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.requestMethod = "GET"
            conn.useCaches = false
            conn.setRequestProperty("User-Agent", USER_AGENT)
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("HTTP $code en $url")
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}

/** Distancias sobre la Tierra (fórmula de haversine). */
internal object Geo {
    private const val EARTH_RADIUS_KM = 6371.0

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
        return 2 * EARTH_RADIUS_KM * asin(min(1.0, sqrt(a)))
    }
}

// --- Lectura tolerante de JSON (null, ausente o NaN → valor por defecto) ---

internal fun JSONObject.optD(key: String, def: Double = 0.0): Double {
    if (isNull(key)) return def
    val v = optDouble(key, def)
    return if (v.isNaN() || v.isInfinite()) def else v
}

internal fun JSONObject.optI(key: String, def: Int = 0): Int = if (isNull(key)) def else optInt(key, def)

internal fun JSONObject.optL(key: String, def: Long = 0L): Long = if (isNull(key)) def else optLong(key, def)

internal fun JSONObject.optS(key: String, def: String = ""): String = if (isNull(key)) def else optString(key, def)

internal fun JSONObject.optB(key: String, def: Boolean = false): Boolean = if (isNull(key)) def else optBoolean(key, def)

internal fun JSONArray?.dAt(i: Int, def: Double = 0.0): Double {
    if (this == null || i >= length() || isNull(i)) return def
    val v = optDouble(i, def)
    return if (v.isNaN() || v.isInfinite()) def else v
}

internal fun JSONArray?.iAt(i: Int, def: Int = 0): Int =
    if (this == null || i >= length() || isNull(i)) def else optInt(i, def)

internal fun JSONArray?.lAt(i: Int, def: Long = 0L): Long =
    if (this == null || i >= length() || isNull(i)) def else optLong(i, def)

/** Número finito apto para JSONObject.put (que rechaza NaN e infinitos). */
internal fun fin(v: Double): Double = if (v.isNaN() || v.isInfinite()) 0.0 else v
