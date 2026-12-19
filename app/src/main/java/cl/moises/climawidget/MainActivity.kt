package cl.moises.climawidget

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Date

/** Pantalla simple: dar permisos, actualizar y poner el widget en el inicio. */
class MainActivity : Activity() {

    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        findViewById<Button>(R.id.btn_permiso).setOnClickListener { pedirPermiso() }
        findViewById<Button>(R.id.btn_siempre).setOnClickListener { pedirSiempre() }
        findViewById<Button>(R.id.btn_actualizar).setOnClickListener {
            Trabajo.ahora(this)
            Toast.makeText(this, "Buscando tu comuna y el clima", Toast.LENGTH_SHORT).show()
            handler.postDelayed({ mostrar() }, 6000)
            handler.postDelayed({ mostrar() }, 20000)
        }
        findViewById<Button>(R.id.btn_widget).setOnClickListener { ponerWidget() }
        Trabajo.programar(this)
    }

    override fun onResume() {
        super.onResume()
        // Al volver de los ajustes (permiso "todo el tiempo") o con datos viejos, actualiza al tiro.
        val d = Clima.leer(this)
        val viejo = d == null || System.currentTimeMillis() - d.actualizado > 30 * 60_000L
        if (Clima.tienePermiso(this) && viejo && System.currentTimeMillis() - Clima.ultimoIntento(this) > 60_000L) {
            Trabajo.ahora(this)
            handler.postDelayed({ mostrar() }, 8000)
        }
        mostrar()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun mostrar() {
        val permiso = Clima.tienePermiso(this)
        val siempre = Clima.tienePermisoSiempre(this)
        findViewById<View>(R.id.btn_permiso).visibility = if (permiso) View.GONE else View.VISIBLE
        findViewById<View>(R.id.btn_siempre).visibility = if (permiso && !siempre) View.VISIBLE else View.GONE

        val d = Clima.leer(this)
        findViewById<TextView>(R.id.txt_lugar).text = d?.lugar ?: if (permiso) "Aún sin datos" else "Falta el permiso de ubicación"
        findViewById<TextView>(R.id.txt_clima).text =
            if (d == null) "" else "${Clima.grados(d.temp)} · ${Clima.palabra(d.codigo)} · Máx ${Clima.grados(d.max)} · Mín ${Clima.grados(d.min)}"
        findViewById<TextView>(R.id.txt_hora).text =
            if (d == null) "" else "Actualizado: " + DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(d.actualizado))
        findViewById<TextView>(R.id.txt_estado).text = when {
            !permiso -> "Toca «Permitir ubicación» para que el widget sepa en qué comuna estás."
            !siempre -> "Para que el widget siga tu comuna con la app cerrada, elige «Permitir todo el tiempo»."
            else -> "Todo listo: el widget se actualiza solo cada 30 minutos con tu ubicación."
        }
        Widget.redibujar(this)
    }

    private fun pedirPermiso() {
        requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION), 1)
    }

    private fun pedirSiempre() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11 o más nuevo: el permiso "todo el tiempo" se elige en los ajustes de la app.
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
            Toast.makeText(this, "Permisos → Ubicación → Permitir todo el tiempo", Toast.LENGTH_LONG).show()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_BACKGROUND_LOCATION), 2)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (Clima.tienePermiso(this)) Trabajo.ahora(this)
        mostrar()
        handler.postDelayed({ mostrar() }, 8000)
    }

    private fun ponerWidget() {
        val mgr = AppWidgetManager.getInstance(this)
        if (mgr.isRequestPinAppWidgetSupported) {
            mgr.requestPinAppWidget(ComponentName(this, ClimaWidgetProvider::class.java), null, null)
        } else {
            Toast.makeText(this, "Mantén presionada la pantalla de inicio → Widgets → Clima", Toast.LENGTH_LONG).show()
        }
    }
}
