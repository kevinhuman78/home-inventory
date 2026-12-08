package homeinv.core.model

import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Money as integer minor units plus an ISO-4217 currency code.
 *
 * Never a Double: values in this app end up in an insurance document, and a
 * float that prints as 1234.5600000000002 is a bug nobody notices until it
 * appears in a claim package.
 *
 * [minorUnits] is always in hundredths for the currencies v1 supports.
 */
data class Money(
    val minorUnits: Long,
    val currency: String = "USD",
) {
    operator fun plus(other: Money): Money {
        require(other.currency == currency) { "currency mismatch: $currency vs ${other.currency}" }
        return Money(minorUnits + other.minorUnits, currency)
    }

    /** Simple display form: `$1,234.56`. Locale-aware formatting is a UI-layer concern. */
    fun formatted(): String {
        val sign = if (minorUnits < 0) "-" else ""
        val absolute = abs(minorUnits)
        val major = absolute / 100
        val cents = absolute % 100
        val grouped = major.toString()
            .reversed()
            .chunked(3)
            .joinToString(",")
            .reversed()
        return "$sign$$grouped.${cents.toString().padStart(2, '0')}"
    }

    companion object {
        val ZERO = Money(0)

        fun ofMajor(major: Long, currency: String = "USD") = Money(major * 100, currency)

        fun ofMajor(major: Double, currency: String = "USD") = Money((major * 100).roundToLong(), currency)
    }
}
