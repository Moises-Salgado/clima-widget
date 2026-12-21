package cl.moises.climawidget.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import cl.moises.climawidget.work.Refresh

/**
 * Lógica común de los tres widgets. Cada subclase solo dice qué tamaño es;
 * el contenido se adapta al tamaño real de cada id (ver [WidgetRenderer]).
 */
abstract class ClimaBaseProvider(private val kind: WidgetKind) : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        // Dibuja todos los widgets en segundo plano (goAsync) para no trabar el hilo principal.
        WidgetUpdater.updateAllAsync(this, context)
        Refresh.schedule(context)
        WidgetTicker.schedule(context)
        // Evita bucles: WorkManager vuelve a llamar a updateAll, que no dispara onUpdate, pero el sistema
        // puede mandar varios APPWIDGET_UPDATE seguidos (arranque, reinstalación, varios widgets).
        if (System.currentTimeMillis() - Refresh.lastAttempt(context) > DIEZ_MINUTOS) {
            Refresh.now(context)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle?,
    ) {
        // Cambió el tamaño de este id: se redibuja solo él con su nuevo tamaño.
        WidgetUpdater.updateOneAsync(this, context, kind, appWidgetId, newOptions)
    }

    override fun onEnabled(context: Context) {
        Refresh.schedule(context)
        WidgetTicker.schedule(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACCION_ACTUALIZAR) {
            Refresh.now(context)
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACCION_ACTUALIZAR = "cl.moises.climawidget.ACTUALIZAR"
        private const val DIEZ_MINUTOS = 10 * 60_000L
    }
}

/** Widget chico (2x2): hora, temperatura con ícono y comuna. */
class WidgetChicoProvider : ClimaBaseProvider(WidgetKind.CHICO)

/** Widget grande (4x4): todo, con próximas horas, 5 días y detalles. */
class WidgetGrandeProvider : ClimaBaseProvider(WidgetKind.GRANDE)
