package cl.moises.climawidget.data

import android.content.Context
import android.util.AtomicFile
import cl.moises.climawidget.core.Air
import cl.moises.climawidget.core.AirHour
import cl.moises.climawidget.core.Current
import cl.moises.climawidget.core.Day
import cl.moises.climawidget.core.Hour
import cl.moises.climawidget.core.Place
import cl.moises.climawidget.core.Quake
import cl.moises.climawidget.core.SettingsStore
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherBus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

object WeatherRepository {
    private const val CACHE_FILE = "weather.json"
    private const val PREFS = "dt_datos"
    private const val KEY_ATTEMPT = "last_attempt"
    private const val KEY_LAT = "last_lat"
    private const val KEY_LON = "last_lon"

    private const val FORECAST_URL = "https://api.open-meteo.com/v1/forecast"
    private const val AIR_URL = "https://air-quality-api.open-meteo.com/v1/air-quality"
    private const val GEOCODING_URL = "https://geocoding-api.open-meteo.com/v1/search"
    private const val QUAKES_URL = "https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson"

    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 86_400_000L

    @Volatile
    private var memory: Weather? = null
    private val mutex = Mutex()

    /** Última descarga guardada (archivo JSON), rápido y sin red. */
    fun cached(ctx: Context): Weather? {
        memory?.let { return it }
        val w = try {
            val bytes = cacheFile(ctx).readFully()
            WeatherJson.fromJson(JSONObject(String(bytes, Charsets.UTF_8)))
        } catch (e: Exception) {
            null
        }
        if (w != null) memory = w
        return w
    }

    /**
     * Ubicación (GPS o comuna elegida) → clima + aire + sismos → guarda → WeatherBus.publish → devuelve.
     * null si falla; el caché anterior se conserva.
     */
    suspend fun refresh(ctx: Context): Weather? = withContext(Dispatchers.IO) {
        val app = ctx.applicationContext
        markAttempt(app)
        mutex.withLock {
            try {
                doRefresh(app)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
        }
    }

    /** Comunas de Chile por nombre (Open-Meteo geocoding). Lista vacía si no hay resultados o falla la red. */
    suspend fun searchPlaces(query: String): List<Place> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList<Place>()
        try {
            val name = URLEncoder.encode(q, "UTF-8").replace("+", "%20")
            val url = "$GEOCODING_URL?name=$name&count=10&language=es&countryCode=CL&format=json"
            val results = Http.getJson(url).optJSONArray("results") ?: return@withContext emptyList<Place>()
            (0 until results.length()).mapNotNull { i ->
                val o = results.optJSONObject(i) ?: return@mapNotNull null
                if (o.isNull("latitude") || o.isNull("longitude")) return@mapNotNull null
                val placeName = o.optS("name").trim()
                if (placeName.isEmpty()) return@mapNotNull null
                Place(placeName, o.optS("admin1"), o.optD("latitude"), o.optD("longitude"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------------------------------------------------------------- interno

    /** Momento del último intento de actualización (lo usa Refresh.lastAttempt). */
    internal fun lastAttempt(ctx: Context): Long =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_ATTEMPT, 0L)

    internal fun markAttempt(ctx: Context) {
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong(KEY_ATTEMPT, System.currentTimeMillis()).apply()
    }

    private suspend fun doRefresh(app: Context): Weather? {
        val settings = SettingsStore.load(app)
        val located = Locator.resolve(app, settings, cached(app)) ?: return null
        val place = located.place
        val now = System.currentTimeMillis()

        val weather = coroutineScope {
            val air = async { fetchAir(place.lat, place.lon) }
            val quakes = async { fetchQuakes(place.lat, place.lon, settings.quakeRadiusKm) }
            val forecast = fetchForecast(place.lat, place.lon, now)
            Weather(
                place = place,
                fromGps = located.fromGps,
                timezone = forecast.timezone,
                fetchedAt = now,
                current = forecast.current,
                hourly = forecast.hourly,
                daily = forecast.daily,
                air = air.await(),
                quakes = quakes.await(),
            )
        }

        writeCache(app, weather)
        memory = weather
        app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAT, place.lat.toString())
            .putString(KEY_LON, place.lon.toString())
            .apply()

        withContext(Dispatchers.Main) {
            try {
                WeatherBus.publish(weather)
            } catch (e: Exception) {
                // Un oyente con errores no debe invalidar la descarga.
            }
        }
        return weather
    }

    private fun cacheFile(ctx: Context) = AtomicFile(File(ctx.filesDir, CACHE_FILE))

    private fun writeCache(ctx: Context, w: Weather) {
        val file = cacheFile(ctx)
        var out: FileOutputStream? = null
        try {
            val bytes = WeatherJson.toJson(w).toString().toByteArray(Charsets.UTF_8)
            out = file.startWrite()
            out.write(bytes)
            file.finishWrite(out)
        } catch (e: Exception) {
            if (out != null) file.failWrite(out)
        }
    }

    private fun coords(lat: Double, lon: Double) =
        String.format(Locale.US, "latitude=%.4f&longitude=%.4f", lat, lon)

    // ---------------------------------------------------------------- pronóstico

    private class Forecast(
        val timezone: String,
        val current: Current,
        val hourly: List<Hour>,
        val daily: List<Day>,
    )

    private fun fetchForecast(lat: Double, lon: Double, now: Long): Forecast {
        val url = FORECAST_URL + "?" + coords(lat, lon) +
            "&current=temperature_2m,apparent_temperature,relative_humidity_2m,wind_speed_10m," +
            "wind_direction_10m,weather_code,is_day,precipitation,uv_index," +
            "wind_gusts_10m,dew_point_2m,pressure_msl,surface_pressure,cloud_cover,visibility" +
            "&hourly=temperature_2m,weather_code,precipitation_probability,is_day," +
            "wind_speed_10m,wind_direction_10m,wind_gusts_10m,relative_humidity_2m,uv_index," +
            "apparent_temperature,precipitation" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max," +
            "uv_index_max,sunrise,sunset,wind_speed_10m_max,wind_gusts_10m_max," +
            "wind_direction_10m_dominant,precipitation_sum,daylight_duration" +
            "&timezone=auto&timeformat=unixtime&forecast_days=7&forecast_hours=48"
        val root = Http.getJson(url)

        val c = root.getJSONObject("current")
        if (c.isNull("temperature_2m")) throw IOException("Respuesta sin temperatura actual")
        val temp = c.optD("temperature_2m")
        val current = Current(
            temp = temp,
            feelsLike = c.optD("apparent_temperature", temp),
            humidity = c.optI("relative_humidity_2m"),
            windKmh = c.optD("wind_speed_10m"),
            windDirDeg = c.optD("wind_direction_10m").roundToInt(),
            code = c.optI("weather_code"),
            isDay = c.optI("is_day", 1) == 1,
            precipitationMm = c.optD("precipitation"),
            uv = c.optD("uv_index"),
            gustsKmh = c.optD("wind_gusts_10m"),
            dewPoint = c.optD("dew_point_2m"),
            pressureHpa = c.optD("pressure_msl", c.optD("surface_pressure")),
            cloudCover = c.optD("cloud_cover").roundToInt(),
            visibilityKm = if (c.isNull("visibility")) -1.0 else {
                val m = c.optD("visibility", -1.0)
                if (m < 0.0) -1.0 else m / 1000.0
            },
        )

        val hourly = ArrayList<Hour>()
        root.optJSONObject("hourly")?.let { h ->
            val times = h.optJSONArray("time")
            val temps = h.optJSONArray("temperature_2m")
            val codes = h.optJSONArray("weather_code")
            val probs = h.optJSONArray("precipitation_probability")
            val days = h.optJSONArray("is_day")
            val winds = h.optJSONArray("wind_speed_10m")
            val dirs = h.optJSONArray("wind_direction_10m")
            val gusts = h.optJSONArray("wind_gusts_10m")
            val hums = h.optJSONArray("relative_humidity_2m")
            val uvs = h.optJSONArray("uv_index")
            val feels = h.optJSONArray("apparent_temperature")
            val precs = h.optJSONArray("precipitation")
            val n = times?.length() ?: 0
            for (i in 0 until n) {
                val t = times.lAt(i) * 1000L
                if (t + HOUR_MS <= now) continue // solo desde la hora en curso
                if (temps == null || i >= temps.length() || temps.isNull(i)) continue
                val hTemp = temps.dAt(i)
                hourly += Hour(
                    time = t,
                    temp = hTemp,
                    code = codes.iAt(i),
                    precipProb = probs.iAt(i),
                    isDay = days.iAt(i, 1) == 1,
                    windKmh = winds.dAt(i),
                    windDirDeg = dirs.dAt(i).roundToInt(),
                    gustsKmh = gusts.dAt(i),
                    humidity = hums.dAt(i).roundToInt(),
                    uv = uvs.dAt(i),
                    feelsLike = feels.dAt(i, hTemp),
                    precipMm = precs.dAt(i),
                )
            }
        }

        val daily = ArrayList<Day>()
        root.optJSONObject("daily")?.let { d ->
            val times = d.optJSONArray("time")
            val codes = d.optJSONArray("weather_code")
            val maxs = d.optJSONArray("temperature_2m_max")
            val mins = d.optJSONArray("temperature_2m_min")
            val probs = d.optJSONArray("precipitation_probability_max")
            val uvs = d.optJSONArray("uv_index_max")
            val rises = d.optJSONArray("sunrise")
            val sets = d.optJSONArray("sunset")
            val windMaxs = d.optJSONArray("wind_speed_10m_max")
            val gustMaxs = d.optJSONArray("wind_gusts_10m_max")
            val domDirs = d.optJSONArray("wind_direction_10m_dominant")
            val precSums = d.optJSONArray("precipitation_sum")
            val daylights = d.optJSONArray("daylight_duration")
            val n = times?.length() ?: 0
            for (i in 0 until n) {
                if (maxs == null || i >= maxs.length() || maxs.isNull(i)) continue
                daily += Day(
                    date = times.lAt(i) * 1000L,
                    max = maxs.dAt(i),
                    min = mins.dAt(i),
                    code = codes.iAt(i),
                    precipProbMax = probs.iAt(i),
                    uvMax = uvs.dAt(i),
                    sunrise = rises.lAt(i) * 1000L,
                    sunset = sets.lAt(i) * 1000L,
                    windMaxKmh = windMaxs.dAt(i),
                    gustMaxKmh = gustMaxs.dAt(i),
                    windDirDeg = domDirs.dAt(i).roundToInt(),
                    precipSumMm = precSums.dAt(i),
                    daylightSec = daylights.dAt(i),
                )
            }
        }

        val tz = root.optS("timezone").ifBlank { TimeZone.getDefault().id }
        return Forecast(tz, current, hourly, daily)
    }

    // ---------------------------------------------------------------- calidad del aire

    private fun fetchAir(lat: Double, lon: Double): Air? = try {
        val url = AIR_URL + "?" + coords(lat, lon) +
            "&current=european_aqi,pm2_5,pm10,ozone,nitrogen_dioxide" +
            "&hourly=european_aqi,pm2_5&forecast_hours=24&timezone=auto&timeformat=unixtime"
        val root = Http.getJson(url)
        val c = root.optJSONObject("current")
        if (c == null || c.isNull("european_aqi")) null
        else Air(
            aqi = c.optD("european_aqi").roundToInt(),
            pm25 = c.optD("pm2_5"),
            pm10 = c.optD("pm10"),
            o3 = c.optD("ozone"),
            no2 = c.optD("nitrogen_dioxide"),
            hourly = parseAirHourly(root.optJSONObject("hourly"), System.currentTimeMillis()),
        )
    } catch (e: Exception) {
        null
    }

    /** Próximas 24 h de índice europeo y PM2.5; se omiten las horas sin índice. Nunca lanza. */
    private fun parseAirHourly(h: JSONObject?, now: Long): List<AirHour> {
        if (h == null) return emptyList()
        val times = h.optJSONArray("time") ?: return emptyList()
        val aqis = h.optJSONArray("european_aqi")
        val pms = h.optJSONArray("pm2_5")
        val list = ArrayList<AirHour>()
        for (i in 0 until times.length()) {
            if (times.isNull(i)) continue
            val t = times.lAt(i) * 1000L
            if (t + HOUR_MS <= now) continue // solo desde la hora en curso
            if (aqis == null || i >= aqis.length() || aqis.isNull(i)) continue
            list += AirHour(time = t, aqi = aqis.dAt(i).roundToInt(), pm25 = pms.dAt(i))
            if (list.size >= 24) break
        }
        return list
    }

    // ---------------------------------------------------------------- sismos

    private fun fetchQuakes(lat: Double, lon: Double, radiusKm: Int): List<Quake> = try {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
        val start = iso.format(Date(System.currentTimeMillis() - 3 * DAY_MS))
        val url = QUAKES_URL + "&" + coords(lat, lon) +
            "&maxradiuskm=" + radiusKm.coerceIn(1, 20_000) +
            "&minmagnitude=3.5&starttime=" + start + "&orderby=time&limit=10"
        val features = Http.getJson(url).optJSONArray("features")
        val list = ArrayList<Quake>()
        if (features != null) {
            for (i in 0 until features.length()) {
                val f = features.optJSONObject(i) ?: continue
                val props = f.optJSONObject("properties") ?: continue
                val coordsArr = f.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                val qLon = coordsArr.dAt(0, Double.NaN)
                val qLat = coordsArr.dAt(1, Double.NaN)
                if (qLat.isNaN() || qLon.isNaN()) continue
                val id = f.optS("id")
                if (id.isEmpty()) continue
                list += Quake(
                    id = id,
                    time = props.optL("time"),
                    magnitude = props.optD("mag"),
                    place = props.optS("place"),
                    distanceKm = Geo.distanceKm(lat, lon, qLat, qLon).roundToInt(),
                    depthKm = coordsArr.dAt(2),
                    url = props.optS("url"),
                )
            }
        }
        list.sortedByDescending { it.time }
    } catch (e: Exception) {
        emptyList()
    }
}
