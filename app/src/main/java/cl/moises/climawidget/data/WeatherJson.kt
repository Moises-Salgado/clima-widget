package cl.moises.climawidget.data

import cl.moises.climawidget.core.Air
import cl.moises.climawidget.core.AirHour
import cl.moises.climawidget.core.Current
import cl.moises.climawidget.core.Day
import cl.moises.climawidget.core.Hour
import cl.moises.climawidget.core.Place
import cl.moises.climawidget.core.Quake
import cl.moises.climawidget.core.Weather
import org.json.JSONArray
import org.json.JSONObject

/** Serialización propia y completa de Weather para el caché en disco. */
internal object WeatherJson {
    private const val VERSION = 2

    fun toJson(w: Weather): JSONObject = JSONObject()
        .put("v", VERSION)
        .put("place", placeToJson(w.place))
        .put("fromGps", w.fromGps)
        .put("timezone", w.timezone)
        .put("fetchedAt", w.fetchedAt)
        .put("current", currentToJson(w.current))
        .put("hourly", JSONArray().apply { w.hourly.forEach { put(hourToJson(it)) } })
        .put("daily", JSONArray().apply { w.daily.forEach { put(dayToJson(it)) } })
        .put("air", w.air?.let { airToJson(it) } ?: JSONObject.NULL)
        .put("quakes", JSONArray().apply { w.quakes.forEach { put(quakeToJson(it)) } })

    fun fromJson(o: JSONObject): Weather = Weather(
        place = placeFromJson(o.getJSONObject("place")),
        fromGps = o.optB("fromGps", true),
        timezone = o.optS("timezone", "America/Santiago"),
        fetchedAt = o.optL("fetchedAt"),
        current = currentFromJson(o.getJSONObject("current")),
        hourly = objects(o.optJSONArray("hourly")).map { hourFromJson(it) },
        daily = objects(o.optJSONArray("daily")).map { dayFromJson(it) },
        air = o.optJSONObject("air")?.let { airFromJson(it) },
        quakes = objects(o.optJSONArray("quakes")).map { quakeFromJson(it) },
    )

    fun placeToJson(p: Place): JSONObject = JSONObject()
        .put("name", p.name).put("admin", p.admin).put("lat", fin(p.lat)).put("lon", fin(p.lon))

    fun placeFromJson(o: JSONObject): Place = Place(
        name = o.optS("name"),
        admin = o.optS("admin"),
        lat = o.getDouble("lat"),
        lon = o.getDouble("lon"),
    )

    private fun objects(a: JSONArray?): List<JSONObject> {
        if (a == null) return emptyList()
        return (0 until a.length()).mapNotNull { a.optJSONObject(it) }
    }

    private fun currentToJson(c: Current): JSONObject = JSONObject()
        .put("temp", fin(c.temp)).put("feelsLike", fin(c.feelsLike)).put("humidity", c.humidity)
        .put("windKmh", fin(c.windKmh)).put("windDirDeg", c.windDirDeg).put("code", c.code)
        .put("isDay", c.isDay).put("precipitationMm", fin(c.precipitationMm)).put("uv", fin(c.uv))
        .put("gustsKmh", fin(c.gustsKmh)).put("dewPoint", fin(c.dewPoint)).put("pressureHpa", fin(c.pressureHpa))
        .put("cloudCover", c.cloudCover).put("visibilityKm", finOr(c.visibilityKm, -1.0))

    private fun currentFromJson(o: JSONObject): Current = Current(
        temp = o.optD("temp"),
        feelsLike = o.optD("feelsLike"),
        humidity = o.optI("humidity"),
        windKmh = o.optD("windKmh"),
        windDirDeg = o.optI("windDirDeg"),
        code = o.optI("code"),
        isDay = o.optB("isDay", true),
        precipitationMm = o.optD("precipitationMm"),
        uv = o.optD("uv"),
        gustsKmh = o.optD("gustsKmh"),
        dewPoint = o.optD("dewPoint"),
        pressureHpa = o.optD("pressureHpa"),
        cloudCover = o.optI("cloudCover"),
        visibilityKm = o.optD("visibilityKm", -1.0),
    )

    private fun hourToJson(h: Hour): JSONObject = JSONObject()
        .put("time", h.time).put("temp", fin(h.temp)).put("code", h.code)
        .put("precipProb", h.precipProb).put("isDay", h.isDay)
        .put("windKmh", fin(h.windKmh)).put("windDirDeg", h.windDirDeg).put("gustsKmh", fin(h.gustsKmh))
        .put("humidity", h.humidity).put("uv", fin(h.uv)).put("feelsLike", finOr(h.feelsLike, h.temp))
        .put("precipMm", fin(h.precipMm))

    private fun hourFromJson(o: JSONObject): Hour {
        val temp = o.optD("temp")
        return Hour(
            time = o.optL("time"),
            temp = temp,
            code = o.optI("code"),
            precipProb = o.optI("precipProb"),
            isDay = o.optB("isDay", true),
            windKmh = o.optD("windKmh"),
            windDirDeg = o.optI("windDirDeg"),
            gustsKmh = o.optD("gustsKmh"),
            humidity = o.optI("humidity"),
            uv = o.optD("uv"),
            feelsLike = o.optD("feelsLike", temp),
            precipMm = o.optD("precipMm"),
        )
    }

    private fun dayToJson(d: Day): JSONObject = JSONObject()
        .put("date", d.date).put("max", fin(d.max)).put("min", fin(d.min)).put("code", d.code)
        .put("precipProbMax", d.precipProbMax).put("uvMax", fin(d.uvMax))
        .put("sunrise", d.sunrise).put("sunset", d.sunset)
        .put("windMaxKmh", fin(d.windMaxKmh)).put("gustMaxKmh", fin(d.gustMaxKmh)).put("windDirDeg", d.windDirDeg)
        .put("precipSumMm", fin(d.precipSumMm)).put("daylightSec", fin(d.daylightSec))

    private fun dayFromJson(o: JSONObject): Day = Day(
        date = o.optL("date"),
        max = o.optD("max"),
        min = o.optD("min"),
        code = o.optI("code"),
        precipProbMax = o.optI("precipProbMax"),
        uvMax = o.optD("uvMax"),
        sunrise = o.optL("sunrise"),
        sunset = o.optL("sunset"),
        windMaxKmh = o.optD("windMaxKmh"),
        gustMaxKmh = o.optD("gustMaxKmh"),
        windDirDeg = o.optI("windDirDeg"),
        precipSumMm = o.optD("precipSumMm"),
        daylightSec = o.optD("daylightSec"),
    )

    private fun airToJson(a: Air): JSONObject = JSONObject()
        .put("aqi", a.aqi).put("pm25", fin(a.pm25)).put("pm10", fin(a.pm10))
        .put("o3", fin(a.o3)).put("no2", fin(a.no2))
        .put("hourly", JSONArray().apply { a.hourly.forEach { put(airHourToJson(it)) } })

    private fun airFromJson(o: JSONObject): Air = Air(
        aqi = o.optI("aqi"),
        pm25 = o.optD("pm25"),
        pm10 = o.optD("pm10"),
        o3 = o.optD("o3"),
        no2 = o.optD("no2"),
        hourly = objects(o.optJSONArray("hourly")).map { airHourFromJson(it) },
    )

    private fun airHourToJson(h: AirHour): JSONObject = JSONObject()
        .put("time", h.time).put("aqi", h.aqi).put("pm25", fin(h.pm25))

    private fun airHourFromJson(o: JSONObject): AirHour = AirHour(
        time = o.optL("time"),
        aqi = o.optI("aqi"),
        pm25 = o.optD("pm25"),
    )

    /** Como fin(), pero con un valor de reemplazo propio. */
    private fun finOr(v: Double, def: Double): Double = if (v.isNaN() || v.isInfinite()) fin(def) else v

    private fun quakeToJson(q: Quake): JSONObject = JSONObject()
        .put("id", q.id).put("time", q.time).put("magnitude", fin(q.magnitude)).put("place", q.place)
        .put("distanceKm", q.distanceKm).put("depthKm", fin(q.depthKm)).put("url", q.url)

    private fun quakeFromJson(o: JSONObject): Quake = Quake(
        id = o.optS("id"),
        time = o.optL("time"),
        magnitude = o.optD("magnitude"),
        place = o.optS("place"),
        distanceKm = o.optI("distanceKm"),
        depthKm = o.optD("depthKm"),
        url = o.optS("url"),
    )
}
