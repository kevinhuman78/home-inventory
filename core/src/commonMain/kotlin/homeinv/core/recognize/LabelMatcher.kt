package homeinv.core.recognize

import homeinv.core.catalog.CategoryCatalog
import homeinv.core.catalog.CategoryTemplate

/**
 * Maps a recognised label to a category (Appendix B.7).
 *
 * Order: normalise, exact synonym, fuzzy synonym (edit distance <= 2 for words
 * of 6+ characters), then highest `labelPriority`. A tie is *ambiguous* and the
 * UI must ask the user rather than guess — a wrong category means a wrong form,
 * which is worse than one extra tap.
 */
class LabelMatcher(catalog: CategoryCatalog) {

    private val index: Map<String, List<CategoryTemplate>> = buildMap {
        catalog.matchableTemplates().forEach { template ->
            template.labelSynonyms.forEach { synonym ->
                val key = normalise(synonym)
                if (key.isNotEmpty()) {
                    put(key, get(key).orEmpty() + template)
                }
            }
        }
    }

    private val vocabulary: List<String> = index.keys.toList()

    fun match(rawLabel: String): MatchResult {
        val label = normalise(rawLabel)
        if (label.isEmpty()) return MatchResult.None

        index[label]?.let { return resolve(label, it, exact = true) }

        // Real labels carry qualifiers: "gold watch", "black leather sofa",
        // "samsung 55 inch television". Accept a synonym that appears as a
        // contiguous run of words, preferring the longest one.
        val labelTokens = label.split(' ')
        val contained = vocabulary
            .filter { it.length >= CONTAINED_MIN_LENGTH && containsWordRun(labelTokens, it.split(' ')) }
            .maxByOrNull { it.length }
        if (contained != null) {
            index[contained]?.let { return resolve(contained, it, exact = false) }
        }

        if (label.length < FUZZY_MIN_LENGTH) return MatchResult.None
        val fuzzyKeys = vocabulary.filter {
            it.length >= FUZZY_MIN_LENGTH && editDistance(it, label) <= FUZZY_MAX_DISTANCE
        }
        if (fuzzyKeys.isEmpty()) return MatchResult.None

        val candidates = fuzzyKeys.flatMap { index[it].orEmpty() }.distinctBy { it.key }
        return resolve(label, candidates, exact = false)
    }

    private fun resolve(
        label: String,
        candidates: List<CategoryTemplate>,
        exact: Boolean,
    ): MatchResult {
        val best = candidates.maxOf { it.labelPriority }
        val winners = candidates.filter { it.labelPriority == best }
        return if (winners.size == 1) {
            MatchResult.Matched(winners.single(), label, exact)
        } else {
            MatchResult.Ambiguous(label, winners)
        }
    }

    sealed interface MatchResult {
        data class Matched(
            val template: CategoryTemplate,
            val viaSynonym: String,
            val exact: Boolean,
        ) : MatchResult

        /** Two categories claim this label equally: ask the user (B.7). */
        data class Ambiguous(
            val label: String,
            val candidates: List<CategoryTemplate>,
        ) : MatchResult

        data object None : MatchResult
    }

    companion object {
        private const val FUZZY_MIN_LENGTH = 6
        private const val FUZZY_MAX_DISTANCE = 2
        private const val CONTAINED_MIN_LENGTH = 3

        private fun containsWordRun(haystack: List<String>, needle: List<String>): Boolean {
            if (needle.isEmpty() || needle.size > haystack.size) return false
            for (start in 0..(haystack.size - needle.size)) {
                if (haystack.subList(start, start + needle.size) == needle) return true
            }
            return false
        }

        fun normalise(label: String): String =
            label.lowercase()
                .map { if (it.isLetterOrDigit()) it else ' ' }
                .joinToString("")
                .trim()
                .replace(Regex("\\s+"), " ")

        fun editDistance(a: String, b: String): Int {
            if (a == b) return 0
            if (a.isEmpty()) return b.length
            if (b.isEmpty()) return a.length
            var previous = IntArray(b.length + 1) { it }
            var current = IntArray(b.length + 1)
            for (i in 1..a.length) {
                current[0] = i
                for (j in 1..b.length) {
                    val substitution = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                    current[j] = minOf(current[j - 1] + 1, previous[j] + 1, substitution)
                }
                val swap = previous
                previous = current
                current = swap
            }
            return previous[b.length]
        }
    }
}
