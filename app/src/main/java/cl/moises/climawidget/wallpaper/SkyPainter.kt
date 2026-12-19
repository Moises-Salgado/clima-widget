package cl.moises.climawidget.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import cl.moises.climawidget.core.Scene

/**
 * Cielo estático: el mismo arte del fondo animado congelado en un cuadro representativo.
 * Lo usan el widget y las miniaturas. Es seguro llamarlo desde cualquier hilo.
 */
object SkyPainter {

    private var animator: SkyAnimator? = null
    private var animatorDensity = 0f

    /** Cielo estático (sin animación): degradado, sol o luna, nubes, lluvia/nieve/niebla. Sin esquinas ni transparencia. */
    fun draw(canvas: Canvas, width: Int, height: Int, scene: Scene, density: Float) {
        if (width <= 0 || height <= 0) return
        synchronized(this) {
            val current = animator
            val a = if (current != null && animatorDensity == density) {
                current
            } else {
                SkyAnimator(density).also { animator = it; animatorDensity = density }
            }
            a.drawStatic(canvas, width, height, scene)
        }
    }

    fun bitmap(width: Int, height: Int, scene: Scene, density: Float): Bitmap {
        val bmp = Bitmap.createBitmap(width.coerceAtLeast(1), height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), bmp.width, bmp.height, scene, density)
        return bmp
    }
}
