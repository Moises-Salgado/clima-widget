package cl.moises.climawidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews

class ClimaWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Widget.redibujar(ctx)
        Trabajo.programar(ctx)
        // Evita pedir el clima en bucle: como mucho una vez cada 10 minutos desde aquí.
        if (System.currentTimeMillis() - Clima.ultimoIntento(ctx) > 10 * 60_000L) Trabajo.ahora(ctx)
    }

    override fun onEnabled(ctx: Context) = Trabajo.programar(ctx)

    override fun onDisabled(ctx: Context) = Trabajo.cancelar(ctx)

    override fun onReceive(ctx: Context, intent: Intent) {
        super.onReceive(ctx, intent)
        if (intent.action == Widget.ACCION_ACTUALIZAR) Trabajo.ahora(ctx)
    }
}

object Widget {
    const val ACCION_ACTUALIZAR = "cl.moises.climawidget.ACTUALIZAR"

    fun redibujar(ctx: Context) {
        val mgr = AppWidgetManager.getInstance(ctx)
        val ids = mgr.getAppWidgetIds(ComponentName(ctx, ClimaWidgetProvider::class.java))
        if (ids.isNotEmpty()) mgr.updateAppWidget(ids, vista(ctx))
    }

    fun vista(ctx: Context): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_clima)
        val d = Clima.leer(ctx)
        val fase = d?.faseAhora() ?: faseSinDatos()

        // El cielo de fondo cambia con la hora y el clima.
        v.setInt(
            R.id.fondo, "setBackgroundResource", when (fase) {
                "crepusculo" -> R.drawable.fondo_crepusculo
                "noche" -> R.drawable.fondo_noche
                "gris" -> R.drawable.fondo_gris
                else -> R.drawable.fondo_dia
            }
        )
        // Capa en movimiento: estrellas que titilan en noches despejadas, nubes que pasan el resto del tiempo.
        val estrellas = fase == "noche" && (d?.codigo ?: 0) <= 1
        v.setViewVisibility(R.id.capa_estrellas, if (estrellas) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.capa_nubes, if (estrellas) View.GONE else View.VISIBLE)

        if (d == null) {
            v.setTextViewText(R.id.lugar, if (Clima.tienePermiso(ctx)) "Buscando tu comuna" else "Toca para activar la ubicación")
            v.setTextViewText(R.id.temp, "--°")
            v.setTextViewText(R.id.estado, "")
            v.setTextViewText(R.id.maxmin, "")
            v.setImageViewResource(R.id.icono, R.drawable.ic_parcial_dia)
        } else {
            v.setTextViewText(R.id.lugar, d.lugar)
            v.setTextViewText(R.id.temp, Clima.grados(d.temp))
            v.setTextViewText(R.id.estado, Clima.palabra(d.codigo))
            v.setTextViewText(R.id.maxmin, "Máx ${Clima.grados(d.max)} · Mín ${Clima.grados(d.min)}")
            v.setImageViewResource(R.id.icono, Clima.icono(d.codigo, d.esDiaAhora()))
            v.setContentDescription(R.id.icono, Clima.palabra(d.codigo))
        }

        val abrir = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        v.setOnClickPendingIntent(R.id.fondo, abrir)

        val actualizar = PendingIntent.getBroadcast(
            ctx, 1, Intent(ctx, ClimaWidgetProvider::class.java).setAction(ACCION_ACTUALIZAR),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        v.setOnClickPendingIntent(R.id.actualizar, actualizar)
        return v
    }

    private fun faseSinDatos(): String {
        val h = java.time.LocalTime.now().hour
        return if (h in 7..19) "dia" else "noche"
    }
}
