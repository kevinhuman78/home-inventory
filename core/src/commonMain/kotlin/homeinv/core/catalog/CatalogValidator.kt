package homeinv.core.catalog

import homeinv.core.model.Condition

data class CatalogIssue(
    val severity: Severity,
    val where: String,
    val message: String,
) {
    enum class Severity { ERROR, WARNING, NOTE }

    override fun toString(): String = "$severity  $where: $message"
}

/**
 * In-app validation of a catalogue before it is installed (Appendix B.8 step 4).
 *
 * `spec/validate_catalog.py` is the repo-side gate that runs before a commit;
 * this is the same contract enforced on device, because the catalogue can also
 * arrive over the air and a bad one must be rejected rather than half-applied.
 */
class CatalogValidator {

    fun validate(catalog: CategoryCatalog): List<CatalogIssue> {
        val issues = mutableListOf<CatalogIssue>()

        if (catalog.profiles.isEmpty()) {
            issues.error("envelope", "no profiles defined")
        }
        if (catalog.usesPlaceholderValueBands()) {
            issues.note(
                "valueBandSource",
                "value bands are placeholders, not sourced prices (Appendix B.6)",
            )
        }
        if (catalog.conditionFactors.keys.isEmpty()) {
            issues.error("envelope", "conditionFactors is empty")
        }
        catalog.profiles["base"]
            ?.firstOrNull { it.key == "condition" }
            ?.choices
            ?.filter { it !in catalog.conditionFactors }
            ?.forEach { issues.error("conditionFactors", "no factor for condition '$it'") }

        catalog.profileExtends.forEach { (profile, parents) ->
            if (profile !in catalog.profiles) {
                issues.error("profileExtends", "declares parents for unknown profile '$profile'")
            }
            parents.forEach { parent ->
                if (parent !in catalog.profiles) {
                    issues.error("profileExtends.$profile", "unknown parent profile '$parent'")
                }
            }
        }

        val duplicateKeys = catalog.templates.groupBy { it.key }.filterValues { it.size > 1 }.keys
        duplicateKeys.forEach { issues.error("templates", "duplicate template key '$it'") }

        for (template in catalog.templates) {
            val key = template.key
            if (template.group !in GROUPS) issues.error(key, "unknown group '${template.group}'")
            if (template.labelPriority !in 0..100) issues.error(key, "labelPriority must be 0-100")
            if (template.valueBand.low.minorUnits < 0) issues.error(key, "valueBand cannot be negative")

            template.extendsProfiles.forEach { profile ->
                if (profile !in catalog.profiles) issues.error(key, "extends unknown profile '$profile'")
            }
            template.hideFields.forEach { hidden ->
                val provided = catalog.profiles.values.flatten().any { it.key == hidden }
                if (!provided) {
                    issues.warn(key, "hideFields names '$hidden', which no profile provides — typo?")
                }
            }

            val resolved = catalog.fieldsFor(template)
            REQUIRED_RESOLVED.forEach { required ->
                if (resolved.none { it.key == required }) {
                    issues.error(key, "resolves without '$required' — totals and exports depend on it")
                }
            }

            resolved.forEach { field -> issues.checkField(key, field, resolved) }

            if (template.asksForLabelPhoto && template.labelPhotoPrompt.isNullOrBlank()) {
                issues.error(key, "asksForLabelPhoto without labelPhotoPrompt")
            }
            if (template.asksForLabelPhoto && resolved.none { it.prefill == PrefillSource.OCR }) {
                issues.warn(key, "asks for a label photo but nothing resolves with prefill 'ocr'")
            }
            if (!template.asksForLabelPhoto && !template.labelPhotoPrompt.isNullOrBlank()) {
                issues.warn(key, "has a labelPhotoPrompt but asksForLabelPhoto is false")
            }
            template.replacedBy?.let { replacement ->
                if (catalog.template(replacement) == null) {
                    issues.error(key, "replacedBy points at unknown template '$replacement'")
                }
            }
        }

        val fallback = catalog.template(catalog.fallbackKey)
        if (fallback == null) {
            issues.error("envelope", "fallbackKey '${catalog.fallbackKey}' does not exist")
        } else {
            if (fallback.labelSynonyms.isNotEmpty()) {
                issues.warn(fallback.key, "the fallback should not be matched by a label")
            }
            if (fallback.labelPriority != 0) {
                issues.warn(fallback.key, "the fallback should have labelPriority 0")
            }
        }

        issues += synonymCollisions(catalog)
        return issues
    }

    private fun synonymCollisions(catalog: CategoryCatalog): List<CatalogIssue> {
        val issues = mutableListOf<CatalogIssue>()
        val claims = mutableMapOf<String, MutableList<CategoryTemplate>>()
        catalog.templates.forEach { template ->
            template.labelSynonyms.forEach { synonym ->
                claims.getOrPut(synonym.trim().lowercase()) { mutableListOf() } += template
            }
        }
        claims.forEach { (synonym, owners) ->
            val keys = owners.map { it.key }.distinct().sorted()
            if (keys.size < 2) return@forEach
            val priorities = owners.map { it.labelPriority }.distinct()
            if (priorities.size == 1) {
                issues.error(
                    "labelSynonyms",
                    "'$synonym' is claimed by ${keys.joinToString()} at the same priority " +
                        "(${priorities.first()}) — it can never resolve",
                )
            } else {
                issues.warn(
                    "labelSynonyms",
                    "'$synonym' claimed by ${keys.joinToString()}; resolved by priority",
                )
            }
        }
        return issues
    }

    private fun MutableList<CatalogIssue>.checkField(
        templateKey: String,
        field: FieldSpec,
        siblings: List<FieldSpec>,
    ) {
        val where = "$templateKey.${field.key}"
        when (field.type) {
            FieldType.CHOICE -> {
                if (field.choices.isEmpty()) {
                    error(where, "choice field with no choices")
                }
                val duplicates = field.choices.groupBy { it }.filterValues { it.size > 1 }.keys
                if (duplicates.isNotEmpty()) {
                    error(where, "duplicate choice slugs: ${duplicates.joinToString()}")
                }
                field.defaultRaw?.let { default ->
                    if (default !in field.choices) error(where, "default '$default' is not a choice")
                }
            }

            FieldType.SIZE -> if (field.unit !in FieldType.UNITS) {
                error(where, "size field needs a unit from ${FieldType.UNITS.sorted()}")
            }

            else -> Unit
        }

        field.unit?.let { unit ->
            if (unit !in FieldType.UNITS) error(where, "unknown unit '$unit'")
        }

        field.showIf?.let { condition ->
            val target = siblings.firstOrNull { it.key == condition.field }
            when {
                target == null -> error(where, "showIf points at unknown field '${condition.field}'")
                target.type == FieldType.CHOICE && condition.value !in target.choices ->
                    error(where, "showIf compares '${condition.field}' to '${condition.value}', " +
                        "which is not one of its choices")
            }
        }
    }

    private fun MutableList<CatalogIssue>.error(where: String, message: String) =
        add(CatalogIssue(CatalogIssue.Severity.ERROR, where, message))

    private fun MutableList<CatalogIssue>.warn(where: String, message: String) =
        add(CatalogIssue(CatalogIssue.Severity.WARNING, where, message))

    private fun MutableList<CatalogIssue>.note(where: String, message: String) =
        add(CatalogIssue(CatalogIssue.Severity.NOTE, where, message))

    private companion object {
        val GROUPS = setOf("furniture", "appliance", "electronics", "valuable", "other")
        val REQUIRED_RESOLVED = listOf("replacement_value", "condition", "quantity")
    }
}
