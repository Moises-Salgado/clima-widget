package cl.moises.climawidget.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Scene
import cl.moises.climawidget.core.SceneFactory
import cl.moises.climawidget.work.Refresh
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {

    private lateinit var vm: AppViewModel

    private val multiLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (::vm.isInitialized) vm.checkPermissions()
    }
    private val singleLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (::vm.isInitialized) vm.checkPermissions()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        vm = ViewModelProvider(this)[AppViewModel::class.java]
        Refresh.schedule(applicationContext)
        cl.moises.climawidget.widget.WidgetTicker.schedule(applicationContext)
        if (savedInstanceState == null) vm.refreshIfStale()

        val actions = UiActions(
            requestLocation = ::requestLocation,
            requestBackgroundLocation = ::requestBackgroundLocation,
            requestNotifications = ::requestNotifications,
            openAppSettings = ::openAppSettings,
        )
        setContent {
            ClimaTheme {
                ClimaApp(vm, actions)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        vm.markForeground(true)
    }

    override fun onResume() {
        super.onResume()
        // Por si el usuario dio permisos o activó el fondo desde los ajustes del sistema.
        vm.checkPermissions()
    }

    override fun onStop() {
        vm.markForeground(false)
        super.onStop()
    }

    /** Pide el permiso; si Android ya no muestra el diálogo (negado dos veces), abre los ajustes de la app. */
    private fun askOrSettings(perms: Array<String>, key: String, launch: () -> Unit) {
        val prefs = getSharedPreferences("ui_estado", MODE_PRIVATE)
        val asked = prefs.getBoolean(key, false)
        val rationale = perms.any { shouldShowRequestPermissionRationale(it) }
        if (asked && !rationale) {
            openAppSettings()
            Toast.makeText(this, R.string.ui_toast_permiso_ajustes, Toast.LENGTH_LONG).show()
        } else {
            prefs.edit().putBoolean(key, true).apply()
            launch()
        }
    }

    private fun requestLocation() {
        val perms = arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        askOrSettings(perms, "pidio_ubicacion") { multiLauncher.launch(perms) }
    }

    private fun requestBackgroundLocation() {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                // Android 11+: "Permitir todo el tiempo" solo se puede elegir en los ajustes.
                openAppSettings()
                Toast.makeText(this, R.string.ui_toast_permitir_siempre, Toast.LENGTH_LONG).show()
            }
            Build.VERSION.SDK_INT == Build.VERSION_CODES.Q ->
                singleLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            else -> vm.checkPermissions()
        }
    }

    private fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val perm = Manifest.permission.POST_NOTIFICATIONS
            askOrSettings(arrayOf(perm), "pidio_notificaciones") { singleLauncher.launch(perm) }
        } else {
            val intent = Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
            runCatching { startActivity(intent) }.onFailure { openAppSettings() }
        }
    }

    private fun openAppSettings() {
        val intent = Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent) }
    }
}

/** Hora actual que avanza cada minuto (reloj del widget, escena del cielo, "hace X min"). */
@Composable
fun rememberNow(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val t = System.currentTimeMillis()
            delay(60_000L - t % 60_000L + 50L)
            now = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
fun ClimaApp(vm: AppViewModel, actions: UiActions) {
    val now = rememberNow()
    val weather = vm.weather
    val scene: Scene = remember(weather, now) { SceneFactory.from(weather, now) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Detalle abierto a pantalla completa (null = ninguno).
    var detail by rememberSaveable { mutableStateOf<String?>(null) }
    // Al cambiar de pestaña el cielo se desliza un poco (parallax).
    val parallax by animateFloatAsState(
        targetValue = if (vm.settings.wallpaperParallax) tab / 3f else 0.5f,
        animationSpec = tween(700),
        label = "parallax",
    )
    // Con un detalle abierto, la pantalla de abajo se desvanece y queda solo el cielo.
    val baseAlpha by animateFloatAsState(
        targetValue = if (detail != null) 0f else 1f,
        animationSpec = tween(320),
        label = "base",
    )

    Box(Modifier.fillMaxSize()) {
        AnimatedSky(scene = scene, running = vm.foreground, parallax = parallax, modifier = Modifier.fillMaxSize())
        // Velo suave para que el texto blanco se lea bien sobre cualquier cielo.
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.10f), Color.Black.copy(alpha = 0.05f), Color.Black.copy(alpha = 0.32f)))),
        )
        Box(Modifier.fillMaxSize().graphicsLayer { alpha = baseAlpha }) {
            Scaffold(
                containerColor = Color.Transparent,
                contentColor = Color.White,
                bottomBar = { GlassNavBar(tab) { tab = it } },
            ) { padding: PaddingValues ->
                Crossfade(targetState = tab, label = "pestana") { t ->
                    when (t) {
                        0 -> HoyScreen(vm = vm, actions = actions, now = now, padding = padding, onGoTab = { tab = it }, onOpenDetail = { detail = it })
                        1 -> WidgetScreen(vm = vm, now = now, scene = scene, padding = padding)
                        2 -> LugaresScreen(vm = vm, actions = actions, padding = padding)
                        else -> AjustesScreen(vm = vm, actions = actions, padding = padding)
                    }
                }
            }
        }
        DetailHost(key = detail, vm = vm, now = now, onClose = { detail = null })
        // Franja oscura bajo la hora y la batería: siempre legibles.
        StatusBarScrim(Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun GlassNavBar(selected: Int, onSelect: (Int) -> Unit) {
    val labels = listOf(
        stringResource(R.string.ui_tab_hoy),
        stringResource(R.string.ui_tab_widget),
        stringResource(R.string.ui_tab_lugares),
        stringResource(R.string.ui_tab_ajustes),
    )
    NavigationBar(
        modifier = Modifier
            // Vidrio ahumado ~75–85 % opaco: lo que pasa por debajo no se mezcla con las pestañas.
            .background(Brush.verticalGradient(listOf(Color(0xFF22324F).copy(alpha = 0.76f), Color(0xFF121D33).copy(alpha = 0.86f))))
            .drawBehind {
                val sheen = size.height * 0.45f
                drawRect(
                    brush = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.10f), 1f to Color.Transparent, startY = 0f, endY = sheen),
                    size = Size(size.width, sheen),
                )
                drawLine(Color.White.copy(alpha = 0.34f), Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 1.dp.toPx())
            },
        containerColor = Color.Transparent,
        contentColor = Color.White,
        tonalElevation = 0.dp,
    ) {
        labels.forEachIndexed { i, label ->
            NavigationBarItem(
                selected = i == selected,
                onClick = { onSelect(i) },
                icon = { TabIcon(i) },
                label = {
                    AutoSizeText(
                        label,
                        style = LocalTextStyle.current,
                        textAlign = TextAlign.Center,
                        minScale = 0.7f,
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = OnAccent,
                    selectedTextColor = Color.White,
                    indicatorColor = Accent,
                    unselectedIconColor = TextSoft,
                    unselectedTextColor = TextSoft,
                ),
            )
        }
    }
}

@Composable
private fun TabIcon(index: Int) {
    when (index) {
        0 -> Icon(painterResource(R.drawable.ic_sol), contentDescription = null, modifier = Modifier.size(24.dp))
        1 -> Icon(Icons.Default.Edit, contentDescription = null)
        2 -> Icon(Icons.Default.Place, contentDescription = null)
        else -> Icon(Icons.Default.Settings, contentDescription = null)
    }
}
