package cl.moises.climawidget.wallpaper

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Bitmaps pre-renderizados UNA sola vez por proceso (se comparten entre el fondo animado,
 * su vista previa y el pintor estático del widget). Nunca se modifican después de creados,
 * así el lienzo acelerado por hardware los sube a la GPU una única vez.
 */
internal class CloudSprites private constructor() {

    /** Nubes blancas con borde inferior gris azulado; se tiñen al dibujar con un filtro MULTIPLY. */
    val clouds: Array<Bitmap> = Array(COUNT) { makeCloud(1000L + it * 7919L) }

    /** Banda de niebla horizontal, repetible sin costura en X. */
    val fog: Bitmap = makeFog()

    private fun makeCloud(seed: Long): Bitmap {
        val bmp = Bitmap.createBitmap(CLOUD_W, CLOUD_H, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val rng = Rng(seed)
        val w = CLOUD_W.toFloat()
        val h = CLOUD_H.toFloat()
        val base = h * 0.70f
        val count = 5 + (rng.nextFloat() * 3f).toInt()   // 5 a 7 cúmulos
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        val rs = FloatArray(count)
        for (j in 0 until count) {
            val f = j / (count - 1f)
            val bell = 1f - abs(f - 0.5f) * 2f
            rs[j] = h * (0.12f + 0.17f * bell + 0.05f * rng.nextFloat())
            xs[j] = w * (0.24f + 0.52f * f) + (rng.nextFloat() - 0.5f) * w * 0.05f
            ys[j] = base - rs[j] * (0.45f + 0.25f * rng.nextFloat())
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG)

        // 1. Sombra: silueta gris azulada algo más baja y ancha.
        p.color = 0xFFAEBBD0.toInt()
        p.maskFilter = BlurMaskFilter(h * 0.035f, BlurMaskFilter.Blur.NORMAL)
        for (j in 0 until count) c.drawCircle(xs[j], ys[j] + rs[j] * 0.12f, rs[j], p)
        c.drawRoundRect(RectF(w * 0.17f, base - h * 0.22f, w * 0.83f, base + h * 0.02f), h * 0.11f, h * 0.11f, p)

        // 2. Cuerpo blanco: deja ver la sombra como un borde suave abajo y a los lados.
        p.color = Color.WHITE
        p.maskFilter = BlurMaskFilter(h * 0.03f, BlurMaskFilter.Blur.NORMAL)
        for (j in 0 until count) c.drawCircle(xs[j] - rs[j] * 0.03f, ys[j] - rs[j] * 0.08f, rs[j] * 0.9f, p)
        c.drawRoundRect(RectF(w * 0.19f, base - h * 0.24f, w * 0.81f, base - h * 0.05f), h * 0.1f, h * 0.1f, p)

        // 3. Sombreado inferior (solo donde ya hay nube).
        p.maskFilter = null
        p.color = Color.WHITE
        p.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP)
        p.shader = LinearGradient(0f, h * 0.35f, 0f, h * 0.95f, 0x00FFFFFF, 0x4A304868, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p)

        // 4. Brillo de vidrio arriba, sobre el cúmulo más alto.
        var top = 0
        for (j in 1 until count) if (ys[j] - rs[j] < ys[top] - rs[top]) top = j
        p.shader = RadialGradient(
            xs[top] - rs[top] * 0.2f, ys[top] - rs[top] * 0.45f, rs[top] * 1.1f,
            0x8CFFFFFF.toInt(), 0x00FFFFFF, Shader.TileMode.CLAMP,
        )
        c.drawRect(0f, 0f, w, h, p)
        return bmp
    }

    private fun makeFog(): Bitmap {
        val px = IntArray(FOG_W * FOG_H)
        val twoPi = 2.0 * PI
        for (x in 0 until FOG_W) {
            val u = x * twoPi / FOG_W
            // Solo armónicos enteros: el borde derecho calza con el izquierdo.
            val density = 0.55 + 0.25 * sin(u + 0.3) + 0.12 * sin(2 * u + 1.7) + 0.08 * sin(5 * u + 4.1)
            val center = 0.5 + 0.12 * sin(u + 2.0) + 0.05 * sin(3 * u + 0.5)
            val thick = 0.22 + 0.07 * sin(2 * u + 0.9)
            for (y in 0 until FOG_H) {
                val v = y.toDouble() / FOG_H
                val z = (v - center) / thick
                val a = (exp(-z * z) * density * 255.0).toInt().coerceIn(0, 255)
                px[y * FOG_W + x] = (a shl 24) or 0x00FFFFFF
            }
        }
        return Bitmap.createBitmap(px, FOG_W, FOG_H, Bitmap.Config.ARGB_8888)
    }

    companion object {
        const val COUNT = 6
        const val CLOUD_W = 480
        const val CLOUD_H = 240
        private const val FOG_W = 512
        private const val FOG_H = 128

        @Volatile
        private var instance: CloudSprites? = null

        fun get(): CloudSprites = instance ?: synchronized(this) {
            instance ?: CloudSprites().also { instance = it }
        }
    }
}
