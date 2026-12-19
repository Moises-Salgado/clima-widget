package cl.moises.climawidget.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import cl.moises.climawidget.data.WeatherRepository
import java.util.concurrent.TimeUnit

object Refresh {
    private const val PERIODIC_NAME = "clima_periodico"
    private const val NOW_NAME = "clima_ahora"
    private const val PERIOD_MIN = 30L

    private fun network(): Constraints =
        Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /**
     * Actualización periódica cada 30 min (única, KEEP) con red. Cada ejecución también revisa
     * los avisos, incluido el resumen matinal (ventana de 3 h desde la hora elegida).
     */
    fun schedule(ctx: Context) {
        val request = PeriodicWorkRequestBuilder<ClimaWorker>(PERIOD_MIN, TimeUnit.MINUTES)
            .setConstraints(network())
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Actualización inmediata única (REPLACE) en cuanto haya red. */
    fun now(ctx: Context) {
        WeatherRepository.markAttempt(ctx)
        val request = OneTimeWorkRequestBuilder<ClimaWorker>()
            .setConstraints(network())
            .build()
        WorkManager.getInstance(ctx.applicationContext)
            .enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    /** Epoch ms del último intento de actualización (Refresh.now o WeatherRepository.refresh); 0 si nunca. */
    fun lastAttempt(ctx: Context): Long = WeatherRepository.lastAttempt(ctx)
}
