package cl.moises.climawidget.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cl.moises.climawidget.R
import cl.moises.climawidget.wallpaper.WallpaperHelper
import kotlin.math.roundToInt

@Composable
fun AjustesScreen(vm: AppViewModel, actions: UiActions, padding: PaddingValues) {
    val ctx = LocalContext.current
    val s = vm.settings
    var showBgDialog by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .fadeUnderStatusBar()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            stringResource(R.string.ui_ajustes_titulo),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            modifier = Modifier.padding(top = 8.dp),
        )

        // ---- Avisos ----
        GlassCard {
            SectionTitle(stringResource(R.string.ui_avisos), Icons.Default.Notifications)
            if (!vm.hasNotifications) {
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = WarnAmber, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ui_avisos_sin_permiso), style = MaterialTheme.typography.bodyMedium, color = TextSoft)
                }
                Spacer(Modifier.height(8.dp))
                GlossButton(stringResource(R.string.ui_permitir_notificaciones), actions.requestNotifications, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(4.dp))
            SettingSwitch(
                stringResource(R.string.ui_aviso_lluvia), s.alertRain, { v -> vm.update { it.copy(alertRain = v) } },
                subtitle = stringResource(R.string.ui_aviso_lluvia_sub),
            )
            SettingSwitch(
                stringResource(R.string.ui_aviso_uv), s.alertUv, { v -> vm.update { it.copy(alertUv = v) } },
                subtitle = stringResource(R.string.ui_aviso_uv_sub),
            )
            SettingSwitch(
                stringResource(R.string.ui_aviso_helada), s.alertFrost, { v -> vm.update { it.copy(alertFrost = v) } },
                subtitle = stringResource(R.string.ui_aviso_helada_sub),
            )
            ThinDivider(Modifier.padding(vertical = 6.dp))
            SettingSwitch(
                stringResource(R.string.ui_aviso_matinal), s.morningSummary, { v -> vm.update { it.copy(morningSummary = v) } },
                subtitle = stringResource(R.string.ui_aviso_matinal_sub),
            )
            LabeledSlider(
                title = stringResource(R.string.ui_hora_resumen),
                value = s.morningHour.coerceIn(5, 10).toFloat(),
                range = 5f..10f,
                steps = 4,
                label = { ctx.getString(R.string.ui_hora_formato, it.roundToInt()) },
                onCommit = { v -> vm.update { it.copy(morningHour = v.roundToInt().coerceIn(5, 10)) } },
                enabled = s.morningSummary,
            )
            ThinDivider(Modifier.padding(vertical = 6.dp))
            SettingSwitch(
                stringResource(R.string.ui_aviso_sismos), s.alertQuakes, { v -> vm.update { it.copy(alertQuakes = v) } },
                subtitle = stringResource(R.string.ui_aviso_sismos_sub),
            )
            LabeledSlider(
                title = stringResource(R.string.ui_magnitud_minima),
                value = s.quakeMinMag.toFloat().coerceIn(3.5f, 6f),
                range = 3.5f..6f,
                steps = 24,
                label = { ctx.getString(R.string.ui_magnitud_formato, Fmt.decimal(it.toDouble())) },
                onCommit = { v -> vm.update { it.copy(quakeMinMag = (v * 10f).roundToInt() / 10.0) } },
                enabled = s.alertQuakes,
            )
            LabeledSlider(
                title = stringResource(R.string.ui_radio),
                value = s.quakeRadiusKm.toFloat().coerceIn(100f, 1000f),
                range = 100f..1000f,
                steps = 17,
                label = { ctx.getString(R.string.ui_km_formato, ((it / 50f).roundToInt() * 50)) },
                onCommit = { v -> vm.update { it.copy(quakeRadiusKm = ((v / 50f).roundToInt() * 50).coerceIn(100, 1000)) } },
                enabled = s.alertQuakes,
            )
        }

        // ---- Fondo animado ----
        GlassCard {
            SectionTitle(stringResource(R.string.ui_fondo_animado), Icons.Default.Home)
            Spacer(Modifier.height(10.dp))
            StatusLine(
                ok = vm.wallpaperActive,
                text = stringResource(if (vm.wallpaperActive) R.string.ui_fondo_activo else R.string.ui_fondo_inactivo),
            )
            Spacer(Modifier.height(12.dp))
            GlossButton(
                text = stringResource(R.string.ui_usar_fondo),
                onClick = {
                    runCatching { WallpaperHelper.openPicker(ctx) }
                        .onFailure { Toast.makeText(ctx, R.string.ui_toast_fondo_error, Toast.LENGTH_LONG).show() }
                },
                modifier = Modifier.fillMaxWidth(),
                icon = Icons.Default.Home,
            )
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.ui_fluidez), style = MaterialTheme.typography.bodyLarge, color = Color.White)
            Spacer(Modifier.height(8.dp))
            ChipRow(
                listOf(stringResource(R.string.ui_fps_30), stringResource(R.string.ui_fps_60)),
                selected = if (s.wallpaperFps >= 60) 1 else 0,
                onSelect = { i -> vm.update { it.copy(wallpaperFps = if (i == 1) 60 else 30) } },
            )
            Spacer(Modifier.height(6.dp))
            SettingSwitch(
                stringResource(R.string.ui_parallax), s.wallpaperParallax, { v -> vm.update { it.copy(wallpaperParallax = v) } },
                subtitle = stringResource(R.string.ui_parallax_sub),
            )
            SettingSwitch(
                stringResource(R.string.ui_reloj_fondo), s.wallpaperShowClock, { v -> vm.update { it.copy(wallpaperShowClock = v) } },
            )
        }

        // ---- Batería: sin esto, marcas como Honor/Huawei/Xiaomi frenan el widget ----
        BatteryCard()

        // ---- Permisos ----
        GlassCard {
            SectionTitle(stringResource(R.string.ui_permisos), Icons.Default.Lock)
            Spacer(Modifier.height(6.dp))
            PermissionRow(
                title = stringResource(R.string.ui_perm_ubicacion),
                desc = stringResource(R.string.ui_perm_ubicacion_sub),
                granted = vm.hasLocation,
                onClick = actions.requestLocation,
            )
            ThinDivider()
            PermissionRow(
                title = stringResource(R.string.ui_perm_siempre),
                desc = stringResource(R.string.ui_perm_siempre_sub),
                granted = vm.hasBackground,
                enabled = vm.hasLocation,
                onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) showBgDialog = true else actions.requestBackgroundLocation()
                },
            )
            ThinDivider()
            PermissionRow(
                title = stringResource(R.string.ui_perm_notificaciones),
                desc = stringResource(R.string.ui_perm_notificaciones_sub),
                granted = vm.hasNotifications,
                onClick = actions.requestNotifications,
            )
            Spacer(Modifier.height(8.dp))
            GlossButton(
                text = stringResource(R.string.ui_abrir_ajustes_app),
                onClick = actions.openAppSettings,
                modifier = Modifier.fillMaxWidth(),
                primary = false,
            )
        }

        // ---- Acerca de ----
        val version = remember { appVersion(ctx) }
        GlassCard {
            SectionTitle(stringResource(R.string.ui_acerca), Icons.Default.Info)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge, color = Color.White)
            Text(stringResource(R.string.ui_version, version), style = MaterialTheme.typography.bodyMedium, color = TextSoft)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.ui_acerca_texto), style = MaterialTheme.typography.bodySmall, color = TextFaint)
        }
        // Aire extra al final: el último elemento nunca queda bajo la barra inferior.
        Spacer(Modifier.height(16.dp))
    }

    if (showBgDialog) {
        AlertDialog(
            onDismissRequest = { showBgDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    showBgDialog = false
                    actions.requestBackgroundLocation()
                }) { Text(stringResource(R.string.ui_abrir_ajustes), color = Accent) }
            },
            dismissButton = {
                TextButton(onClick = { showBgDialog = false }) { Text(stringResource(R.string.ui_ahora_no), color = TextSoft) }
            },
            title = { Text(stringResource(R.string.ui_dialogo_siempre_titulo)) },
            text = { Text(stringResource(R.string.ui_dialogo_siempre_texto)) },
            containerColor = DialogBg,
            titleContentColor = Color.White,
            textContentColor = TextSoft,
        )
    }
}

@Composable
private fun StatusLine(ok: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (ok) Icons.Default.CheckCircle else Icons.Default.Warning,
            contentDescription = null,
            tint = if (ok) GoodGreen else WarnAmber,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = Color.White)
    }
}

@Composable
private fun PermissionRow(title: String, desc: String, granted: Boolean, onClick: () -> Unit, enabled: Boolean = true) {
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (granted) Icons.Default.CheckCircle else Icons.Default.Warning,
                contentDescription = null,
                tint = if (granted) GoodGreen else WarnAmber,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = TextFaint)
            }
        }
        if (!granted) {
            Spacer(Modifier.height(8.dp))
            GlossButton(
                text = stringResource(if (enabled) R.string.ui_permitir else R.string.ui_primero_ubicacion),
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                enabled = enabled,
            )
        } else {
            Text(
                stringResource(R.string.ui_concedido),
                style = MaterialTheme.typography.labelMedium,
                color = GoodGreen,
                modifier = Modifier.padding(start = 32.dp, top = 2.dp),
            )
        }
    }
}

private fun appVersion(ctx: Context): String = runCatching {
    val pm = ctx.packageManager
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        pm.getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
    } else {
        @Suppress("DEPRECATION")
        pm.getPackageInfo(ctx.packageName, 0)
    }
    info.versionName ?: "?"
}.getOrDefault("?")


private fun batteryFree(ctx: Context): Boolean =
    (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(ctx.packageName) ?: true

private fun launch(ctx: Context, vararg intents: Intent) {
    for (i in intents) {
        if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}

/** Estado del ahorro de batería y botones para liberar la app. Se revisa de nuevo al volver a la pantalla. */
@Composable
private fun BatteryCard() {
    val ctx = LocalContext.current
    var free by remember { mutableStateOf(batteryFree(ctx)) }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) free = batteryFree(ctx) }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    GlassCard {
        SectionTitle(stringResource(R.string.ui_bateria_titulo), Icons.Default.Home)
        Spacer(Modifier.height(8.dp))
        StatusLine(free, stringResource(if (free) R.string.ui_bateria_ok else R.string.ui_bateria_falta))
        if (!free) {
            Spacer(Modifier.height(10.dp))
            GlossButton(
                text = stringResource(R.string.ui_bateria_boton),
                onClick = {
                    launch(
                        ctx,
                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + ctx.packageName)),
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(stringResource(R.string.ui_bateria_marca), style = MaterialTheme.typography.bodySmall, color = TextFaint)
        Spacer(Modifier.height(8.dp))
        GlossButton(
            text = stringResource(R.string.ui_bateria_abrir),
            onClick = {
                launch(
                    ctx,
                    Intent(Intent.ACTION_POWER_USAGE_SUMMARY),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)),
                )
            },
            modifier = Modifier.fillMaxWidth(),
            primary = false,
        )
    }
}
