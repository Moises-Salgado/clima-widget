package cl.moises.climawidget.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import cl.moises.climawidget.data.WeatherRepository
import cl.moises.climawidget.widget.WidgetUpdater
import kotlinx.coroutines.CancellationException

/** Descarga el clima, redibuja los widgets y revisa los avisos. */
class ClimaWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val ctx = applicationContext
        val weather = WeatherRepository.refresh(ctx)

        // Siempre se redibujan los widgets (aunque falle la red, así la hora y el caché siguen al día).
        try {
            WidgetUpdater.updateAll(ctx)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Un error del widget no debe impedir los avisos.
        }

        // Avisos con el clima recién descargado, o con el caché si todavía es reciente.
        val forAlerts = weather ?: WeatherRepository.cached(ctx)?.takeIf {
            System.currentTimeMillis() - it.fetchedAt < STALE_MS
        }
        if (forAlerts != null) {
            try {
                Alerts.check(ctx, forAlerts)
            } catch (e: Exception) {
                // Los avisos nunca deben tumbar el trabajo.
            }
        }

        return when {
            weather != null -> Result.success()
            runAttemptCount < MAX_RETRIES -> Result.retry()
            else -> Result.success()
        }
    }

    private companion object {
        const val STALE_MS = 2 * 3_600_000L
        const val MAX_RETRIES = 2
    }
}
