package homeinv.core.catalog

import homeinv.core.model.Condition
import homeinv.core.model.Money
import kotlin.math.roundToLong

/**
 * The suggested replacement value (Appendix B.6):
 *
 *     default = clamp(round(median x conditionFactor), low, high)
 *
 * The result is always stored with `ValueSource.ESTIMATE` and shown as
 * "Suggested — edit or confirm". It is never an appraisal, and a value the user
 * typed always wins.
 */
object ValueEstimator {

    fun suggestedValue(
        template: CategoryTemplate,
        condition: Condition,
        conditionFactors: Map<String, Double>,
    ): Money {
        val factor = conditionFactors[condition.slug] ?: 1.0
        val band = template.valueBand
        val candidate = (band.median.minorUnits * factor).roundToLong()
        return Money(
            minorUnits = candidate.coerceIn(band.low.minorUnits, band.high.minorUnits),
            currency = band.median.currency,
        )
    }

    /**
     * The value as it should be stored on a new draft: the suggestion, unless
     * the user has already typed something.
     */
    fun applyTo(
        existing: homeinv.core.model.FieldValue?,
        template: CategoryTemplate,
        condition: Condition,
        conditionFactors: Map<String, Double>,
    ): homeinv.core.model.FieldValue? {
        if (existing?.source == homeinv.core.model.ValueSource.USER && !existing.isEmpty()) return existing
        val suggestion = suggestedValue(template, condition, conditionFactors)
        return homeinv.core.model.FieldValue.estimate(suggestion.minorUnits.toString())
    }
}
