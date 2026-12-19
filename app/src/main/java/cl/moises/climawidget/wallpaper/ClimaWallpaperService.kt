package cl.moises.climawidget.wallpaper

import android.graphics.Canvas
import android.os.Handler
import android.os.Looper
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import cl.moises.climawidget.core.SceneFactory
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.SettingsStore
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WeatherBus
import cl.moises.climawidget.data.WeatherRepository
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Fondo de pantalla animado "Cielo de Clima Aquí".
 * Dibuja con Choreographer (sincronizado con la pantalla) solo mientras es visible;
 * con la pantalla apagada o tapado por una app no hace ningún trabajo.
 */
class ClimaWallpaperService : WallpaperService() {

    override fun onCreateEngine(): Engine = SkyEngine()

    private inner class SkyEngine : Engine(), Choreographer.FrameCallback {

        private val handler = Handler(Looper.getMainLooper())
        private val appContext = this@ClimaWallpaperService.applicationContext
        private lateinit var animator: SkyAnimator
        private lateinit var clock: ClockOverlay
        private var executor: ExecutorService? = null

        private var settings = Settings()
        private var weather: Weather? = null

        private var surfaceW = 0
        private var surfaceH = 0
        private var shown = false
        private var running = false
        private var destroyed = false
        private var useHardware = true
        private var lastDrawNanos = 0L
        private var rawOffset = 0.5f
        private var parallax = 0.5f

        private val weatherListener: (Weather) -> Unit = { w ->
            handler.post { if (!destroyed) applyWeather(w) }
        }

        private val settingsListener: (Settings) -> Unit = { s ->
            handler.post { if (!destroyed) applySettings(s) }
        }

        /** Recalcula la escena cada minuto (amanecer, atardecer, avance del sol) mientras se ve. */
        private val periodic = object : Runnable {
            override fun run() {
                if (destroyed || !shown) return
                reloadScene()
                handler.postDelayed(this, REFRESH_MS)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder?) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(false)   // tocar (o tocar dos veces) no hace nada especial
            val density = this@ClimaWallpaperService.resources.displayMetrics.density
            animator = SkyAnimator(density)
            clock = ClockOverlay(density)
            executor = Executors.newSingleThreadExecutor()
            settings = SettingsStore.load(appContext)
            WeatherBus.addListener(weatherListener)
            SettingsStore.addListener(settingsListener)
            reloadScene()
        }

        override fun onDestroy() {
            destroyed = true
            stopFrames()
            handler.removeCallbacksAndMessages(null)
            WeatherBus.removeListener(weatherListener)
            SettingsStore.removeListener(settingsListener)
            executor?.shutdownNow()
            executor = null
            super.onDestroy()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            shown = visible
            handler.removeCallbacks(periodic)
            if (visible) {
                reloadScene()
                handler.postDelayed(periodic, REFRESH_MS)
                startFrames()
            } else {
                stopFrames()
            }
        }

        override fun onSurfaceChanged(holder: SurfaceHolder?, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            surfaceW = width
            surfaceH = height
            drawFrame(System.nanoTime())
            startFrames()
        }

        override fun onSurfaceRedrawNeeded(holder: SurfaceHolder?) {
            super.onSurfaceRedrawNeeded(holder)
            drawFrame(System.nanoTime())
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder?) {
            stopFrames()
            surfaceW = 0
            surfaceH = 0
            super.onSurfaceDestroyed(holder)
        }

        override fun onOffsetsChanged(
            xOffset: Float,
            yOffset: Float,
            xOffsetStep: Float,
            yOffsetStep: Float,
            xPixelOffset: Int,
            yPixelOffset: Int,
        ) {
            rawOffset = xOffset
            parallax = if (settings.wallpaperParallax) xOffset.coerceIn(0f, 1f) else 0.5f
        }

        // ------------------------------------------------------------------
        // Cuadros
        // ------------------------------------------------------------------

        private fun startFrames() {
            if (running || destroyed || !shown || surfaceW <= 0 || surfaceH <= 0) return
            running = true
            lastDrawNanos = 0L
            Choreographer.getInstance().postFrameCallback(this)
        }

        private fun stopFrames() {
            if (!running) return
            running = false
            Choreographer.getInstance().removeFrameCallback(this)
        }

        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            Choreographer.getInstance().postFrameCallback(this)
            // 30 fps → se dibuja cada 2 vsync a 60 Hz; se mide por tiempo para pantallas de 90/120 Hz.
            val interval = 1_000_000_000L / (if (settings.wallpaperFps >= 60) 60 else 30)
            if (lastDrawNanos != 0L && frameTimeNanos - lastDrawNanos < interval * 8 / 10) return
            lastDrawNanos = frameTimeNanos
            drawFrame(frameTimeNanos)
        }

        private fun drawFrame(frameTimeNanos: Long) {
            if (destroyed || surfaceW <= 0 || surfaceH <= 0) return
            val holder = surfaceHolder ?: return
            if (holder.surface?.isValid != true) return
            var canvas: Canvas? = null
            try {
                canvas = lockCanvas(holder)
                if (canvas != null) {
                    animator.draw(canvas, surfaceW, surfaceH, frameTimeNanos, parallax)
                    if (settings.wallpaperShowClock) clock.draw(canvas, surfaceW, surfaceH, settings, weather)
                }
            } catch (e: Exception) {
                // Superficie destruida entre medio: se ignora este cuadro.
            } finally {
                if (canvas != null) {
                    try {
                        holder.unlockCanvasAndPost(canvas)
                    } catch (e: Exception) {
                        // La superficie ya no es válida.
                    }
                }
            }
        }

        private fun lockCanvas(holder: SurfaceHolder): Canvas? {
            if (useHardware) {
                try {
                    return holder.lockHardwareCanvas()
                } catch (e: Exception) {
                    useHardware = false   // equipo sin lienzo acelerado para fondos: se usa el de software
                }
            }
            return holder.lockCanvas()
        }

        // ------------------------------------------------------------------
        // Datos
        // ------------------------------------------------------------------

        private fun reloadScene() {
            // Escena inmediata con lo que ya se conoce (la hora avanza aunque no haya clima nuevo).
            animator.setScene(SceneFactory.from(weather))
            val ex = executor ?: return
            try {
                ex.execute {
                    val cached = try { WeatherRepository.cached(appContext) } catch (e: Exception) { null }
                    handler.post {
                        if (!destroyed && cached != null) applyWeather(cached)
                    }
                }
            } catch (e: Exception) {
                // Ejecutor cerrado (motor destruido).
            }
        }

        private fun applyWeather(w: Weather) {
            weather = w
            animator.setScene(SceneFactory.from(w))
            clock.invalidate()
        }

        private fun applySettings(s: Settings) {
            settings = s
            parallax = if (s.wallpaperParallax) rawOffset.coerceIn(0f, 1f) else 0.5f
            lastDrawNanos = 0L
            clock.invalidate()
            if (!running && shown) drawFrame(System.nanoTime())
        }
    }

    private companion object {
        const val REFRESH_MS = 60_000L
    }
}
