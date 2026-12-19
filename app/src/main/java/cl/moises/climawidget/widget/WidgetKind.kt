package cl.moises.climawidget.widget

import android.appwidget.AppWidgetProvider
import cl.moises.climawidget.ClimaWidgetProvider
import cl.moises.climawidget.R

/** Los tres widgets que se pueden poner en el inicio. El tamaño por defecto se usa si el launcher no informa el real. */
enum class WidgetKind(
    val providerClass: Class<out AppWidgetProvider>,
    internal val defaultWidthDp: Float,
    internal val defaultHeightDp: Float,
) {
    CHICO(WidgetChicoProvider::class.java, 160f, 160f),
    MEDIANO(ClimaWidgetProvider::class.java, 320f, 160f),
    GRANDE(WidgetGrandeProvider::class.java, 320f, 320f);

    companion object {
        fun fromSize(size: String): WidgetKind? = when (size.trim().lowercase()) {
            "chico" -> CHICO
            "mediano" -> MEDIANO
            "grande" -> GRANDE
            else -> null
        }
    }
}

/**
 * Variantes de contenido según el tamaño real del widget (en dp). Cualquier widget, al estirarlo,
 * pasa a la variante que le cabe. El tamaño mínimo de cada una está calculado para que nada se corte
 * (ver comentarios en los layouts wg_*.xml).
 */
internal enum class Variant(val layout: Int, val minWidthDp: Float, val minHeightDp: Float) {
    CHICO(R.layout.wg_chico, 100f, 100f),
    MEDIANO(R.layout.wg_mediano, 220f, 100f),
    MEDIANO_ALTO(R.layout.wg_mediano, 220f, 150f),
    GRANDE(R.layout.wg_grande, 220f, 246f);

    /** Fecha, estado y máx/mín (el chico no los muestra). */
    val hasInfo: Boolean get() = this != CHICO
    val hasHours: Boolean get() = this == MEDIANO_ALTO || this == GRANDE
    val hasDays: Boolean get() = this == GRANDE

    companion object {
        fun forSize(widthDp: Float, heightDp: Float): Variant = when {
            widthDp < MEDIANO.minWidthDp -> CHICO
            heightDp >= GRANDE.minHeightDp -> GRANDE
            heightDp >= MEDIANO_ALTO.minHeightDp -> MEDIANO_ALTO
            heightDp >= MEDIANO.minHeightDp -> MEDIANO
            else -> CHICO
        }
    }
}
