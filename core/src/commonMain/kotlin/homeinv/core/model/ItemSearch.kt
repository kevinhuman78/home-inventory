package homeinv.core.model

/**
 * Search for the all-items list (Phase 2).
 *
 * Every word of the query must appear somewhere in the item: its name, the
 * text fields people look things up by, or [alsoSearch] (the room and category
 * names, which the caller knows). Case is ignored. Serial and model numbers
 * also match with dashes and spaces ignored, so "ab 12-3" finds "AB123".
 */
object ItemSearch {

    private val SEARCHED_FIELDS = listOf("brand", "model_number", "serial_number", "description", "imei", "frame_number")

    fun matches(item: Item, query: String, alsoSearch: List<String> = emptyList()): Boolean {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return true
        val texts = buildList {
            add(item.name)
            SEARCHED_FIELDS.forEach { key -> item.values[key]?.raw?.let(::add) }
            addAll(alsoSearch)
        }.map { it.lowercase() }
        val squashed = texts.map(::squash)
        val squashedQuery = squash(query.lowercase())
        if (squashedQuery.length >= 3 && squashed.any { squashedQuery in it }) return true
        return words.all { word -> texts.any { word in it } }
    }

    private fun squash(text: String): String = text.filter { it.isLetterOrDigit() }
}
