package cl.moises.climawidget.ui

import android.app.Application
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Place
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.SettingsStore
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherBus
import cl.moises.climawidget.data.Permissions
import cl.moises.climawidget.data.WeatherRepository
import cl.moises.climawidget.wallpaper.WallpaperHelper
import cl.moises.climawidget.widget.WidgetUpdater
import cl.moises.climawidget.work.Refresh
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Acciones que necesitan la Activity (permisos y ajustes del sistema). */
class UiActions(
    val requestLocation: () -> Unit,
    val requestBackgroundLocation: () -> Unit,
    val requestNotifications: () -> Unit,
    val openAppSettings: () -> Unit,
)

/** Estado de la app: clima, ajustes, permisos y actualizaciones. */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx: Context get() = getApplication<Application>()
    private val main = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var weather by mutableStateOf<Weather?>(null)
        private set
    var settings by mutableStateOf(Settings())
        private set
    /** Actualización directa en curso (botón ↻ o deslizar). */
    var refreshing by mutableStateOf(false)
        private set
    /** Esperando el resultado del trabajador (tras cambiar de lugar). */
    var waiting by mutableStateOf(false)
        private set
    var lastFailed by mutableStateOf(false)
        private set
    var hasLocation by mutableStateOf(false)
        private set
    var hasBackground by mutableStateOf(false)
        private set
    var hasNotifications by mutableStateOf(false)
        private set
    var wallpaperActive by mutableStateOf(false)
        private set
    /** La app está visible: solo entonces corre la animación del cielo. */
    var foreground by mutableStateOf(true)
        private set

    val busy: Boolean get() = refreshing || waiting

    private var initialized = false
    private var waitJob: Job? = null
    private var widgetJob: Job? = null

    private val weatherListener: (Weather) -> Unit = { w -> onMain { onWeather(w) } }
    private val settingsListener: (Settings) -> Unit = { s -> onMain { settings = s } }

    init {
        settings = SettingsStore.load(ctx)
        weather = runCatching { WeatherRepository.cached(ctx) }.getOrNull()
        WeatherBus.addListener(weatherListener)
        SettingsStore.addListener(settingsListener)
        checkPermissions()
        initialized = true
    }

    private fun onMain(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) block() else main.post { block() }
    }

    private fun onWeather(w: Weather) {
        weather = w
        lastFailed = false
        if (waiting) {
            waiting = false
            waitJob?.cancel()
        }
    }

    fun markForeground(visible: Boolean) {
        foreground = visible
    }

    /** Revisa permisos y fondo animado (al volver de los ajustes del sistema, por ejemplo). */
    fun checkPermissions() {
        val hadLocation = hasLocation
        hasLocation = Permissions.hasLocation(ctx)
        hasBackground = Permissions.hasBackgroundLocation(ctx)
        hasNotifications = Permissions.hasNotifications(ctx)
        wallpaperActive = runCatching { WallpaperHelper.isActive(ctx) }.getOrDefault(false)
        if (initialized && !hadLocation && hasLocation) {
            Refresh.schedule(ctx)
            refresh(manual = false)
        }
    }

    /** Refresca si no hay caché o tiene más de 30 minutos. */
    fun refreshIfStale() {
        val w = weather
        if (w == null || System.currentTimeMillis() - w.fetchedAt > 30 * 60_000L) refresh(manual = false)
    }

    /** Actualización directa. Devuelve el trabajo, o null si ya había una en curso. */
    fun refresh(manual: Boolean = true): Job? {
        if (refreshing || waiting) return null
        refreshing = true
        return scope.launch {
            val w = try {
                withContext(Dispatchers.IO) { WeatherRepository.refresh(ctx) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            refreshing = false
            if (w != null) {
                onWeather(w)
                updateWidgets()
            } else {
                lastFailed = true
                if (manual) Toast.makeText(ctx, R.string.ui_toast_error_actualizar, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Pide al trabajador una actualización inmediata y espera su resultado por WeatherBus. */
    fun refreshInBackground() {
        Refresh.now(ctx)
        waiting = true
        waitJob?.cancel()
        waitJob = scope.launch {
            delay(45_000L)
            waiting = false
        }
    }

    /** Cambia los ajustes, los guarda al tiro y actualiza los widgets. */
    fun update(transform: (Settings) -> Settings) {
        val s = transform(settings)
        if (s == settings) return
        settings = s
        SettingsStore.save(ctx, s)
        updateWidgets()
    }

    private fun updateWidgets() {
        widgetJob?.cancel()
        widgetJob = scope.launch(Dispatchers.Default) {
            delay(120L)
            runCatching { WidgetUpdater.updateAll(ctx) }
        }
    }

    // ---- Lugares ----

    fun setUseGps(on: Boolean, actions: UiActions) {
        if (on) {
            update { it.copy(useGps = true) }
            if (!hasLocation) actions.requestLocation()
            refreshInBackground()
        } else {
            val s = settings
            val target = s.selected ?: s.favorites.firstOrNull()
            if (target == null) {
                Toast.makeText(ctx, R.string.ui_toast_agrega_favorita, Toast.LENGTH_LONG).show()
                return
            }
            update { it.copy(useGps = false, selected = target) }
            refreshInBackground()
        }
    }

    fun selectPlace(p: Place) {
        update { it.copy(useGps = false, selected = p) }
        refreshInBackground()
    }

    fun addFavorite(p: Place) {
        if (settings.favorites.any { Fmt.samePlace(it, p) }) {
            Toast.makeText(ctx, ctx.getString(R.string.ui_toast_ya_favorita, p.name), Toast.LENGTH_SHORT).show()
            return
        }
        update { it.copy(favorites = it.favorites + p) }
        Toast.makeText(ctx, ctx.getString(R.string.ui_toast_agregada, p.name), Toast.LENGTH_SHORT).show()
    }

    fun removeFavorite(p: Place) {
        val wasSelected = settings.selected?.let { Fmt.samePlace(it, p) } == true
        val wasFixed = wasSelected && !settings.useGps
        update { s ->
            val favs = s.favorites.filterNot { Fmt.samePlace(it, p) }
            if (wasSelected) s.copy(favorites = favs, selected = null, useGps = true) else s.copy(favorites = favs)
        }
        if (wasFixed) refreshInBackground()
    }

    override fun onCleared() {
        WeatherBus.removeListener(weatherListener)
        SettingsStore.removeListener(settingsListener)
        scope.cancel()
        super.onCleared()
    }
}
