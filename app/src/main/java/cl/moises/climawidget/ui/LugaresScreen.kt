package cl.moises.climawidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cl.moises.climawidget.R
import cl.moises.climawidget.core.Place
import cl.moises.climawidget.data.WeatherRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun LugaresScreen(vm: AppViewModel, actions: UiActions, padding: PaddingValues) {
    val s = vm.settings
    val w = vm.weather
    val focus = LocalFocusManager.current

    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<Place>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }

    // Búsqueda con espera de 400 ms después de la última tecla.
    LaunchedEffect(query) {
        val q = query.trim()
        if (q.length < 2) {
            results = emptyList()
            searching = false
            searched = false
            return@LaunchedEffect
        }
        delay(400L)
        searching = true
        results = try {
            withContext(Dispatchers.IO) { WeatherRepository.searchPlaces(q) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        searching = false
        searched = true
    }

    Column(
        Modifier
            .fillMaxSize()
            .fadeUnderStatusBar()
            .verticalScroll(rememberScrollState())
            .padding(padding)
            .imePadding()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            stringResource(R.string.ui_lugares_titulo),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            modifier = Modifier.padding(top = 8.dp),
        )

        GlassCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = Accent, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    SettingSwitch(
                        title = stringResource(R.string.ui_usar_gps),
                        checked = s.useGps,
                        onChange = { on -> vm.setUseGps(on, actions) },
                        subtitle = when {
                            s.useGps && !vm.hasLocation -> stringResource(R.string.ui_gps_sin_permiso)
                            s.useGps && w != null && w.fromGps -> stringResource(R.string.ui_gps_estas_en, w.place.name)
                            s.useGps -> stringResource(R.string.ui_gps_sub)
                            else -> stringResource(R.string.ui_gps_apagado, s.selected?.name ?: "—")
                        },
                    )
                }
            }
        }

        GlassCard {
            SectionTitle(stringResource(R.string.ui_buscar_comuna), Icons.Default.Search)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.ui_buscar_hint)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searching) {
                        CircularProgressIndicator(color = Accent, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                    } else if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.ui_borrar))
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
                shape = RoundedCornerShape(18.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedContainerColor = Color.White.copy(alpha = 0.10f),
                    unfocusedContainerColor = Color.White.copy(alpha = 0.06f),
                    cursorColor = Accent,
                    focusedBorderColor = Accent,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                    focusedLeadingIconColor = Accent,
                    unfocusedLeadingIconColor = TextSoft,
                    focusedTrailingIconColor = Color.White,
                    unfocusedTrailingIconColor = TextSoft,
                    focusedPlaceholderColor = TextFaint,
                    unfocusedPlaceholderColor = TextFaint,
                ),
            )
            if (results.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                results.forEachIndexed { i, p ->
                    if (i > 0) ThinDivider()
                    PlaceRow(
                        place = p,
                        leading = { Icon(Icons.Default.Add, contentDescription = null, tint = Accent) },
                        onClick = {
                            vm.addFavorite(p)
                            query = ""
                            focus.clearFocus()
                        },
                    )
                }
            } else if (searched && !searching) {
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.ui_sin_resultados), style = MaterialTheme.typography.bodyMedium, color = TextSoft)
            }
        }

        GlassCard {
            SectionTitle(stringResource(R.string.ui_favoritas), Icons.Default.Star)
            Spacer(Modifier.height(6.dp))
            if (s.favorites.isEmpty()) {
                Text(
                    stringResource(R.string.ui_sin_favoritas),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSoft,
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            } else {
                Text(stringResource(R.string.ui_favoritas_ayuda), style = MaterialTheme.typography.bodySmall, color = TextFaint)
                Spacer(Modifier.height(4.dp))
                s.favorites.forEachIndexed { i, p ->
                    if (i > 0) ThinDivider()
                    val active = !s.useGps && s.selected?.let { Fmt.samePlace(it, p) } == true
                    PlaceRow(
                        place = p,
                        active = active,
                        leading = {
                            Icon(
                                Icons.Default.Star,
                                contentDescription = null,
                                tint = if (active) Accent else Color.White.copy(alpha = 0.35f),
                            )
                        },
                        onClick = { vm.selectPlace(p) },
                        trailing = {
                            IconButton(onClick = { vm.removeFavorite(p) }) {
                                Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.ui_quitar), tint = TextSoft)
                            }
                        },
                    )
                }
            }
        }
        // Aire extra al final: el último elemento nunca queda bajo la barra inferior.
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PlaceRow(
    place: Place,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    active: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val shape = RoundedCornerShape(14.dp)
    val base = Modifier.fillMaxWidth().clip(shape)
    val m = if (active) base.background(Color.White.copy(alpha = 0.14f)) else base
    Row(
        m.clickable(onClick = onClick).padding(horizontal = 6.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            leading()
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                place.name,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val chile = stringResource(R.string.ui_chile)
            val region = place.admin.ifBlank { chile }
            val sub = if (active) stringResource(R.string.ui_en_uso, region) else region
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (active) Accent else TextFaint, maxLines = 1)
        }
        if (trailing != null) trailing()
    }
}
