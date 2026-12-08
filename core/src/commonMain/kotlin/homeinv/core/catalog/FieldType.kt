package homeinv.core.catalog

/**
 * The field type system (Appendix B.2). Adding a value here is a *schema*
 * change and needs an app release; adding a field of an existing type is a
 * content change and ships over the air.
 */
enum class FieldType(val slug: String) {
    TEXT("text"),
    LONGTEXT("longtext"),
    INT("int"),
    DECIMAL("decimal"),
    MONEY("money"),
    DATE("date"),
    BOOL("bool"),
    CHOICE("choice"),
    SIZE("size"),
    SERIAL("serial"),
    ;

    companion object {
        fun fromSlug(slug: String?): FieldType? = entries.firstOrNull { it.slug == slug }

        /** Units the store understands. Anything else is a catalogue bug. */
        val UNITS = setOf("in", "cm", "cu_ft", "l", "GB", "ct", "m", "W", "V", "Hz")
    }
}
