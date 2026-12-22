package cl.moises.climawidget.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import cl.moises.climawidget.R
import cl.moises.climawidget.core.FontStyle
import cl.moises.climawidget.core.Scene
import cl.moises.climawidget.core.SceneFactory
import cl.moises.climawidget.core.Sky
import cl.moises.climawidget.core.TimeOfDay
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.Weather
import cl.moises.climawidget.core.WidgetStyle
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/** Arma los RemoteViews de un id según su tamaño real y los ajustes. */
internal object WidgetRenderer {
    private const val MAIN_ACTIVITY = "cl.moises.climawidget.ui.MainActivity"
    private const val MAX_TAMANOS = 10   // + 4 variantes ≤ 16, el máximo que acepta RemoteViews(Map)

    private val RELOJES = intArrayOf(R.id.wg_hora_light, R.id.wg_hora_regular, R.id.wg_hora_bold, R.id.wg_hora_condensed)

    private class Clicks(val open: PendingIntent, val refresh: PendingIntent)

    fun build(
        ctx: Context,
        kind: WidgetKind,
        appWidgetId: Int,
        options: Bundle?,
        s: Settings,
        w: Weather?,
        budgetFactor: Float,
    ): RemoteViews {
        val data = WidgetData.from(ctx, s, w)
        val scene = SceneFactory.from(w)
        val clicks = Clicks(openIntent(ctx, appWidgetId), refreshIntent(ctx, kind, appWidgetId))

        val portrait = sizeOrNull(options, AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        val landscape = sizeOrNull(options, AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
        val fallback = SizeF(kind.defaultWidthDp, kind.defaultHeightDp)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Android 12+: una variante por cada tamaño real que informa el launcher (con su propio fondo exacto)
            // y además una por cada punto de corte, para que al estirar el widget siempre haya una que calce.
            val sizes = (systemSizes(options) ?: listOfNotNull(portrait, landscape).distinct())
                .ifEmpty { listOf(fallback) }
                .take(MAX_TAMANOS)
            val budget = budgetPerBitmap(ctx, budgetFactor, sizes.size)
            val bitmaps = sizes.map { WidgetBackground.render(ctx, s, scene, it.width, it.height, budget) }
            val map = LinkedHashMap<SizeF, RemoteViews>()
            for (v in Variant.values()) {
                val key = SizeF(v.minWidthDp, v.minHeightDp)
                map[key] = variantViews(scene,ctx, v, s, data, bitmaps[nearestAspect(sizes, key)], clicks)
            }
            sizes.forEachIndexed { i, size ->
                map[size] = variantViews(scene,ctx, Variant.forSize(size.width, size.height), s, data, bitmaps[i], clicks)
            }
            return RemoteViews(map)
        }

        // Android 8–11: variante elegida con OPTION_APPWIDGET_MIN/MAX_WIDTH/HEIGHT, vertical y horizontal.
        if (portrait != null && landscape != null && portrait != landscape) {
            val budget = budgetPerBitmap(ctx, budgetFactor, 2)
            val port = variantViews(
                scene,
                ctx, Variant.forSize(portrait.width, portrait.height), s, data,
                WidgetBackground.render(ctx, s, scene, portrait.width, portrait.height, budget), clicks,
            )
            val land = variantViews(
                scene,
                ctx, Variant.forSize(landscape.width, landscape.height), s, data,
                WidgetBackground.render(ctx, s, scene, landscape.width, landscape.height, budget), clicks,
            )
            return RemoteViews(land, port)
        }
        val size = portrait ?: landscape ?: fallback
        val budget = budgetPerBitmap(ctx, budgetFactor, 1)
        return variantViews(
            scene,
            ctx, Variant.forSize(size.width, size.height), s, data,
            WidgetBackground.render(ctx, s, scene, size.width, size.height, budget), clicks,
        )
    }

    // ---------- Tamaños ----------

    private fun sizeOrNull(options: Bundle?, widthKey: String, heightKey: String): SizeF? {
        if (options == null) return null
        val w = options.getInt(widthKey, 0)
        val h = options.getInt(heightKey, 0)
        return if (w > 0 && h > 0) SizeF(w.toFloat(), h.toFloat()) else null
    }

    @Suppress("DEPRECATION")
    private fun systemSizes(options: Bundle?): List<SizeF>? {
        if (options == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        val list = try {
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
        } catch (e: Exception) {
            null
        }
        return list?.filter { it.width > 0f && it.height > 0f }?.distinct()?.takeIf { it.isNotEmpty() }
    }

    private fun budgetPerBitmap(ctx: Context, factor: Float, count: Int): Long =
        (WidgetBackground.maxBitmapBytes(ctx) * factor / count.coerceAtLeast(1)).toLong()

    /** Índice del tamaño real con la proporción más parecida (para reutilizar su fondo sin gastar memoria). */
    private fun nearestAspect(sizes: List<SizeF>, target: SizeF): Int {
        val t = target.width / target.height
        var best = 0
        var bestDiff = Float.MAX_VALUE
        sizes.forEachIndexed { i, s ->
            val diff = abs(ln((s.width / s.height) / t))
            if (diff < bestDiff) {
                bestDiff = diff
                best = i
            }
        }
        return best
    }

    // ---------- Clics ----------

    private fun openIntent(ctx: Context, appWidgetId: Int): PendingIntent {
        val intent = Intent()
            .setComponent(ComponentName(ctx, MAIN_ACTIVITY))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return PendingIntent.getActivity(
            ctx, appWidgetId * 2, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun refreshIntent(ctx: Context, kind: WidgetKind, appWidgetId: Int): PendingIntent {
        val intent = Intent(ctx, kind.providerClass)
            .setAction(ClimaBaseProvider.ACCION_ACTUALIZAR)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        return PendingIntent.getBroadcast(
            ctx, appWidgetId * 2 + 1, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    // ---------- Contenido ----------

    /**
     * Llena una variante. Cada propiedad se fija en ambos sentidos (visible/oculto, con/sin fondo),
     * porque el launcher puede reaplicar estos RemoteViews sobre vistas ya existentes.
     */
    private fun variantViews(
        scene: Scene,
        ctx: Context,
        v: Variant,
        s: Settings,
        d: WidgetData,
        background: Bitmap?,
        clicks: Clicks,
    ): RemoteViews {
        val rv = RemoteViews(ctx.packageName, v.layout)
        val text = s.textColor
        val sec = withAlpha(text, 0.85f)

        // Fondo
        if (background != null) {
            rv.setViewVisibility(R.id.wg_fondo, View.VISIBLE)
            rv.setImageViewBitmap(R.id.wg_fondo, background)
        } else {
            rv.setViewVisibility(R.id.wg_fondo, View.GONE)
        }

        // Movimiento según el cielo del momento (AnimatedVectorDrawables que anima el propio launcher)
        val on = animatedLayers(scene, s)
        for ((layer, id) in CAPAS) rv.setViewVisibility(id, if (layer in on) View.VISIBLE else View.GONE)

        // Hora: 4 relojes con letras distintas, se muestra uno (RemoteViews no permite setTypeface).
        val clockFormat = if (s.use24h) "HH:mm" else "h:mm"
        val shownClock = when (s.font) {
            FontStyle.LIGHT -> R.id.wg_hora_light
            FontStyle.REGULAR -> R.id.wg_hora_regular
            FontStyle.BOLD -> R.id.wg_hora_bold
            FontStyle.CONDENSED -> R.id.wg_hora_condensed
        }
        for (id in RELOJES) {
            rv.setCharSequence(id, "setFormat24Hour", clockFormat)
            rv.setCharSequence(id, "setFormat12Hour", clockFormat)
            rv.setTextColor(id, text)
            rv.setViewVisibility(id, if (id == shownClock) View.VISIBLE else View.GONE)
        }

        // Comuna (sin datos se muestra siempre: "Toca para configurar")
        rv.setViewVisibility(R.id.wg_lugar_fila, if (s.showPlace || !d.hasData) View.VISIBLE else View.GONE)
        rv.setTextViewText(R.id.wg_lugar, d.place)
        rv.setTextColor(R.id.wg_lugar, sec)
        rv.setViewVisibility(R.id.wg_pin, if (d.hasData) View.VISIBLE else View.GONE)
        rv.setInt(R.id.wg_pin, "setColorFilter", sec)

        // Clima actual
        if (d.icon != 0) {
            rv.setViewVisibility(R.id.wg_icono, View.VISIBLE)
            rv.setImageViewResource(R.id.wg_icono, d.icon)
        } else {
            rv.setViewVisibility(R.id.wg_icono, View.GONE)
        }
        rv.setTextViewText(R.id.wg_temp, d.temp)
        rv.setTextColor(R.id.wg_temp, s.accent)

        // Botón ↻ y toque general
        rv.setInt(R.id.wg_actualizar, "setColorFilter", text)
        rv.setOnClickPendingIntent(R.id.wg_actualizar, clicks.refresh)
        rv.setOnClickPendingIntent(android.R.id.background, clicks.open)

        if (v.hasInfo) {
            val dateFormat = ctx.getString(R.string.wg_formato_fecha)
            rv.setCharSequence(R.id.wg_fecha, "setFormat24Hour", dateFormat)
            rv.setCharSequence(R.id.wg_fecha, "setFormat12Hour", dateFormat)
            rv.setTextColor(R.id.wg_fecha, sec)
            rv.setViewVisibility(R.id.wg_fecha, if (s.showDate) View.VISIBLE else View.GONE)

            rv.setTextViewText(R.id.wg_estado, d.state)
            rv.setTextColor(R.id.wg_estado, text)

            val maxMin = d.maxMin
            if (s.showMaxMin && maxMin != null) {
                rv.setViewVisibility(R.id.wg_maxmin, View.VISIBLE)
                rv.setTextViewText(R.id.wg_maxmin, maxMin)
                rv.setTextColor(R.id.wg_maxmin, sec)
            } else {
                rv.setViewVisibility(R.id.wg_maxmin, View.GONE)
            }

            val showHours = v.hasHours && s.showForecast && d.hours.size >= 2
            rv.setViewVisibility(R.id.wg_horas, if (showHours) View.VISIBLE else View.GONE)
            if (showHours) {
                rv.removeAllViews(R.id.wg_horas)
                for (h in d.hours) rv.addView(R.id.wg_horas, hourItem(ctx, h, text, sec))
                panel(rv, R.id.wg_horas, s)
            }
        }

        if (v.hasDays) {
            val showDays = s.showForecast && d.days.size >= 2
            rv.setViewVisibility(R.id.wg_dias, if (showDays) View.VISIBLE else View.GONE)
            if (showDays) {
                rv.removeAllViews(R.id.wg_dias)
                for (day in d.days) rv.addView(R.id.wg_dias, dayItem(ctx, day, text, sec))
                panel(rv, R.id.wg_dias, s)
            }

            rv.setTextViewText(R.id.wg_det_viento, d.wind)
            rv.setTextViewText(R.id.wg_det_viento_lbl, d.windLabel)
            rv.setTextViewText(R.id.wg_det_humedad, d.humidity)
            rv.setTextViewText(R.id.wg_det_humedad_lbl, ctx.getString(R.string.wg_humedad))
            rv.setTextViewText(R.id.wg_det_uv, d.uv)
            rv.setTextViewText(R.id.wg_det_uv_lbl, d.uvLabel)
            rv.setTextViewText(R.id.wg_det_aire, d.air)
            rv.setTextViewText(R.id.wg_det_aire_lbl, ctx.getString(R.string.wg_aire))
            for (id in intArrayOf(R.id.wg_det_viento, R.id.wg_det_humedad, R.id.wg_det_uv, R.id.wg_det_aire)) {
                rv.setTextColor(id, text)
            }
            for (id in intArrayOf(R.id.wg_det_viento_lbl, R.id.wg_det_humedad_lbl, R.id.wg_det_uv_lbl, R.id.wg_det_aire_lbl)) {
                rv.setTextColor(id, sec)
            }
        }
        return rv
    }

    /** Paneles de vidrio en las filas; en estilo minimalista van sin fondo. */
    private fun panel(rv: RemoteViews, id: Int, s: Settings) {
        rv.setInt(id, "setBackgroundResource", if (s.style == WidgetStyle.MINIMAL) 0 else R.drawable.wg_panel)
    }

    private fun hourItem(ctx: Context, h: HourItem, text: Int, sec: Int) =
        RemoteViews(ctx.packageName, R.layout.wg_item_hora).apply {
            setTextViewText(R.id.wg_it_hora, h.label)
            setTextColor(R.id.wg_it_hora, sec)
            setImageViewResource(R.id.wg_it_icono, h.icon)
            setTextViewText(R.id.wg_it_temp, h.temp)
            setTextColor(R.id.wg_it_temp, text)
        }

    private fun dayItem(ctx: Context, day: DayItem, text: Int, sec: Int) =
        RemoteViews(ctx.packageName, R.layout.wg_item_dia).apply {
            setTextViewText(R.id.wg_it_dia, day.name)
            setTextColor(R.id.wg_it_dia, sec)
            setImageViewResource(R.id.wg_it_icono, day.icon)
            setTextViewText(R.id.wg_it_max, day.max)
            setTextColor(R.id.wg_it_max, text)
            setTextViewText(R.id.wg_it_min, day.min)
            setTextColor(R.id.wg_it_min, sec)
        }

    private fun withAlpha(color: Int, factor: Float): Int {
        val a = ((color ushr 24) * factor).roundToInt().coerceIn(0, 255)
        return (color and 0x00FFFFFF) or (a shl 24)
    }

    // ---------- Capa animada ----------

    private val CAPAS = listOf(
        "nubes" to R.id.wg_an_nubes, "nubes_densas" to R.id.wg_an_nubes_densas, "niebla" to R.id.wg_an_niebla,
        "lluvia" to R.id.wg_an_lluvia, "lluvia_fuerte" to R.id.wg_an_lluvia_fuerte, "nieve" to R.id.wg_an_nieve,
        "sol" to R.id.wg_an_sol, "estrellas" to R.id.wg_an_estrellas, "rayo" to R.id.wg_an_rayo,
    )

    /** Qué capas se mueven: soleado → haces de sol; noche despejada → estrellas; nublado → nubes; lluvia, nieve, niebla, tormenta. */
    private fun animatedLayers(scene: Scene, s: Settings): Set<String> {
        if (!s.widgetAnimated) return emptySet()
        val night = scene.time == TimeOfDay.NIGHT
        return when (scene.sky) {
            Sky.CLEAR -> if (night) setOf("estrellas") else setOf("sol")
            Sky.PARTLY -> if (night) setOf("estrellas", "nubes") else setOf("sol", "nubes")
            Sky.CLOUDY -> setOf("nubes")
            Sky.OVERCAST -> setOf("nubes_densas")
            Sky.FOG -> setOf("niebla")
            Sky.DRIZZLE, Sky.RAIN -> setOf("nubes_densas", "lluvia")
            Sky.HEAVY_RAIN -> setOf("nubes_densas", "lluvia_fuerte")
            Sky.SNOW -> setOf("nubes_densas", "nieve")
            Sky.STORM -> setOf("nubes_densas", "lluvia_fuerte", "rayo")
        }
    }
}
