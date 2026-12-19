package cl.moises.climawidget.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat

object Permissions {
    private fun granted(ctx: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

    /** Ubicación precisa o aproximada concedida. */
    fun hasLocation(ctx: Context): Boolean =
        granted(ctx, Manifest.permission.ACCESS_FINE_LOCATION) ||
            granted(ctx, Manifest.permission.ACCESS_COARSE_LOCATION)

    /** Ubicación "todo el tiempo" (para actualizar en segundo plano). true en Android < 10. */
    fun hasBackgroundLocation(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) true
        else granted(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    /** Permiso para mostrar notificaciones. true en Android < 13. */
    fun hasNotifications(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) true
        else granted(ctx, Manifest.permission.POST_NOTIFICATIONS)
}
