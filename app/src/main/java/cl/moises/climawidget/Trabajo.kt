package cl.moises.climawidget

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** Busca la ubicación y el clima en segundo plano, y redibuja el widget. */
class ClimaWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        runCatching { Clima.actualizar(applicationContext) }
        Widget.redibujar(applicationContext)
        Result.success()
    }
}

object Trabajo {
    private val conRed = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Cada 30 minutos, aunque la app esté cerrada. */
    fun programar(ctx: Context) {
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
            "clima-periodico",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ClimaWorker>(30, TimeUnit.MINUTES).setConstraints(conRed).build()
        )
    }

    /** Ahora mismo (botón Actualizar, al poner el widget, al dar permisos). */
    fun ahora(ctx: Context) {
        Clima.marcarIntento(ctx)
        WorkManager.getInstance(ctx).enqueueUniqueWork(
            "clima-ahora",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ClimaWorker>().setConstraints(conRed).build()
        )
    }

    fun cancelar(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork("clima-periodico")
    }
}
