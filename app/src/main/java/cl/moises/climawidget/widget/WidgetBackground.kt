package cl.moises.climawidget.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import cl.moises.climawidget.core.BgMode
import cl.moises.climawidget.core.Scene
import cl.moises.climawidget.core.Settings
import cl.moises.climawidget.core.Sky
import cl.moises.climawidget.core.TimeOfDay
import cl.moises.climawidget.core.WidgetStyle
import cl.moises.climawidget.wallpaper.SkyPainter
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Fondo del widget como Bitmap (se pone en un ImageView detrás del contenido).
 * Se dibuja una sola vez por actualización; nunca en bucle.
 */
internal object WidgetBackground {
    private const val MAX_ANCHO_PX = 1200
    private const val BRILLO_ARRIBA = 0x2EFFFFFF   // blanco 18 %
    private const val BRILLO_ABAJO = 0x00FFFFFF
    private const val BORDE = 0x73FFFFFF           // blanco 45 %
    private const val BORDE_DP = 1.5f
    private val ESQUINA_POR_DEFECTO = Settings().cornerDp

    /** Memoria de bitmaps que acepta el sistema por widget: 1,5 × pantalla en ARGB_8888. */
    fun maxBitmapBytes(ctx: Context): Long {
        val dm = ctx.resources.displayMetrics
        return (dm.widthPixels.toLong() * dm.heightPixels.toLong() * 4L * 3L / 2L).coerceAtLeast(4_000_000L)
    }

    /**
     * @return null en estilo MINIMAL (fondo transparente).
     * @param budgetBytes memoria máxima para este bitmap; si no alcanza, se dibuja más chico (el ImageView lo estira).
     */
    fun render(ctx: Context, s: Settings, scene: Scene, widthDp: Float, heightDp: Float, budgetBytes: Long): Bitmap? {
        if (s.style == WidgetStyle.MINIMAL) return null
        val density = ctx.resources.displayMetrics.density
        val wPx = max(widthDp * density, 1f)
        val hPx = max(heightDp * density, 1f)
        var scale = if (wPx > MAX_ANCHO_PX) MAX_ANCHO_PX / wPx else 1f
        val bytes = (wPx * scale) * (hPx * scale) * 4f
        if (bytes > budgetBytes) scale *= sqrt(budgetBytes / bytes)
        val bw = (wPx * scale).roundToInt().coerceIn(8, MAX_ANCHO_PX)
        val bh = (hPx * scale).roundToInt().coerceAtLeast(8)
        val d = density * scale

        val rect = RectF(0f, 0f, bw.toFloat(), bh.toFloat())
        val radius = min(cornerPx(ctx, s, density) * scale, min(bw, bh) / 2f)
        val alpha = (s.opacity.coerceIn(0f, 1f) * 255f).roundToInt()
        val bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        when (s.style) {
            WidgetStyle.GLASS -> {
                when (s.bgMode) {
                    BgMode.DYNAMIC -> drawSky(canvas, rect, radius, scene, d, alpha)
                    BgMode.CUSTOM -> fillRound(canvas, rect, radius, s.customColor, s.opacity)
                    // Vidrio claro: deja ver el fondo de pantalla animado (la lluvia, las nubes) a través del widget.
                    BgMode.WALLPAPER -> fillRound(canvas, rect, radius, 0xFF0B1A33.toInt(), (s.opacity * 0.32f).coerceIn(0.06f, 0.4f))
                }
                drawGlass(canvas, rect, radius, d)
            }
            WidgetStyle.SOLID -> {
                val color = if (s.bgMode == BgMode.CUSTOM) s.customColor else skyColor(scene)
                fillRound(canvas, rect, radius, color, s.opacity)
            }
            WidgetStyle.MINIMAL -> Unit
        }
        return bmp
    }

    /**
     * Radio en px. En Android 12+, si el usuario dejó el valor por defecto, no supera el radio
     * del sistema (así calza con el recorte del launcher).
     */
    private fun cornerPx(ctx: Context, s: Settings, density: Float): Float {
        val user = s.cornerDp * density
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && s.cornerDp == ESQUINA_POR_DEFECTO) {
            val system = try {
                ctx.resources.getDimension(android.R.dimen.system_app_widget_background_radius)
            } catch (e: Exception) {
                0f
            }
            if (system > 0f) return min(user, system)
        }
        return user
    }

    /** Cielo de SkyPainter recortado a esquinas redondeadas con antialias y con la opacidad elegida. */
    private fun drawSky(c: Canvas, rect: RectF, radius: Float, scene: Scene, density: Float, alpha: Int) {
        val w = rect.width().toInt()
        val h = rect.height().toInt()
        val sky = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            SkyPainter.draw(Canvas(sky), w, h, scene, density)
        } catch (e: Exception) {
            sky.eraseColor(skyColor(scene))
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(sky, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            this.alpha = alpha
        }
        c.drawRoundRect(rect, radius, radius, paint)
        sky.recycle()
    }

    private fun fillRound(c: Canvas, rect: RectF, radius: Float, color: Int, opacity: Float) {
        val a = (Color.alpha(color) * opacity.coerceIn(0f, 1f)).roundToInt()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
        }
        c.drawRoundRect(rect, radius, radius, paint)
    }

    /** Brillo de vidrio: degradado blanco 18 % → 0 % en la mitad superior y borde fino blanco. */
    private fun drawGlass(c: Canvas, rect: RectF, radius: Float, density: Float) {
        val gloss = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, rect.height() / 2f, BRILLO_ARRIBA, BRILLO_ABAJO, Shader.TileMode.CLAMP)
        }
        c.drawRoundRect(rect, radius, radius, gloss)

        val stroke = BORDE_DP * density
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            color = BORDE
        }
        val inner = RectF(rect).apply { inset(stroke / 2f, stroke / 2f) }
        val r = max(0f, radius - stroke / 2f)
        c.drawRoundRect(inner, r, r, border)
    }

    /** Un color representativo del cielo para el estilo sólido dinámico. */
    fun skyColor(scene: Scene): Int {
        val clear = scene.sky == Sky.CLEAR || scene.sky == Sky.PARTLY
        val argb: Long = when (scene.time) {
            TimeOfDay.NIGHT -> when {
                clear -> 0xFF16213E
                scene.sky == Sky.STORM -> 0xFF1E1B2E
                else -> 0xFF2A3140
            }
            TimeOfDay.DAWN -> if (clear) 0xFFD9826A else 0xFF85788A
            TimeOfDay.DUSK -> if (clear) 0xFFC0607A else 0xFF76667E
            TimeOfDay.DAY -> when (scene.sky) {
                Sky.CLEAR -> 0xFF2F8BE0
                Sky.PARTLY -> 0xFF4C97D8
                Sky.CLOUDY -> 0xFF6F88A3
                Sky.OVERCAST -> 0xFF6E7A88
                Sky.FOG -> 0xFF8E99A5
                Sky.DRIZZLE -> 0xFF5F7489
                Sky.RAIN -> 0xFF4E6177
                Sky.HEAVY_RAIN -> 0xFF3C4B5E
                Sky.SNOW -> 0xFF8FA6BE
                Sky.STORM -> 0xFF3B3F56
            }
        }
        return argb.toInt()
    }
}
