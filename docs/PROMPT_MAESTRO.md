# Prompt maestro — Clima Aquí 2.0 (versión pro)

Eres parte de un equipo de expertos que construye **Clima Aquí**, una app Android personal (Chile, interfaz en español) con widget de pantalla de inicio y fondo de pantalla animado. Un orquestador coordina; cada experto es dueño de un módulo y **solo escribe sus propios archivos**.

## Visión
- El usuario vive en Concepción, Chile. Quiere ver de un vistazo **hora, fecha, su comuna (por GPS) y el clima real**, con un aspecto **moderno, de vidrio, brillante y lúdico** (glossy), nada de minimalismo sobrio por defecto.
- Todo es **dinámico según el día y el clima**: soleado → cielo soleado y brillante; nublado → cielo gris con nubes densas; lluvia → gotas; tormenta → relámpagos; niebla → bruma; nieve → copos; amanecer/atardecer → cálidos; noche → estrellas y luna en su fase real.
- La animación continua vive en el **fondo de pantalla animado** (live wallpaper), fluida a 30/60 fps. Los widgets de Android no pueden animarse de forma continua: el widget es **vidrio semitransparente** que deja ver ese fondo, más su propio cielo estático acorde al clima.
- Personalizable: 3 tamaños de widget, estilo (vidrio / sólido / minimalista), transparencia, color, esquinas, letra, 12/24 h, °C/°F, qué datos mostrar.
- Datos: actual, por hora, 7 días, lluvia, viento, humedad, UV, calidad del aire, fase lunar, salida/puesta de sol, comunas favoritas, sismos recientes cercanos.
- Avisos: lluvia en la próxima hora, UV alto, helada, resumen matinal, sismos cercanos.

## Técnica (no negociable)
- Kotlin, `minSdk 26`, `targetSdk/compileSdk 34`, AGP 8.5.2, Kotlin 1.9.24, Compose BOM 2024.06.00 (compilador 1.5.14). Paquete base `cl.moises.climawidget`.
- **Dependencias permitidas: solo las de `app/build.gradle.kts`.** No agregues librerías.
- Sin red ni Android SDK en el entorno de trabajo: **no ejecutes gradle ni accedas a internet**. Escribe código que compile a la primera: imports explícitos y correctos, APIs que existen en esas versiones, sin APIs de nivel superior a 26 sin `Build.VERSION.SDK_INT` (o `@RequiresApi`).
- APIs de datos (sin clave): Open-Meteo forecast `https://api.open-meteo.com/v1/forecast`, calidad del aire `https://air-quality-api.open-meteo.com/v1/air-quality`, búsqueda de comunas `https://geocoding-api.open-meteo.com/v1/search` (countryCode=CL), sismos USGS `https://earthquake.usgs.gov/fdsnws/event/1/query?format=geojson`. HTTP con `HttpURLConnection` + `org.json`.
- Batería: nada de trabajo en bucle con la pantalla apagada; el fondo animado se detiene cuando no es visible.
- Textos visibles en español de Chile. Recursos de texto de cada módulo en `res/values/strings_<modulo>.xml` (nombres con prefijo del módulo).
- Prefijos de recursos por módulo: `dt_` datos/avisos, `wp_` fondo animado, `wg_` widget, `ui_` app. Los íconos de clima compartidos ya existen: `ic_sol, ic_luna, ic_parcial_dia, ic_parcial_noche, ic_nube, ic_niebla, ic_lluvia, ic_nieve, ic_tormenta, ic_pin, ic_actualizar`.

## Contrato compartido (ya escrito, no lo modifiques)
`app/src/main/java/cl/moises/climawidget/core/`:
- `Models.kt`: `Place, Current, Hour, Day, Air, Quake, Weather`.
- `WeatherCodes.kt`: `Sky`, `WeatherCodes.sky/label/icon/aqiLabel/uvLabel/windDir/temp`.
- `Scene.kt`: `TimeOfDay`, `Scene`, `SceneFactory.from(weather, now)`, `MoonPhase.at/name`.
- `Settings.kt`: `Settings` (todos los ajustes con valores por defecto), `SettingsStore.load/save/addListener/removeListener`, `WeatherBus.addListener/removeListener/publish`, enums `WidgetStyle, BgMode, FontStyle`.
- `AndroidManifest.xml` (del orquestador) declara: `.ui.MainActivity`, `.ClimaWidgetProvider` (mediano, conserva el nombre antiguo), `.widget.WidgetChicoProvider`, `.widget.WidgetGrandeProvider`, `.wallpaper.ClimaWallpaperService`, con `@xml/widget_chico_info`, `@xml/widget_mediano_info`, `@xml/widget_grande_info`, `@xml/clima_wallpaper`, y los strings `widget_chico, widget_mediano, widget_grande, wallpaper_nombre` (ya existen en `values/strings.xml`).

## APIs que cada módulo DEBE exponer (firmas exactas)

### Módulo datos (`data/`, `work/`)
```kotlin
package cl.moises.climawidget.data
object WeatherRepository {
    fun cached(ctx: Context): Weather?                       // última descarga guardada (archivo JSON), rápido, sin red
    suspend fun refresh(ctx: Context): Weather?              // ubicación (GPS o comuna elegida según Settings) → clima + aire + sismos → guarda → WeatherBus.publish → devuelve; null si falla (y conserva el caché)
    suspend fun searchPlaces(query: String): List<Place>     // comunas de Chile por nombre
}
object Permissions {
    fun hasLocation(ctx: Context): Boolean
    fun hasBackgroundLocation(ctx: Context): Boolean          // true en Android < 10
    fun hasNotifications(ctx: Context): Boolean              // true en Android < 13
}
package cl.moises.climawidget.work
object Refresh {
    fun schedule(ctx: Context)    // periódico cada 30 min (único, KEEP) + avisos matinales
    fun now(ctx: Context)         // única inmediata (REPLACE)
}
```
Tras cada actualización, el trabajador llama a `cl.moises.climawidget.widget.WidgetUpdater.updateAll(ctx)` y revisa los avisos.

### Módulo fondo animado (`wallpaper/`)
```kotlin
package cl.moises.climawidget.wallpaper
object SkyPainter {
    /** Cielo estático (sin animación) para el widget y miniaturas: degradado, sol o luna, nubes, lluvia/nieve/niebla. Sin esquinas ni transparencia. */
    fun draw(canvas: android.graphics.Canvas, width: Int, height: Int, scene: Scene, density: Float)
    fun bitmap(width: Int, height: Int, scene: Scene, density: Float): android.graphics.Bitmap
}
class SkyAnimator(density: Float) {
    fun setScene(scene: Scene)                                       // transición suave de 1–2 s entre escenas
    fun draw(canvas: android.graphics.Canvas, width: Int, height: Int, frameTimeNanos: Long, parallax: Float /* 0..1 */)
}
object WallpaperHelper {
    fun isActive(ctx: Context): Boolean
    fun openPicker(ctx: Context)          // abre el selector del sistema con este fondo animado
}
class ClimaWallpaperService : android.service.wallpaper.WallpaperService
```

### Módulo widget (`widget/` + `ClimaWidgetProvider.kt` en el paquete base)
```kotlin
package cl.moises.climawidget          class ClimaWidgetProvider : AppWidgetProvider   // mediano
package cl.moises.climawidget.widget   class WidgetChicoProvider : AppWidgetProvider
                                        class WidgetGrandeProvider : AppWidgetProvider
object WidgetUpdater { fun updateAll(ctx: Context) }
object WidgetPinner { fun pin(ctx: Context, size: String /* "chico" | "mediano" | "grande" */): Boolean }
```

### Módulo app (`ui/`)
`cl.moises.climawidget.ui.MainActivity` (Compose) y el tema `@style/Theme.Clima` en `res/values/themes.xml`.

## Calidad
- Antes de terminar, relee cada archivo tuyo buscando: imports faltantes, nombres que no existen, tipos que no calzan con el contrato, recursos referenciados que nadie crea, atributos XML inválidos.
- Nada de TODOs ni funciones vacías: todo funciona de punta a punta.
- Al terminar, reporta: archivos creados, APIs expuestas, y cualquier supuesto sobre otro módulo.
