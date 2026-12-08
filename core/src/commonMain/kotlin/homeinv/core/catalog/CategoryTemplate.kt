package homeinv.core.catalog

import homeinv.core.model.Money

/**
 * A replacement-value band. These are placeholders until sourced — see
 * `valueBandSource` on the catalogue and Appendix B.6.
 */
data class ValueBand(
    val low: Money,
    val median: Money,
    val high: Money,
) {
    init {
        require(low.minorUnits <= median.minorUnits && median.minorUnits <= high.minorUnits) {
            "value band must satisfy low <= median <= high"
        }
    }
}

/**
 * One category (appliance, furniture, electronics, valuable, or the fallback).
 *
 * Everything here is data: adding a category or fixing a synonym is a
 * catalogue edit, not a build.
 */
data class CategoryTemplate(
    val key: String,
    val displayName: String,
    val group: String,
    val labelPriority: Int,
    val asksForLabelPhoto: Boolean,
    val extendsProfiles: List<String>,
    val valueBand: ValueBand,
    val fields: List<FieldSpec> = emptyList(),
    val labelSynonyms: List<String> = emptyList(),
    val hideFields: List<String> = emptyList(),
    val labelPhotoPrompt: String? = null,
    val notes: String? = null,
    val deprecated: Boolean = false,
    val replacedBy: String? = null,
) {
    /** Whether the walk-the-room flow should ask for the second, close-up shot. */
    fun wantsLabelShot(): Boolean = asksForLabelPhoto && !labelPhotoPrompt.isNullOrBlank()
}
