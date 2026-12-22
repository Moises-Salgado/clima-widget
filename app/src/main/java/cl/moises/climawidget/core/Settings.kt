package cl.moises.climawidget.core

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class WidgetStyle { GLASS, SOLID, MINIMAL }   // vidrio con cielo dinámico, color sólido, solo texto sobre leve sombra
enum class BgMode { DYNAMIC, CUSTOM, WALLPAPER }   // cielo según clima y hora, color elegido, o vidrio claro que deja ver el fondo animado
enum class FontStyle { LIGHT, REGULAR, BOLD, CONDENSED }

/** Todos los ajustes del usuario. Valores por defecto = la experiencia recomendada. */
data class Settings(
    // Aspecto del widget
    val style: WidgetStyle = WidgetStyle.GLASS,
    val bgMode: BgMode = BgMode.DYNAMIC,
    val customColor: Int = 0xFF1E6FD0.toInt(),
    val opacity: Float = 0.75f,        // 0.15 (casi invisible) … 1 (opaco)
    val cornerDp: Int = 24,
    val accent: Int = 0xFFFFD45C.toInt(),
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val font: FontStyle = FontStyle.LIGHT,
    val use24h: Boolean = true,
    val fahrenheit: Boolean = false,
    val showDate: Boolean = true,
    val showMaxMin: Boolean = true,
    val showForecast: Boolean = true,  // fila de próximas horas / días en los tamaños mediano y grande
    val showPlace: Boolean = true,
    val widgetAnimated: Boolean = true, // nubes, lluvia, nieve, sol y estrellas en movimiento dentro del widget
    // Lugar
    val useGps: Boolean = true,
    val selected: Place? = null,       // comuna favorita fija cuando useGps = false
    val favorites: List<Place> = emptyList(),
    // Avisos
    val alertRain: Boolean = true,
    val alertUv: Boolean = true,
    val alertFrost: Boolean = true,
    val morningSummary: Boolean = true,
    val morningHour: Int = 7,
    val alertQuakes: Boolean = true,
    val quakeMinMag: Double = 4.5,
    val quakeRadiusKm: Int = 300,
    // Fondo animado
    val wallpaperFps: Int = 30,        // 30 o 60
    val wallpaperParallax: Boolean = true,
    val wallpaperShowClock: Boolean = false,
)

object SettingsStore {
    private const val PREFS = "ajustes"
    private const val KEY = "json"
    private val listeners = mutableSetOf<(Settings) -> Unit>()

    fun load(ctx: Context): Settings {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return Settings()
        return runCatching { fromJson(JSONObject(raw)) }.getOrDefault(Settings())
    }

    /** Guarda y avisa a quien escuche (fondo animado, widget, app). */
    fun save(ctx: Context, s: Settings) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, toJson(s).toString()).apply()
        synchronized(listeners) { listeners.toList() }.forEach { it(s) }
    }

    fun addListener(l: (Settings) -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: (Settings) -> Unit) = synchronized(listeners) { listeners.remove(l) }

    fun placeToJson(p: Place) = JSONObject().put("name", p.name).put("admin", p.admin).put("lat", p.lat).put("lon", p.lon)
    fun placeFromJson(o: JSONObject) = Place(o.getString("name"), o.optString("admin", ""), o.getDouble("lat"), o.getDouble("lon"))

    private fun toJson(s: Settings) = JSONObject()
        .put("style", s.style.name).put("bgMode", s.bgMode.name).put("customColor", s.customColor)
        .put("opacity", s.opacity.toDouble()).put("cornerDp", s.cornerDp).put("accent", s.accent).put("textColor", s.textColor)
        .put("font", s.font.name).put("use24h", s.use24h).put("fahrenheit", s.fahrenheit)
        .put("showDate", s.showDate).put("showMaxMin", s.showMaxMin).put("showForecast", s.showForecast).put("showPlace", s.showPlace).put("widgetAnimated", s.widgetAnimated)
        .put("useGps", s.useGps).put("selected", s.selected?.let { placeToJson(it) } ?: JSONObject.NULL)
        .put("favorites", JSONArray().apply { s.favorites.forEach { put(placeToJson(it)) } })
        .put("alertRain", s.alertRain).put("alertUv", s.alertUv).put("alertFrost", s.alertFrost)
        .put("morningSummary", s.morningSummary).put("morningHour", s.morningHour)
        .put("alertQuakes", s.alertQuakes).put("quakeMinMag", s.quakeMinMag).put("quakeRadiusKm", s.quakeRadiusKm)
        .put("wallpaperFps", s.wallpaperFps).put("wallpaperParallax", s.wallpaperParallax).put("wallpaperShowClock", s.wallpaperShowClock)

    private fun fromJson(o: JSONObject): Settings {
        val d = Settings()
        fun <E : Enum<E>> enum(key: String, def: E, values: Array<E>) = values.firstOrNull { it.name == o.optString(key) } ?: def
        return Settings(
            style = enum("style", d.style, WidgetStyle.values()),
            bgMode = enum("bgMode", d.bgMode, BgMode.values()),
            customColor = o.optInt("customColor", d.customColor),
            opacity = o.optDouble("opacity", d.opacity.toDouble()).toFloat().coerceIn(0.15f, 1f),
            cornerDp = o.optInt("cornerDp", d.cornerDp).coerceIn(0, 40),
            accent = o.optInt("accent", d.accent),
            textColor = o.optInt("textColor", d.textColor),
            font = enum("font", d.font, FontStyle.values()),
            use24h = o.optBoolean("use24h", d.use24h),
            fahrenheit = o.optBoolean("fahrenheit", d.fahrenheit),
            showDate = o.optBoolean("showDate", d.showDate),
            showMaxMin = o.optBoolean("showMaxMin", d.showMaxMin),
            showForecast = o.optBoolean("showForecast", d.showForecast),
            showPlace = o.optBoolean("showPlace", d.showPlace),
            widgetAnimated = o.optBoolean("widgetAnimated", d.widgetAnimated),
            useGps = o.optBoolean("useGps", d.useGps),
            selected = o.optJSONObject("selected")?.let { runCatching { placeFromJson(it) }.getOrNull() },
            favorites = o.optJSONArray("favorites")?.let { a -> (0 until a.length()).mapNotNull { runCatching { placeFromJson(a.getJSONObject(it)) }.getOrNull() } } ?: emptyList(),
            alertRain = o.optBoolean("alertRain", d.alertRain),
            alertUv = o.optBoolean("alertUv", d.alertUv),
            alertFrost = o.optBoolean("alertFrost", d.alertFrost),
            morningSummary = o.optBoolean("morningSummary", d.morningSummary),
            morningHour = o.optInt("morningHour", d.morningHour).coerceIn(4, 11),
            alertQuakes = o.optBoolean("alertQuakes", d.alertQuakes),
            quakeMinMag = o.optDouble("quakeMinMag", d.quakeMinMag),
            quakeRadiusKm = o.optInt("quakeRadiusKm", d.quakeRadiusKm),
            wallpaperFps = if (o.optInt("wallpaperFps", d.wallpaperFps) >= 60) 60 else 30,
            wallpaperParallax = o.optBoolean("wallpaperParallax", d.wallpaperParallax),
            wallpaperShowClock = o.optBoolean("wallpaperShowClock", d.wallpaperShowClock),
        )
    }
}

/** Avisa en el mismo proceso cuando llega clima nuevo (lo publica el módulo de datos). */
object WeatherBus {
    private val listeners = mutableSetOf<(Weather) -> Unit>()
    fun addListener(l: (Weather) -> Unit) = synchronized(listeners) { listeners.add(l) }
    fun removeListener(l: (Weather) -> Unit) = synchronized(listeners) { listeners.remove(l) }
    fun publish(w: Weather) = synchronized(listeners) { listeners.toList() }.forEach { it(w) }
}
