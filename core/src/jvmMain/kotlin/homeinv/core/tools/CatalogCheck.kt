package homeinv.core.tools

import homeinv.core.catalog.CatalogIssue
import homeinv.core.catalog.CatalogParseException
import homeinv.core.catalog.CatalogValidator
import homeinv.core.catalog.CategoryCatalog
import homeinv.core.catalog.ValueEstimator
import homeinv.core.model.Condition
import homeinv.core.model.FieldValue
import homeinv.core.model.InventorySummary
import homeinv.core.model.Item
import homeinv.core.model.ItemStatus
import homeinv.core.model.ValueSource
import homeinv.core.recognize.LabelMatcher
import java.io.File
import kotlin.system.exitProcess

/**
 * Smoke check for the shared core, usable without Android Studio or Xcode.
 *
 *     ./gradlew :core:catalogCheck
 *     ./gradlew :core:catalogCheck -Pcatalog=path/to/other.json
 *
 * Parses the catalogue, validates it, then exercises the runtime paths the app
 * depends on: label matching, value estimation and room totals. Exits non-zero
 * if the catalogue has errors, so it works as a CI gate alongside
 * `spec/validate_catalog.py`.
 */
fun main(args: Array<String>) {
    val path = args.firstOrNull() ?: "spec/category-templates.v1.json"
    val file = File(path)
    if (!file.isFile) {
        System.err.println("FAIL  $path not found")
        exitProcess(1)
    }

    val catalog = try {
        CategoryCatalog.parse(file.readText())
    } catch (e: CatalogParseException) {
        System.err.println("FAIL  ${e.message}")
        exitProcess(1)
    }

    println("$path: schema ${catalog.schemaVersion} content ${catalog.contentVersion}")
    println(
        "templates: ${catalog.templates.size} | fallback: ${catalog.fallbackKey} | " +
            "currency: ${catalog.currency}",
    )

    val issues = CatalogValidator().validate(catalog)
    issues.forEach { println(it) }

    println("-- label matching --")
    val matcher = LabelMatcher(catalog)
    listOf("television", "fridge", "washing machine", "sofa", "gold watch", "spaceship")
        .forEach { label ->
            when (val result = matcher.match(label)) {
                is LabelMatcher.MatchResult.Matched ->
                    println(
                        "  \"$label\" -> ${result.template.key}" +
                            if (result.exact) "" else " (fuzzy, via '${result.viaSynonym}')",
                    )

                is LabelMatcher.MatchResult.Ambiguous ->
                    println(
                        "  \"$label\" -> ambiguous, ask the user: " +
                            result.candidates.joinToString { it.key },
                    )

                LabelMatcher.MatchResult.None ->
                    println("  \"$label\" -> no match, falls back to '${catalog.fallbackKey}'")
            }
        }

    println("-- value estimate --")
    catalog.template("tv")?.let { tv ->
        listOf(Condition.NEW, Condition.GOOD, Condition.POOR).forEach { condition ->
            val value = ValueEstimator.suggestedValue(tv, condition, catalog.conditionFactors)
            println("  tv/${condition.slug} -> ${value.formatted()}")
        }
    }

    println("-- totals --")
    val items = listOf(
        Item(
            id = "1", roomId = "living", categoryKey = "tv", name = "TV",
            values = mapOf("replacement_value" to FieldValue("50000", ValueSource.ESTIMATE)),
            status = ItemStatus.CONFIRMED,
        ),
        Item(
            id = "2", roomId = "living", categoryKey = "sofa", name = "Sofa",
            values = mapOf("replacement_value" to FieldValue("90000", ValueSource.USER)),
            status = ItemStatus.CONFIRMED,
        ),
        Item(
            id = "3", roomId = "living", categoryKey = "refrigerator", name = "Fridge",
            values = mapOf(
                "replacement_value" to FieldValue("180000", ValueSource.ESTIMATE),
                "came_with_home" to FieldValue("true", ValueSource.USER),
            ),
        ),
    )
    println("  living room -> ${InventorySummary.total(items).formatted()}")
    println("  excluded (came with home) -> ${InventorySummary.excluded(items).size} item(s)")
    println("  needs review -> ${InventorySummary.needsReview(items).size} item(s)")

    val errors = issues.count { it.severity == CatalogIssue.Severity.ERROR }
    if (errors > 0) {
        println("FAIL  $errors error(s)")
        exitProcess(1)
    }
    println("PASS  ${issues.size} issue(s), 0 errors")
}
