package homeinv.core.model

/** Where a value came from. Exports must be able to tell these apart (B.5 rules). */
enum class ValueSource { USER, OCR, MODEL, ESTIMATE }

/** Drafts are what recognition fills; only a confirmed item counts as reviewed. */
enum class ItemStatus { DRAFT, CONFIRMED }

/** Why a photo exists. The claim package orders and captions by role. */
enum class PhotoRole(val slug: String) {
    FRONT("front"),
    LABEL("label"),
    RECEIPT("receipt"),
    DETAIL("detail"),
    ;

    companion object {
        fun fromSlug(slug: String?): PhotoRole = entries.firstOrNull { it.slug == slug } ?: FRONT
    }
}

/**
 * One field's value, stored as text plus its provenance.
 *
 * Text keeps the database column single and type-agnostic; the field's
 * [homeinv.core.catalog.FieldType] decides how it is parsed, rendered and
 * validated. Money is stored as minor units in this string.
 */
data class FieldValue(
    val raw: String,
    val source: ValueSource,
) {
    fun asLongOrNull(): Long? = raw.trim().toLongOrNull()

    fun isEmpty(): Boolean = raw.isBlank()

    companion object {
        fun user(raw: String) = FieldValue(raw, ValueSource.USER)
        fun estimate(raw: String) = FieldValue(raw, ValueSource.ESTIMATE)
    }
}

data class ItemPhoto(
    val id: String,
    val role: PhotoRole,
    val path: String,
    val width: Int,
    val height: Int,
    val capturedAtEpochMillis: Long,
)

data class Item(
    val id: String,
    val roomId: String,
    val categoryKey: String,
    val name: String,
    val values: Map<String, FieldValue> = emptyMap(),
    val photos: List<ItemPhoto> = emptyList(),
    val status: ItemStatus = ItemStatus.DRAFT,
    val createdAtEpochMillis: Long = 0L,
    val updatedAtEpochMillis: Long = 0L,
) {
    fun value(key: String): FieldValue? = values[key]

    /** Replacement value in minor units, or null when unset. */
    fun replacementValue(): Money? =
        values["replacement_value"]?.asLongOrNull()?.let { Money(it) }

    /**
     * Fixtures that came with the house are excluded from claim totals by
     * default but still listed — see the `came_with_home` field on appliances.
     */
    fun cameWithHome(): Boolean = values["came_with_home"]?.raw == "true"

    /** A draft can be saved at any time; this only drives what the UI prompts for. */
    fun missingRequired(resolvedFields: List<homeinv.core.catalog.FieldSpec>): List<String> =
        resolvedFields
            .filter { it.required }
            .filter { values[it.key]?.isEmpty() != false }
            .map { it.key }
}
