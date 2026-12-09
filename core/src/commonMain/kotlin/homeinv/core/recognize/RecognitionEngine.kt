package homeinv.core.recognize

import homeinv.core.model.ValueSource

/** A photo handed to the recognisers. */
data class ImageRef(
    val localPath: String,
    val widthPx: Int,
    val heightPx: Int,
    /** Measured right after the shot; null where the platform does not measure it. */
    val quality: homeinv.core.photos.PhotoQuality? = null,
    /** When the photo was taken, from its metadata. Set for gallery imports; null means "just now". */
    val takenAtEpochMillis: Long? = null,
)

/** Three dots beside a field, not a percentage (Appendix B.5). */
enum class Confidence { HIGH, MEDIUM, LOW }

data class CandidateLabel(val label: String, val confidence: Float)

data class FieldSuggestion(
    val fieldKey: String,
    val value: String,
    val source: ValueSource,
    val confidence: Confidence = Confidence.MEDIUM,
)

data class Suggestion(
    val categoryKey: String?,
    val matchedLabel: String? = null,
    val labels: List<CandidateLabel> = emptyList(),
    val ocrText: String? = null,
    val fields: List<FieldSuggestion> = emptyList(),
)

/**
 * Tier 1: on-device, free, offline (ML Kit image labelling + text recognition).
 * Implemented per platform; the shared layer only depends on this contract.
 */
interface OnDeviceRecogniser {
    suspend fun analyse(image: ImageRef): Suggestion
}

/**
 * Tier 2: the cloud model behind the app's own proxy. Never called directly with
 * a provider key — the key stays on the server (Appendix B.4).
 */
interface CloudEnricher {
    suspend fun enrich(image: ImageRef, categoryKey: String): List<FieldSuggestion>
}

/**
 * Merging rules for the two tiers.
 *
 * Text the on-device OCR actually read off a plate beats a model's guess about
 * the same field, because OCR saw the sticker and the model is inferring. Every
 * other field is upgraded by the cloud result.
 */
object SuggestionMerger {

    fun merge(primary: Suggestion, enrichment: List<FieldSuggestion>): Suggestion {
        if (enrichment.isEmpty()) return primary
        val merged = primary.fields.associateBy { it.fieldKey }.toMutableMap()
        enrichment.forEach { candidate ->
            val existing = merged[candidate.fieldKey]
            val keepExisting = existing != null && existing.source == ValueSource.OCR
            if (!keepExisting) merged[candidate.fieldKey] = candidate
        }
        return primary.copy(fields = merged.values.toList())
    }
}
