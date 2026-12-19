package cl.moises.climawidget.data

/** Traduce el lugar de USGS ("23 km W of Lebu, Chile") a español ("23 km al O de Lebu"). */
object QuakeText {
    private val PATTERN = Regex("""^\s*(\d+(?:\.\d+)?)\s*km\s+([NSEW]{1,3})\s+of\s+(.+)$""", RegexOption.IGNORE_CASE)

    fun es(place: String): String {
        val clean = place.trim().removeSuffix(", Chile").removeSuffix(" Chile").trim()
        val m = PATTERN.matchEntire(clean) ?: return clean.ifBlank { place }
        val km = m.groupValues[1].substringBefore('.')
        val dir = m.groupValues[2].uppercase().replace('W', 'O')
        val town = m.groupValues[3].trim()
        return "$km km al $dir de $town"
    }
}
