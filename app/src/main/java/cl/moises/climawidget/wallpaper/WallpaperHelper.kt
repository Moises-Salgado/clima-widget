package cl.moises.climawidget.wallpaper

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

object WallpaperHelper {

    /** true si el fondo animado de esta app es el fondo de pantalla actual. */
    fun isActive(ctx: Context): Boolean = try {
        WallpaperManager.getInstance(ctx).wallpaperInfo?.packageName == ctx.packageName
    } catch (e: Exception) {
        false
    }

    /** Abre el selector del sistema directamente en este fondo animado (o la lista general si no se puede). */
    fun openPicker(ctx: Context) {
        val direct = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(
                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                ComponentName(ctx, ClimaWallpaperService::class.java),
            )
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(direct)
            return
        } catch (e: Exception) {
            // Algunos fabricantes no implementan la acción directa: se usa la lista de fondos animados.
        }
        try {
            ctx.startActivity(
                Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (e: Exception) {
            // Sin selector de fondos animados en este equipo: no hay nada más que abrir.
        }
    }
}
