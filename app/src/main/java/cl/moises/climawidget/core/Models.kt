package cl.moises.climawidget.core

/*
 * CONTRATO COMPARTIDO. Todos los módulos (datos, fondo animado, widget, app) usan estos tipos.
 * No cambiar nombres ni firmas sin avisar al orquestador.
 * Unidades: temperaturas en °C, viento en km/h, tiempos en milisegundos epoch (UTC).
 */

data class Place(
    val name: String,          // comuna, p. ej. "Hualpén"
    val admin: String,         // región o provincia, p. ej. "Biobío" ("" si no hay)
    val lat: Double,
    val lon: Double,
)

data class Current(
    val temp: Double,
    val feelsLike: Double,
    val humidity: Int,         // %
    val windKmh: Double,
    val windDirDeg: Int,
    val code: Int,             // código WMO de Open-Meteo
    val isDay: Boolean,
    val precipitationMm: Double,
    val uv: Double,            // índice UV actual (0 si no hay dato)
    // v2.1 — detalles (valores por defecto para cachés antiguos)
    val gustsKmh: Double = 0.0,
    val dewPoint: Double = 0.0,
    val pressureHpa: Double = 0.0,
    val cloudCover: Int = 0,           // %
    val visibilityKm: Double = -1.0,   // -1 si no hay dato
)

data class Hour(
    val time: Long,
    val temp: Double,
    val code: Int,
    val precipProb: Int,       // %
    val isDay: Boolean,
    // v2.1 — para los gráficos de detalle
    val windKmh: Double = 0.0,
    val windDirDeg: Int = 0,
    val gustsKmh: Double = 0.0,
    val humidity: Int = 0,
    val uv: Double = 0.0,
    val feelsLike: Double = temp,
    val precipMm: Double = 0.0,
)

data class Day(
    val date: Long,            // medianoche local de ese día, en epoch ms
    val max: Double,
    val min: Double,
    val code: Int,
    val precipProbMax: Int,    // %
    val uvMax: Double,
    val sunrise: Long,
    val sunset: Long,
    // v2.1
    val windMaxKmh: Double = 0.0,
    val gustMaxKmh: Double = 0.0,
    val windDirDeg: Int = 0,
    val precipSumMm: Double = 0.0,
    val daylightSec: Double = 0.0,
)

data class Air(
    val aqi: Int,              // índice europeo (0 bueno … 100+ muy malo)
    val pm25: Double,
    val pm10: Double,
    // v2.1
    val o3: Double = 0.0,      // µg/m³
    val no2: Double = 0.0,     // µg/m³
    val hourly: List<AirHour> = emptyList(),   // próximas 24 h
)

data class AirHour(
    val time: Long,
    val aqi: Int,
    val pm25: Double,
)

data class Quake(
    val id: String,
    val time: Long,
    val magnitude: Double,
    val place: String,         // texto de la fuente
    val distanceKm: Int,       // desde la ubicación del usuario
    val depthKm: Double,
    val url: String,
)

data class Weather(
    val place: Place,
    val fromGps: Boolean,      // true: comuna detectada por GPS; false: comuna favorita elegida
    val timezone: String,      // p. ej. "America/Santiago"
    val fetchedAt: Long,
    val current: Current,
    val hourly: List<Hour>,    // próximas 24-48 h, empezando en la hora actual
    val daily: List<Day>,      // 7 días, empezando hoy
    val air: Air?,
    val quakes: List<Quake>,   // últimos sismos cercanos, el más reciente primero
)
