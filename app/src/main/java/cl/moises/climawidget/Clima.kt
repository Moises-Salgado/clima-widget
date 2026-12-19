package cl.moises.climawidget

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.Tasks
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Ubicación por GPS → comuna → clima de Open-Meteo, guardado para el widget. */
object Clima {
    private const val PREFS = "clima"

    data class Datos(
        val lugar: String,
        val temp: Double,
        val codigo: Int,
        val esDia: Boolean,
        val max: Double,
        val min: Double,
        val fase: String,       // dia, crepusculo, noche, gris (la del momento de la descarga)
        val actualizado: Long,
        val sale: Long = 0L,    // amanecer y atardecer de hoy, en milisegundos
        val pone: Long = 0L,
    ) {
        /** La fase del cielo AHORA, aunque la última descarga sea de hace horas. */
        fun faseAhora(ahora: Long = System.currentTimeMillis()): String {
            if (sale == 0L || pone == 0L) return fase
            val dia = 24 * 3600_000L
            // Lleva amanecer y atardecer al día de hoy (por si la descarga fue ayer).
            val dias = Math.floorDiv(ahora - sale + 12 * 3600_000L, dia)
            val s = sale + dias * dia
            val p = pone + dias * dia
            val margen = 45 * 60_000L
            return when {
                abs(ahora - s) < margen || abs(ahora - p) < margen -> "crepusculo"
                ahora in s..p -> if (codigo >= 3) "gris" else "dia"
                else -> "noche"
            }
        }

        fun esDiaAhora(): Boolean = faseAhora().let { it == "dia" || it == "gris" || (it == "crepusculo" && esDia) }
    }

    fun tienePermiso(ctx: Context): Boolean =
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun tienePermisoSiempre(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun leer(ctx: Context): Datos? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!p.contains("temp")) return null
        return Datos(
            lugar = p.getString("lugar", "") ?: "",
            temp = p.getFloat("temp", 0f).toDouble(),
            codigo = p.getInt("codigo", 0),
            esDia = p.getBoolean("esDia", true),
            max = p.getFloat("max", 0f).toDouble(),
            min = p.getFloat("min", 0f).toDouble(),
            fase = p.getString("fase", "dia") ?: "dia",
            actualizado = p.getLong("actualizado", 0L),
            sale = p.getLong("sale", 0L),
            pone = p.getLong("pone", 0L),
        )
    }

    private fun guardar(ctx: Context, d: Datos, lat: Double, lon: Double) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("lugar", d.lugar).putFloat("temp", d.temp.toFloat()).putInt("codigo", d.codigo)
            .putBoolean("esDia", d.esDia).putFloat("max", d.max.toFloat()).putFloat("min", d.min.toFloat())
            .putString("fase", d.fase).putLong("actualizado", d.actualizado)
            .putLong("sale", d.sale).putLong("pone", d.pone)
            .putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
    }

    /** Las últimas coordenadas y comuna conocidas, para seguir dando el clima si el GPS no responde. */
    private fun ultimoLugar(ctx: Context): Triple<Double, Double, String>? {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lat = p.getString("lat", null)?.toDoubleOrNull() ?: return null
        val lon = p.getString("lon", null)?.toDoubleOrNull() ?: return null
        return Triple(lat, lon, p.getString("lugar", "") ?: "")
    }

    fun ultimoIntento(ctx: Context): Long = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong("intento", 0L)
    fun marcarIntento(ctx: Context) = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("intento", System.currentTimeMillis()).apply()

    /** Hace todo el trabajo. Corre en un hilo de fondo (WorkManager). Devuelve true si actualizó. */
    fun actualizar(ctx: Context): Boolean {
        // Si el GPS no responde (por ejemplo, sin el permiso "todo el tiempo"), se usa el último lugar conocido.
        val loc = ubicacion(ctx)
        val previo = ultimoLugar(ctx)
        val lat = loc?.latitude ?: previo?.first ?: return false
        val lon = loc?.longitude ?: previo?.second ?: return false
        val nombre = if (loc != null) comuna(ctx, lat, lon) ?: previo?.third?.takeIf { it.isNotBlank() } else previo?.third
        val json = descargar(lat, lon)
        val actual = json.getJSONObject("current")
        val diario = json.getJSONObject("daily")
        val codigo = actual.getInt("weather_code")
        val esDia = actual.getInt("is_day") == 1
        val zona = runCatching { ZoneId.of(json.getString("timezone")) }.getOrDefault(ZoneId.systemDefault())
        fun epoch(clave: String) = runCatching {
            LocalDateTime.parse(diario.getJSONArray(clave).getString(0)).atZone(zona).toInstant().toEpochMilli()
        }.getOrDefault(0L)
        val fase = runCatching {
            val ahora = LocalDateTime.now(zona)
            val sale = LocalDateTime.parse(diario.getJSONArray("sunrise").getString(0))
            val pone = LocalDateTime.parse(diario.getJSONArray("sunset").getString(0))
            fun cerca(t: LocalDateTime) = abs(Duration.between(t, ahora).toMinutes()) < 45
            when {
                cerca(sale) || cerca(pone) -> "crepusculo"
                ahora.isAfter(sale) && ahora.isBefore(pone) -> if (codigo >= 3) "gris" else "dia"
                else -> "noche"
            }
        }.getOrElse { if (esDia) (if (codigo >= 3) "gris" else "dia") else "noche" }

        guardar(
            ctx, Datos(
                lugar = nombre ?: "Tu ubicación",
                temp = actual.getDouble("temperature_2m"),
                codigo = codigo,
                esDia = esDia,
                max = diario.getJSONArray("temperature_2m_max").getDouble(0),
                min = diario.getJSONArray("temperature_2m_min").getDouble(0),
                fase = fase,
                actualizado = System.currentTimeMillis(),
                sale = epoch("sunrise"),
                pone = epoch("sunset"),
            ), lat, lon
        )
        return true
    }

    @SuppressLint("MissingPermission")
    private fun ubicacion(ctx: Context): Location? {
        if (!tienePermiso(ctx)) return null
        val cliente = LocationServices.getFusedLocationProviderClient(ctx)
        val actual = runCatching {
            Tasks.await(cliente.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null), 25, TimeUnit.SECONDS)
        }.getOrNull()
        return actual ?: runCatching { Tasks.await(cliente.lastLocation, 5, TimeUnit.SECONDS) }.getOrNull()
    }

    /** En Chile, la "localidad" que entrega el geocodificador es la comuna (Hualpén, Talcahuano, Providencia...). */
    private fun comuna(ctx: Context, lat: Double, lon: Double): String? = runCatching {
        if (!Geocoder.isPresent()) return null
        @Suppress("DEPRECATION")
        val dir = Geocoder(ctx, Locale("es", "CL")).getFromLocation(lat, lon, 1)?.firstOrNull() ?: return null
        // locality = comuna; subAdminArea en Chile es la provincia: solo como último recurso.
        dir.locality ?: dir.subLocality ?: dir.subAdminArea
    }.getOrNull()

    private fun descargar(lat: Double, lon: Double): JSONObject {
        val url = URL(
            String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&current=temperature_2m,weather_code,is_day" +
                    "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset" +
                    "&timezone=auto&forecast_days=1",
                lat, lon
            )
        )
        val con = url.openConnection() as HttpURLConnection
        con.connectTimeout = 15000
        con.readTimeout = 15000
        con.setRequestProperty("User-Agent", "ClimaWidget/1.0 (Android)")
        try {
            if (con.responseCode != 200) throw IllegalStateException("HTTP " + con.responseCode)
            return JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        } finally {
            con.disconnect()
        }
    }

    fun palabra(c: Int): String = when {
        c == 0 -> "Despejado"
        c == 1 -> "Casi despejado"
        c == 2 -> "Algo nublado"
        c == 3 -> "Nublado"
        c <= 48 -> "Niebla"
        c in listOf(56, 57, 66, 67) -> "Lluvia helada"
        c <= 57 -> "Llovizna"
        c <= 67 -> "Lluvia"
        c <= 77 -> "Nieve"
        c <= 82 -> "Chubascos"
        c <= 86 -> "Chubascos de nieve"
        else -> "Tormenta"
    }

    fun icono(c: Int, dia: Boolean): Int = when {
        c == 0 -> if (dia) R.drawable.ic_sol else R.drawable.ic_luna
        c <= 2 -> if (dia) R.drawable.ic_parcial_dia else R.drawable.ic_parcial_noche
        c == 3 -> R.drawable.ic_nube
        c <= 48 -> R.drawable.ic_niebla
        c in 71..77 || c == 85 || c == 86 -> R.drawable.ic_nieve
        c >= 95 -> R.drawable.ic_tormenta
        else -> R.drawable.ic_lluvia
    }

    fun grados(t: Double) = "${t.roundToInt()}°"
}
