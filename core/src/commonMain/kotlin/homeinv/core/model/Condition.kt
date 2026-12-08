package homeinv.core.model

/**
 * Item condition. The slugs are the keys of `conditionFactors` in the bundled
 * catalogue, so these four must stay in step with that file's choice list.
 */
enum class Condition(val slug: String, val displayName: String) {
    NEW("new", "New"),
    GOOD("good", "Good"),
    FAIR("fair", "Fair"),
    POOR("poor", "Poor"),
    ;

    companion object {
        fun fromSlug(slug: String?): Condition = entries.firstOrNull { it.slug == slug } ?: GOOD
    }
}
