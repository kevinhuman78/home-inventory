package homeinv.core.catalog

/** Where an automatic value may come from (Appendix B.3). */
enum class PrefillSource(val slug: String) {
    OCR("ocr"),
    MODEL("model"),
    ESTIMATE("estimate"),
    NONE("none"),
    ;

    companion object {
        fun fromSlug(slug: String?): PrefillSource = entries.firstOrNull { it.slug == slug } ?: NONE
    }
}

/**
 * Conditional visibility, deliberately limited to `<field> <op> <value>` with
 * `op` in `==`, `!=`, `in` (Appendix B.3). A tiny fixed grammar cannot be
 * exploited by a catalogue fetched over the network.
 */
data class ShowIf(
    val field: String,
    val op: String,
    val value: String,
) {
    fun isSatisfiedBy(values: Map<String, String>): Boolean {
        val actual = values[field]
        return when (op) {
            "==" -> actual == value
            "!=" -> actual != value
            "in" -> actual != null && value.split(',').map { it.trim() }.contains(actual)
            else -> false
        }
    }

    companion object {
        val OPS = setOf("==", "!=", "in")

        fun parse(expression: String?): ShowIf? {
            if (expression.isNullOrBlank()) return null
            val parts = expression.trim().split(Regex("\\s+"))
            if (parts.size != 3 || parts[1] !in OPS) return null
            return ShowIf(parts[0], parts[1], parts[2])
        }
    }
}

/** One resolved form field (Appendix B.3). */
data class FieldSpec(
    val key: String,
    val label: String,
    val type: FieldType,
    val unit: String? = null,
    val required: Boolean = false,
    val prefill: PrefillSource = PrefillSource.NONE,
    val choices: List<String> = emptyList(),
    val defaultRaw: String? = null,
    val min: Double? = null,
    val max: Double? = null,
    val maxLength: Int? = null,
    val scale: Int = 2,
    val order: Int = 0,
    val showIf: ShowIf? = null,
    val export: Boolean = false,
    val help: String? = null,
) {
    /** Whether this field should render for the given answers so far. */
    fun isVisible(values: Map<String, String>): Boolean =
        showIf?.isSatisfiedBy(values) ?: true
}
