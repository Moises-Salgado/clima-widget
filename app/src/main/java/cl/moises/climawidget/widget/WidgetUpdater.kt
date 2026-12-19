package cl.moises.climawidget.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.os.Looper
import android.util.Log
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.SettingsStore
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WidgetStyle
import cl.moises.climawidget.data.WeatherRepository
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Redibuja los widgets. Lo llaman los providers, el trabajador de datos (tras cada descarga)
 * y la app (al guardar ajustes). Cada id se dibuja por separado con su propio tamaño.
 */
object WidgetUpdater {
    private const val TAG = "ClimaWidget"

    /** Un solo hilo: las actualizaciones se encolan y nunca corren en paralelo. */
    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "clima-widget").apply { isDaemon = true }
    }

    /** Serializa los dibujos que llegan desde otros hilos (app, trabajador) para que uno viejo no pise a uno nuevo. */
    private val lock = Any()

    /** Redibuja todos los widgets de los tres tamaños. Desde el hilo principal, el trabajo pasa a segundo plano. */
    fun updateAll(ctx: Context) {
        val app = ctx.applicationContext
        if (Looper.myLooper() == Looper.getMainLooper()) {
            executor.execute { updateAllNow(app) }
        } else {
            updateAllNow(app)
        }
    }

    internal fun updateAllAsync(receiver: BroadcastReceiver, ctx: Context) {
        val app = ctx.applicationContext
        runAsync(receiver) { updateAllNow(app) }
    }

    internal fun updateOneAsync(receiver: BroadcastReceiver, ctx: Context, kind: WidgetKind, appWidgetId: Int, options: Bundle?) {
        val app = ctx.applicationContext
        runAsync(receiver) {
            val mgr = AppWidgetManager.getInstance(app) ?: return@runAsync
            val opts = options ?: mgr.getAppWidgetOptions(appWidgetId)
            synchronized(lock) {
                updateOne(app, mgr, kind, appWidgetId, opts, SettingsStore.load(app), cachedWeather(app))
            }
        }
    }

    private fun runAsync(receiver: BroadcastReceiver, block: () -> Unit) {
        val pending = receiver.goAsync()
        executor.execute {
            try {
                block()
            } catch (e: Exception) {
                Log.w(TAG, "Error al actualizar widgets", e)
            } finally {
                pending.finish()
            }
        }
    }

    private fun updateAllNow(ctx: Context) = synchronized(lock) { updateAllLocked(ctx) }

    private fun updateAllLocked(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx) ?: return
        val settings = SettingsStore.load(ctx)
        val weather = cachedWeather(ctx)
        for (kind in WidgetKind.values()) {
            val ids = try {
                mgr.getAppWidgetIds(ComponentName(ctx, kind.providerClass))
            } catch (e: Exception) {
                null
            } ?: continue
            for (id in ids) {
                updateOne(ctx, mgr, kind, id, mgr.getAppWidgetOptions(id), settings, weather)
            }
        }
    }

    private fun cachedWeather(ctx: Context): Weather? = try {
        WeatherRepository.cached(ctx)
    } catch (e: Exception) {
        Log.w(TAG, "No se pudo leer el clima guardado", e)
        null
    }

    /**
     * Dibuja un id. Si el sistema rechaza la actualización (p. ej. por memoria de bitmaps),
     * reintenta con un fondo más liviano y, como último recurso, sin fondo.
     */
    private fun updateOne(
        ctx: Context,
        mgr: AppWidgetManager,
        kind: WidgetKind,
        id: Int,
        options: Bundle?,
        settings: Settings,
        weather: Weather?,
    ) {
        val attempts = listOf(
            settings to 0.6f,
            settings to 0.25f,
            settings.copy(style = WidgetStyle.MINIMAL) to 0.25f,
        )
        for ((s, budget) in attempts) {
            try {
                mgr.updateAppWidget(id, WidgetRenderer.build(ctx, kind, id, options, s, weather, budget))
                return
            } catch (e: Exception) {
                Log.w(TAG, "No se pudo dibujar el widget $id (presupuesto $budget)", e)
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "Sin memoria al dibujar el widget $id", e)
            }
        }
    }
}
