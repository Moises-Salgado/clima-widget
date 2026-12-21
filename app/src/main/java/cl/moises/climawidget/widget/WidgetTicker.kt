package cl.moises.climawidget.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import cl.moises.climawidget.data.WeatherRepository
import cl.moises.climawidget.work.Refresh

/**
 * Repinta los widgets cada ~15 minutos aunque no haya descarga nueva.
 * El cielo del widget sale del pronóstico por hora guardado, así que al pasar la lluvia
 * (o al llegar la noche) el widget cambia aunque el teléfono haya frenado las descargas.
 * La alarma no despierta al teléfono: si está dormido, se dispara apenas se enciende la pantalla.
 */
object WidgetTicker {
    private const val INTERVALO = 15 * 60_000L
    private const val VIEJO = 35 * 60_000L
    private const val ACCION = "cl.moises.climawidget.REPINTAR"

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + INTERVALO,
            INTERVALO,
            pending(ctx),
        )
    }

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx.applicationContext,
        7101,
        Intent(ctx.applicationContext, RepintarReceiver::class.java).setAction(ACCION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Si la última descarga es vieja, pide una nueva (con freno para no repetir). */
    internal fun refreshIfStale(ctx: Context) {
        val got = runCatching { WeatherRepository.cached(ctx)?.fetchedAt }.getOrNull() ?: 0L
        val now = System.currentTimeMillis()
        if (now - got > VIEJO && now - Refresh.lastAttempt(ctx) > 10 * 60_000L) Refresh.now(ctx)
    }
}

class RepintarReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        WidgetUpdater.updateAllAsync(this, context)
        WidgetTicker.refreshIfStale(context)
    }
}
