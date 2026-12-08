package homeinv.core

import homeinv.core.catalog.CatalogParseException
import homeinv.core.catalog.CategoryCatalog
import homeinv.core.catalog.ValueEstimator
import homeinv.core.model.Condition
import homeinv.core.model.FieldValue
import homeinv.core.model.InventorySummary
import homeinv.core.model.Item
import homeinv.core.model.ValueSource
import homeinv.core.recognize.LabelMatcher
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Runs with `./gradlew :core:jvmTest` and needs no Android SDK or macOS.
 */
class CoreTest {

    private val catalogue = CategoryCatalog.parse(FIXTURE)

    @Test
    fun `profiles are inherited and hidden fields are dropped`() {
        val sofa = catalogue.template("sofa")!!
        val keys = catalogue.fieldsFor(sofa).map { it.key }

        assertTrue("replacement_value" in keys, "base profile fields must reach every template")
        assertTrue("brand" in keys, "furniture profile fields must be inherited")
        assertTrue("seats" in keys, "template fields must be included")
        assertFalse("upholstery" in keys, "hideFields must remove the profile field")
    }

    @Test
    fun `fields are sorted by order`() {
        val orders = catalogue.fieldsFor("sofa").map { it.order }
        assertEquals(orders.sorted(), orders)
    }

    @Test
    fun `estimate applies the condition factor and stays inside the band`() {
        val sofa = catalogue.template("sofa")!!
        val factors = catalogue.conditionFactors

        // median 900.00 x 1.0
        assertEquals(90000, ValueEstimator.suggestedValue(sofa, Condition.GOOD, factors).minorUnits)
        // median 900.00 x 1.15
        assertEquals(103500, ValueEstimator.suggestedValue(sofa, Condition.NEW, factors).minorUnits)
        // median 900.00 x 0.55 = 495.00, still above the 300.00 floor
        assertEquals(49500, ValueEstimator.suggestedValue(sofa, Condition.POOR, factors).minorUnits)
    }

    @Test
    fun `a user value is never overwritten by the estimator`() {
        val sofa = catalogue.template("sofa")!!
        val typed = FieldValue("123456", ValueSource.USER)

        val applied = ValueEstimator.applyTo(typed, sofa, Condition.GOOD, catalogue.conditionFactors)

        assertEquals(typed, applied)
    }

    @Test
    fun `labels match exactly`() {
        val result = LabelMatcher(catalogue).match("Couch")

        val matched = assertIs<LabelMatcher.MatchResult.Matched>(result)
        assertEquals("sofa", matched.template.key)
        assertTrue(matched.exact)
    }

    @Test
    fun `a qualified label still matches its noun`() {
        // The bug the first real run exposed: "gold watch" found nothing because
        // only whole-string synonyms matched.
        val result = LabelMatcher(catalogue).match("Grey fabric couch, three seater")

        val matched = assertIs<LabelMatcher.MatchResult.Matched>(result)
        assertEquals("sofa", matched.template.key)
        assertFalse(matched.exact)
    }

    @Test
    fun `an unknown label falls through to nothing`() {
        assertIs<LabelMatcher.MatchResult.None>(LabelMatcher(catalogue).match("spaceship"))
    }

    @Test
    fun `equal priority on one label is reported as ambiguous, not guessed`() {
        // Give the TV the same priority as the sofa and the same synonym,
        // so "couch" is claimed twice at one priority.
        val ambiguous = CategoryCatalog.parse(
            FIXTURE
                .replace(""""labelPriority": 90""", """"labelPriority": 80""")
                .replace(""""television"""", """"couch""""),
        )
        val result = LabelMatcher(ambiguous).match("couch")

        val result2 = assertIs<LabelMatcher.MatchResult.Ambiguous>(result)
        assertEquals(setOf("sofa", "tv"), result2.candidates.map { it.key }.toSet())
    }

    @Test
    fun `a malformed showIf is a parse failure rather than a silently dropped rule`() {
        val broken = FIXTURE.replace(""""order": 7""", """"order": 7, "showIf": "broken"""")

        assertFailsWith<CatalogParseException> { CategoryCatalog.parse(broken) }
    }

    @Test
    fun `totals exclude items that came with the home`() {
        val items = listOf(
            Item(
                id = "1", roomId = "living", categoryKey = "sofa", name = "Sofa",
                values = mapOf("replacement_value" to FieldValue("90000", ValueSource.USER)),
            ),
            Item(
                id = "2", roomId = "living", categoryKey = "sofa", name = "Old sofa",
                values = mapOf(
                    "replacement_value" to FieldValue("50000", ValueSource.ESTIMATE),
                    "came_with_home" to FieldValue("true", ValueSource.USER),
                ),
            ),
        )

        assertEquals(90000, InventorySummary.total(items).minorUnits)
        assertEquals(1, InventorySummary.excluded(items).size)
        assertEquals("$900.00", InventorySummary.total(items).formatted())
    }

    @Test
    fun `money never loses cents`() {
        assertEquals("$1,234.56", homeinv.core.model.Money.ofMajor(1234.56).formatted())
        assertNull(Item("i", "r", "other", "n").replacementValue())
    }

    @Test
    fun `typed money is parsed without floating point`() {
        assertEquals(123456, homeinv.core.model.Money.parse("$1,234.56")?.minorUnits)
        assertEquals(123450, homeinv.core.model.Money.parse("1234.5")?.minorUnits)
        assertEquals(1200, homeinv.core.model.Money.parse("12")?.minorUnits)
        assertEquals(50, homeinv.core.model.Money.parse(".50")?.minorUnits)
        assertNull(homeinv.core.model.Money.parse("12.345"))
        assertNull(homeinv.core.model.Money.parse("-5"))
        assertNull(homeinv.core.model.Money.parse("abc"))
        assertNull(homeinv.core.model.Money.parse(""))
    }

    private companion object {
        val FIXTURE = """
        {
          "schemaVersion": "1.0.0",
          "contentVersion": "test.1",
          "currency": "USD",
          "valueBandSource": "placeholder-test",
          "conditionFactors": { "new": 1.15, "good": 1.0, "fair": 0.8, "poor": 0.55 },
          "profileExtends": { "furniture": ["base"] },
          "profiles": {
            "base": [
              {"key": "replacement_value", "label": "Replacement value", "type": "money", "order": 10, "required": true, "prefill": "estimate"},
              {"key": "condition", "label": "Condition", "type": "choice", "choices": ["new", "good", "fair", "poor"], "default": "good", "order": 20},
              {"key": "quantity", "label": "Quantity", "type": "int", "default": 1, "order": 30},
              {"key": "came_with_home", "label": "Came with home", "type": "bool", "default": false, "order": 40}
            ],
            "furniture": [
              {"key": "brand", "label": "Brand", "type": "text", "order": 5},
              {"key": "upholstery", "label": "Upholstery", "type": "choice", "choices": ["leather", "fabric"], "order": 6}
            ]
          },
          "templates": [
            {
              "key": "sofa", "displayName": "Sofa", "group": "furniture",
              "labelPriority": 80, "asksForLabelPhoto": false,
              "extends": ["furniture"], "hideFields": ["upholstery"],
              "valueBand": {"low": 300, "median": 900, "high": 3000},
              "labelSynonyms": ["couch", "sofa"],
              "fields": [{"key": "seats", "label": "Seats", "type": "int", "default": 3, "order": 7}]
            },
            {
              "key": "tv", "displayName": "TV", "group": "electronics",
              "labelPriority": 90, "asksForLabelPhoto": true, "labelPhotoPrompt": "The sticker on the back",
              "extends": ["furniture"],
              "valueBand": {"low": 180, "median": 500, "high": 1800},
              "labelSynonyms": ["television"],
              "fields": [{"key": "screen_size", "label": "Screen size", "type": "size", "unit": "in", "order": 8}]
            },
            {
              "key": "other", "displayName": "Something else", "group": "other",
              "labelPriority": 0, "asksForLabelPhoto": false,
              "extends": [], "labelSynonyms": [],
              "valueBand": {"low": 0, "median": 50, "high": 500},
              "fields": []
            }
          ],
          "fallbackKey": "other"
        }
        """.trimIndent()
    }
}
