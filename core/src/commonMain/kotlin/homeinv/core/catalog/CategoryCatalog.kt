package homeinv.core.catalog

import homeinv.core.model.Money
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class CatalogParseException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * The bundled catalogue, parsed and indexed (Appendix B).
 *
 * Parsing is deliberately hand-mapped from `JsonElement` rather than
 * `@Serializable` classes: the catalogue is fetched from the network and must
 * tolerate unknown keys, and the field system has to stay data-driven — a new
 * field property from a newer catalogue must not crash an older app.
 */
class CategoryCatalog(
    val schemaVersion: String,
    val contentVersion: String,
    val currency: String,
    val valueBandSource: String?,
    val conditionFactors: Map<String, Double>,
    val profileExtends: Map<String, List<String>>,
    val profiles: Map<String, List<FieldSpec>>,
    val templates: List<CategoryTemplate>,
    val fallbackKey: String,
) {
    private val byKey: Map<String, CategoryTemplate> = templates.associateBy { it.key }

    /** Resolution is done once at load time; the UI reads plain lists. */
    private val resolved: Map<String, List<FieldSpec>> = templates.associate { it.key to resolve(it) }

    fun template(key: String): CategoryTemplate? = byKey[key]

    fun fallback(): CategoryTemplate =
        byKey[fallbackKey] ?: throw IllegalStateException("catalogue has no fallback template '$fallbackKey'")

    /** Fields for a template, profiles applied, hidden fields dropped, sorted by `order`. */
    fun fieldsFor(template: CategoryTemplate): List<FieldSpec> =
        resolved[template.key] ?: resolve(template)

    fun fieldsFor(key: String): List<FieldSpec> = byKey[key]?.let { fieldsFor(it) }.orEmpty()

    /** Templates that can be reached by a recognised label. */
    fun matchableTemplates(): List<CategoryTemplate> =
        templates.filter { it.labelPriority > 0 && it.labelSynonyms.isNotEmpty() }

    /**
     * True while the value bands are the bundled placeholders rather than
     * sourced prices (Appendix B.6). The UI must not present an estimate from a
     * placeholder band as anything more than a rough starting number.
     */
    fun usesPlaceholderValueBands(): Boolean = valueBandSource?.startsWith("placeholder") ?: true

    private fun resolve(template: CategoryTemplate): List<FieldSpec> {
        val merged = LinkedHashMap<String, FieldSpec>()
        template.extendsProfiles.forEach { profile ->
            profileFields(profile, mutableSetOf()).forEach { merged[it.key] = it }
        }
        template.hideFields.forEach { merged.remove(it) }
        template.fields.forEach { merged[it.key] = it }
        return merged.values.sortedBy { it.order }
    }

    private fun profileFields(name: String, seen: MutableSet<String>): List<FieldSpec> {
        if (!seen.add(name)) return emptyList() // cycle guard; the validator reports it
        val inherited = profileExtends[name].orEmpty().flatMap { profileFields(it, seen) }
        return inherited + profiles[name].orEmpty()
    }

    companion object {
        fun parse(json: String): CategoryCatalog {
            val root = try {
                Json.parseToJsonElement(json).jsonObject
            } catch (e: Exception) {
                throw CatalogParseException("catalogue is not valid JSON", e)
            }

            fun required(key: String): String =
                root[key]?.jsonPrimitive?.contentOrNull
                    ?: throw CatalogParseException("catalogue is missing '$key'")

            val currency = required("currency")
            val profilesObject = root["profiles"]?.jsonObject
                ?: throw CatalogParseException("catalogue is missing 'profiles'")
            val templateArray = root["templates"]?.jsonArray
                ?: throw CatalogParseException("catalogue is missing 'templates'")

            return CategoryCatalog(
                schemaVersion = required("schemaVersion"),
                contentVersion = required("contentVersion"),
                currency = currency,
                valueBandSource = root.string("valueBandSource"),
                conditionFactors = root["conditionFactors"]?.jsonObject
                    ?.mapValues { (_, value) -> value.jsonPrimitive.doubleOrNull ?: 1.0 }
                    .orEmpty(),
                profileExtends = root["profileExtends"]?.jsonObject
                    ?.mapValues { (_, value) -> value.stringList() }
                    .orEmpty(),
                profiles = profilesObject.mapValues { (_, value) -> value.jsonArray.map { parseField(it.jsonObject) } },
                templates = templateArray.map { parseTemplate(it.jsonObject, currency) },
                fallbackKey = root.string("fallbackKey") ?: "other",
            )
        }

        private fun parseTemplate(o: JsonObject, currency: String): CategoryTemplate {
            val key = o.string("key") ?: throw CatalogParseException("a template has no key")
            val band = o["valueBand"]?.jsonObject
                ?: throw CatalogParseException("$key: missing valueBand")
            fun money(name: String): Money =
                Money.ofMajor(band.string(name)?.toDoubleOrNull() ?: 0.0, currency)

            return CategoryTemplate(
                key = key,
                displayName = o.string("displayName") ?: key,
                group = o.string("group") ?: "other",
                labelPriority = o.string("labelPriority")?.toIntOrNull() ?: 0,
                asksForLabelPhoto = o["asksForLabelPhoto"]?.jsonPrimitive?.booleanOrNull ?: false,
                extendsProfiles = o["extends"]?.stringList().orEmpty(),
                valueBand = ValueBand(money("low"), money("median"), money("high")),
                fields = o["fields"]?.jsonArray?.map { parseField(it.jsonObject) }.orEmpty(),
                labelSynonyms = o["labelSynonyms"]?.stringList().orEmpty(),
                hideFields = o["hideFields"]?.stringList().orEmpty(),
                labelPhotoPrompt = o.string("labelPhotoPrompt"),
                notes = o.string("notes"),
                deprecated = o["deprecated"]?.jsonPrimitive?.booleanOrNull ?: false,
                replacedBy = o.string("replacedBy"),
            )
        }

        private fun parseField(o: JsonObject): FieldSpec {
            val key = o.string("key") ?: throw CatalogParseException("a field has no key")
            return FieldSpec(
                key = key,
                label = o.string("label") ?: key,
                type = FieldType.fromSlug(o.string("type"))
                    ?: throw CatalogParseException("$key: unknown field type '${o.string("type")}'"),
                unit = o.string("unit"),
                required = o["required"]?.jsonPrimitive?.booleanOrNull ?: false,
                prefill = PrefillSource.fromSlug(o.string("prefill")),
                choices = o["choices"]?.stringList().orEmpty(),
                defaultRaw = o.string("default"),
                min = o.string("min")?.toDoubleOrNull(),
                max = o.string("max")?.toDoubleOrNull(),
                maxLength = o.string("maxLength")?.toIntOrNull(),
                scale = o.string("scale")?.toIntOrNull() ?: 2,
                order = o.string("order")?.toIntOrNull() ?: 0,
                showIf = parseShowIf(key, o.string("showIf")),
                export = o["export"]?.jsonPrimitive?.booleanOrNull ?: false,
                help = o.string("help"),
            )
        }

        private fun JsonObject.string(key: String): String? =
            this[key]?.jsonPrimitive?.contentOrNull

        private fun JsonElement.stringList(): List<String> =
            (this as? JsonArray)?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()

        /**
         * A malformed `showIf` is a hard parse failure, not a silently dropped
         * condition: ignoring it would render a field that should have been
         * hidden, which is exactly the "half-applied catalogue" the shipping
         * rules forbid (Appendix B.8).
         */
        private fun parseShowIf(fieldKey: String, expression: String?): ShowIf? {
            if (expression.isNullOrBlank()) return null
            return ShowIf.parse(expression) ?: throw CatalogParseException(
                "$fieldKey: malformed showIf '$expression' (expected '<field> <op> <value>')",
            )
        }
    }
}
