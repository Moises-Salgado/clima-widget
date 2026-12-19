package cl.moises.climawidget.data

import android.annotation.SuppressLint
import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.os.Build
import androidx.annotation.RequiresApi
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Place
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.Weather
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

/** Lugar a consultar y si viene del GPS. */
internal data class Located(val place: Place, val fromGps: Boolean)

/** Decide dónde consultar el clima: GPS + comuna por Geocoder, comuna elegida o lo último conocido. */
internal object Locator {
    private const val PREFS = "dt_ubicacion"
    private const val KEY_LAT = "gps_lat"
    private const val KEY_LON = "gps_lon"
    private const val KEY_NAME = "gps_name"
    private const val KEY_ADMIN = "gps_admin"
    private const val GPS_TIMEOUT_MS = 25_000L
    private const val LAST_TIMEOUT_MS = 5_000L
    private const val GEOCODER_TIMEOUT_MS = 10_000L
    private const val SAME_PLACE_KM = 5.0
    private val LOCALE_CL = Locale("es", "CL")

    suspend fun resolve(ctx: Context, s: Settings, cache: Weather?): Located? {
        // Comuna fija elegida por el usuario.
        if (!s.useGps) s.selected?.let { return Located(it, false) }

        // GPS: posición actual → última conocida → últimas coordenadas guardadas.
        if (Permissions.hasLocation(ctx)) {
            val fix = currentFix(ctx)
            if (fix != null) {
                val place = describe(ctx, fix.latitude, fix.longitude)
                saveGps(ctx, place)
                return Located(place, true)
            }
            savedGps(ctx)?.let { return Located(it, true) }
        }

        // Sin GPS ni permiso: comuna elegida, caché o lo último que se supo.
        s.selected?.let { return Located(it, false) }
        cache?.let { return Located(it.place, it.fromGps) }
        savedGps(ctx)?.let { return Located(it, true) }
        s.favorites.firstOrNull()?.let { return Located(it, false) }
        return null
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentFix(ctx: Context): Location? {
        val client = LocationServices.getFusedLocationProviderClient(ctx)
        val cts = CancellationTokenSource()
        val current: Location? = try {
            withTimeoutOrNull(GPS_TIMEOUT_MS) {
                client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            cts.cancel()
        }
        if (current != null) return current
        return try {
            withTimeoutOrNull(LAST_TIMEOUT_MS) { client.lastLocation.await() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    /** Nombre de la comuna para unas coordenadas. Nunca falla: si no hay Geocoder usa lo guardado o "Mi ubicación". */
    private suspend fun describe(ctx: Context, lat: Double, lon: Double): Place {
        val address = try {
            reverseGeocode(ctx, lat, lon)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
        if (address != null) {
            val name = (address.locality ?: address.subLocality ?: address.subAdminArea)?.takeIf { it.isNotBlank() }
            if (name != null) return Place(name, address.adminArea ?: "", lat, lon)
        }

        val saved = savedGps(ctx)
        if (saved != null && Geo.distanceKm(lat, lon, saved.lat, saved.lon) <= SAME_PLACE_KM) {
            return saved.copy(lat = lat, lon = lon)
        }
        return Place(ctx.getString(R.string.dt_my_location), "", lat, lon)
    }

    private suspend fun reverseGeocode(ctx: Context, lat: Double, lon: Double): Address? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(ctx, LOCALE_CL)
        return withTimeoutOrNull(GEOCODER_TIMEOUT_MS) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                geocodeAsync(geocoder, lat, lon)
            } else {
                geocodeSync(geocoder, lat, lon)
            }
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun geocodeAsync(geocoder: Geocoder, lat: Double, lon: Double): Address? =
        suspendCancellableCoroutine { cont ->
            geocoder.getFromLocation(lat, lon, 1, object : Geocoder.GeocodeListener {
                override fun onGeocode(addresses: MutableList<Address>) {
                    if (cont.isActive) cont.resume(addresses.firstOrNull())
                }

                override fun onError(errorMessage: String?) {
                    if (cont.isActive) cont.resume(null)
                }
            })
        }

    @Suppress("DEPRECATION")
    private fun geocodeSync(geocoder: Geocoder, lat: Double, lon: Double): Address? =
        geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()

    private fun saveGps(ctx: Context, p: Place) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_LAT, p.lat.toString())
            .putString(KEY_LON, p.lon.toString())
            .putString(KEY_NAME, p.name)
            .putString(KEY_ADMIN, p.admin)
            .apply()
    }

    private fun savedGps(ctx: Context): Place? {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull() ?: return null
        val lon = prefs.getString(KEY_LON, null)?.toDoubleOrNull() ?: return null
        val name = prefs.getString(KEY_NAME, null)?.takeIf { it.isNotBlank() } ?: ctx.getString(R.string.dt_my_location)
        return Place(name, prefs.getString(KEY_ADMIN, null) ?: "", lat, lon)
    }
}
