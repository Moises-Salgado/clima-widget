package cl.moises.climawidget.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context

/** Pide al launcher que ponga un widget en el inicio (Android 8+). */
object WidgetPinner {
    /** @param size "chico" | "mediano" | "grande". Devuelve false si el launcher no lo permite o el tamaño no existe. */
    fun pin(ctx: Context, size: String): Boolean {
        val kind = WidgetKind.fromSize(size) ?: return false
        val mgr = AppWidgetManager.getInstance(ctx) ?: return false
        return try {
            mgr.isRequestPinAppWidgetSupported &&
                mgr.requestPinAppWidget(ComponentName(ctx, kind.providerClass), null, null)
        } catch (e: Exception) {
            false
        }
    }
}
